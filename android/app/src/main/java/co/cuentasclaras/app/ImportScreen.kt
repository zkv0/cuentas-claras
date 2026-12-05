package co.cuentasclaras.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun copyText(context:Context,label:String,value:String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label,value))
}
fun shareText(context:Context,value:String) {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,value),null))
}

@Composable fun ImportScreen(repo:Repository) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var kind by rememberSaveable {mutableStateOf(importKinds[0])}
    var source by rememberSaveable {mutableStateOf("")}
    var config by rememberSaveable {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var error by rememberSaveable {mutableStateOf("")}
    var preview by remember {mutableStateOf<ImportPlan?>(null)}
    var editingSubject by remember {mutableStateOf<Subject?>(null)}
    val book=repo.book
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) scope.launch {
            busy=true;error=""
            try { source=withContext(Dispatchers.IO){Vision.read(context,uri,repo.connection,promptFor(kind,book))}
                preview=planImport(source,kind,book)
            } catch(e:Exception){error=e.localizedMessage ?: "No se pudo leer la imagen."} finally {busy=false}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Choice("Importar",kind,importKinds){kind=it;source="";preview=null;error=""}
        Text(if(kind=="Malla curricular") "Se crearán semestres y materias después de revisar la malla." else "Destino · ${book.active.name}")
        OutlinedButton({config=true},enabled=!busy){Text(if(repo.connection.url.isBlank()) "Conectar API" else "Editar conexión de IA")}
        if(repo.connection.url.isNotBlank()) {
            Muted("Al seleccionar la imagen se enviará a ${repo.connection.url} con el modelo ${repo.connection.model}.")
            Action(if(busy) "Leyendo imagen…" else "Elegir imagen",!busy,icon=Icons.Outlined.Image){pick.launch(arrayOf("image/*"))}
        }
        Heading("Usar otra IA",Icons.Outlined.AutoAwesome)
        Muted("Comparte las instrucciones con tu IA, adjunta la captura y pega aquí la respuesta. Puedes corregir los datos antes de confirmar.")
        Row { TextButton({copyText(context,"Instrucciones",promptFor(kind,book))}){Text("Copiar instrucciones")}
            TextButton({shareText(context,promptFor(kind,book))}){Text("Compartir")} }
        Field("Respuesta JSON",source,{source=it;preview=null},multi=true)
        ErrorLine(error)
        Action("Revisar datos",!busy && source.isNotBlank(),icon=Icons.Outlined.FactCheck){
            runCatching {planImport(source,kind,book)}.onSuccess {preview=it;error=""}.onFailure{error=it.localizedMessage ?: "Respuesta inválida."}
        }
        if(repo.canUndo) OutlinedButton({repo.undo();preview=null}){Text("Deshacer importación")}
    }
    val edit=editingSubject
    if(edit!=null && preview!=null) {
        val plan=preview!!
        SubjectEditor(edit,plan.book,{editingSubject=null}) { revised->
            preview=plan.copy(book=plan.book.save(plan.book.active.save(revised)))
            editingSubject=null
        }
    } else preview?.let { plan->
        Sheet("Revisar ${kind.lowercase()}",{preview=null}) {
            if(kind=="Horario") {
                val detected=plan.book.active.subjects.filter { s -> book.active.subjects.find { it.id==s.id } != s }
                if(detected.isEmpty()) Muted("El horario coincide con el que ya tienes guardado.")
                detected.forEach { s->Entry(s.name,s.blocks.joinToString { "${weekdays[it.day]} ${it.start}–${it.end}" }){editingSubject=s} }
            } else plan.lines.forEach { Text(it) }
            if(kind=="Notas") Muted("Se reemplazarán las evaluaciones del semestre. Podrás deshacer la importación.")
            OutlinedButton({preview=null}){Text("Editar datos detectados")}
            Action("Confirmar importación"){repo.save(plan.book,true);preview=null;source="";repo.message="Importación guardada."}
        }
    }
    if(config) ConnectionSheet(repo){config=false}
}
@Composable fun ConnectionSheet(repo:Repository,close:()->Unit) {
    var url by rememberSaveable {mutableStateOf(repo.connection.url)}
    var model by rememberSaveable {mutableStateOf(repo.connection.model)}
    var token by remember {mutableStateOf(repo.connection.token)}
    var rememberKey by rememberSaveable {mutableStateOf(repo.connection.remember)}
    var status by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    fun draft()=Connection(url.trim(),model.trim(),token.trim(),rememberKey)
    Sheet("Conexión de IA",close) {
        Choice("Proveedor",Vision.presets.entries.find {it.value.first==url}?.key ?: "Otra API",Vision.presets.keys.toList()){
            url=Vision.presets.getValue(it).first;model=Vision.presets.getValue(it).second;token="";status=""
        }
        Field("URL base HTTPS",url,{if(it!=url)token="";url=it});Field("Modelo con visión",model,{model=it});Field("Clave API",token,{token=it},secret=true)
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Switch(rememberKey,{rememberKey=it});Text("  Recordar en este dispositivo")}
        if(status.isNotBlank()) Text(status)
        OutlinedButton({val next=draft();scope.launch {status=runCatching {withContext(Dispatchers.IO){Vision.request(next,"/models")};"Conexión disponible."}.getOrElse {it.localizedMessage ?: "Falló la conexión."}}}){Text("Probar conexión")}
        Action("Guardar conexión",url.startsWith("https://") && model.isNotBlank()){
            runCatching {repo.connect(draft());close()}.onFailure {status="No se pudo guardar la conexión."}
        }
        if(repo.connection.url.isNotBlank()) TextButton({repo.connect(Connection());close()}){Text("Desconectar")}
    }
}
