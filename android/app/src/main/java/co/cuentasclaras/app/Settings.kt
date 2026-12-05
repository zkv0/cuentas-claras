package co.cuentasclaras.app

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable fun SettingsScreen(repo:Repository,ai:()->Unit,appearance:()->Unit) {
    var dialog by rememberSaveable {mutableStateOf("")}
    val book=repo.book
    val context=LocalContext.current; val scope=rememberCoroutineScope()
    var exportId by rememberSaveable {mutableStateOf(book.selected)}
    val colors=MaterialTheme.colorScheme
    val image=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->if(uri!=null)scope.launch {
        val p=repo.book.periods.find {it.id==exportId} ?: return@launch
        runCatching {withContext(Dispatchers.IO) {
            val bmp=scheduleImage(p,colors.background.toArgb(),colors.surface.toArgb(),colors.onSurface.toArgb(),colors.primary.toArgb())
            try {requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use {check(bmp.compress(Bitmap.CompressFormat.PNG,100,it))}} finally {bmp.recycle()}
        }}.onSuccess {dialog="";repo.message="Imagen de horario guardada."}.onFailure {repo.message=it.message ?: "No se pudo guardar la imagen."}
    }}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionPanel {
        Entry("Parámetros académicos","Mínima ${book.min.display()} · Escala hasta ${book.max.display()}",icon=Icons.Outlined.Tune){dialog="academic"}
        Entry("Apariencia",repo.look.theme,icon=Icons.Outlined.Palette,click=appearance)
        }
        SectionPanel {
        Entry("Importar con IA","Horario, notas y malla curricular",icon=Icons.Outlined.AutoAwesome,click=ai)
        Entry("Copias de seguridad","Archivo JSON, texto y QR",icon=Icons.Outlined.Backup){dialog="backup"}
        Entry("Descargar imagen del horario","Elegir semestre",icon=Icons.Outlined.Image){exportId=book.selected;dialog="export"}
        }
        Entry("Eliminar todos los datos",icon=Icons.Outlined.DeleteOutline,danger=true){dialog="reset"}
        Muted("Cuentas Claras para Android · Versión ${BuildConfig.VERSION_NAME}")
    }
    when(dialog) {
        "academic"->{
            var min by rememberSaveable {mutableStateOf(book.min.display())};var max by rememberSaveable {mutableStateOf(book.max.display())}
            var pct by rememberSaveable {mutableStateOf(book.absencePct?.display().orEmpty())}
            var credits by rememberSaveable {mutableStateOf(book.totalCredits?.toString().orEmpty())}
            var error by rememberSaveable {mutableStateOf("")}
            Sheet("Parámetros académicos",{dialog=""}){
                Field("Nota mínima para aprobar",min,{min=it},true);Field("Nota máxima",max,{max=it},true)
                Field("Porcentaje máximo de faltas",pct,{pct=it},true);Field("Créditos totales de la carrera",credits,{credits=it},true)
                ErrorLine(error)
                Action("Guardar ajustes"){
                    runCatching {
                        val hi=max.decimal();require(hi!=null && hi>0){"La nota máxima debe ser positiva."}
                        val lo=numeric(min,"la mínima",0.0..hi,true)!!
                        val goal=if(credits.isBlank())null else requireNotNull(credits.toIntOrNull()?.takeIf {it>0}){"Revisa el total de créditos."}
                        repo.save(book.copy(min=lo,max=hi,absencePct=numeric(pct,"el porcentaje",0.0..100.0),totalCredits=goal));dialog=""
                    }.onFailure {error=it.message.orEmpty()}
                }
            }
        }
        "backup"->TransferSheet(repo){dialog=""}
        "export"->Sheet("Exportar horario",{dialog=""}) {
            book.periods.forEach {p->Entry(p.name,if(p.id==exportId) "Seleccionado" else "",icon=Icons.Outlined.School){exportId=p.id}}
            val selected=book.periods.firstOrNull {it.id==exportId}
            Action("Guardar imagen PNG",selected?.subjects?.any { !it.archived && it.blocks.isNotEmpty() }==true,icon=Icons.Outlined.Image){ image.launch("Horario-${selected?.name}.png") }
        }
        "reset"->Confirm("Eliminar todos los datos","Se borrarán semestres, materias, evaluaciones, horarios, faltas, ajustes y la conexión de IA de este dispositivo.",{dialog=""}){
            repo.reset();dialog="";repo.message="Datos eliminados."
        }
    }
}
@Composable fun AppearanceScreen(repo:Repository) {
    val a=repo.look
    var editing by rememberSaveable {mutableStateOf(false)}
    var importing by rememberSaveable {mutableStateOf(false)}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Choice("Tema",a.theme,palettes.keys.toList()+repo.savedThemes.keys){repo.chooseTheme(it)}
        Choice("Tipografía",a.font,fonts+repo.importedFonts.keys){repo.changeLook(a.copy(font=it))}
        TextButton({importing=true}){Text("Añadir tipografía")}
        Text("Redondeo · ${a.radius} dp")
        Slider(value=a.radius.toFloat(),onValueChange={repo.changeLook(a.copy(radius=it.roundToInt()))},valueRange=0f..32f,steps=31)
        Row(verticalAlignment=Alignment.CenterVertically){Text("Alto contraste",Modifier.weight(1f));Switch(a.contrast,{repo.changeLook(a.copy(contrast=it))})}
        OutlinedButton({editing=true}){Text("Personalizar tema")}
        Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Vista previa",style=MaterialTheme.typography.titleLarge);Muted("Materia · 3 créditos");Text("Acumulado 4,20",color=MaterialTheme.colorScheme.primary)}}
    }
    if(editing){
        var name by rememberSaveable {mutableStateOf(if(a.theme in repo.savedThemes) a.theme else "Mi tema")}
        var bg by rememberSaveable {mutableStateOf(a.background)};var sf by rememberSaveable {mutableStateOf(a.surface)}
        var ac by rememberSaveable {mutableStateOf(a.accent)};var ink by rememberSaveable {mutableStateOf(a.ink)};var muted by rememberSaveable {mutableStateOf(a.muted)}
        Sheet("Tema personalizado",{editing=false}){
            Field("Nombre del tema",name,{name=it})
            Field("Fondo",bg,{bg=it});Field("Superficies",sf,{sf=it});Field("Acento",ac,{ac=it});Field("Texto",ink,{ink=it});Field("Subtextos",muted,{muted=it})
            Muted("Usa colores en formato #RRGGBB.")
            Action("Guardar y aplicar",name.isNotBlank() && name.trim() !in palettes.keys && listOf(bg,sf,ac,ink,muted).all {it.matches(Regex("#[a-fA-F0-9]{6}"))}){
                repo.saveTheme(name.trim(),a.copy(background=bg,surface=sf,accent=ac,ink=ink,muted=muted));editing=false
            }
        }
    }
    if(importing) FontSheet(repo){importing=false}
}
