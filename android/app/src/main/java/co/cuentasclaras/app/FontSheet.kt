package co.cuentasclaras.app

import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.security.MessageDigest

@Composable fun FontSheet(repo:Repository,close:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var name by rememberSaveable {mutableStateOf("")}
    var url by rememberSaveable {mutableStateOf("")}
    var error by rememberSaveable {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    fun install(load:()->ByteArray){
        scope.launch {
            busy=true
            try {
                val file=withContext(Dispatchers.IO) {
                    val bytes=load()
                    val dir=File(context.filesDir,"fonts").apply {mkdirs()}
                    val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
                    val target=File(dir,"$digest.ttf")
                    if(!target.exists()){
                        val temp=File.createTempFile("import-",".font",dir)
                        try {
                            temp.writeBytes(bytes);Typeface.createFromFile(temp)
                            check(temp.renameTo(target)){"No se pudo guardar la fuente."}
                        } finally {temp.delete()}
                    }
                    target
                }
                repo.useImportedFont(name.trim(),file);close()
            } catch(e:Exception){error=e.localizedMessage ?: "Fuente inválida."} finally{busy=false}
        }
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)install {requireNotNull(context.contentResolver.openInputStream(uri)).limited(8_000_000)}}
    Sheet("Añadir tipografía",close){
        Field("Nombre de la tipografía",name,{name=it})
        val valid=name.isNotBlank() && name.trim() !in fonts && !busy
        Action("Elegir archivo TTF u OTF",valid,icon=Icons.Outlined.FontDownload){pick.launch(arrayOf("*/*"))}
        Field("Enlace HTTPS a un archivo de fuente",url,{url=it})
        Action(if(busy)"Importando…" else "Descargar tipografía",valid && url.startsWith("https://")){
            install {
                val http=URL(url.trim()).openConnection() as HttpsURLConnection
                try {http.connectTimeout=15000;http.readTimeout=20000;http.instanceFollowRedirects=false
                    require(http.responseCode==200){"El enlace debe apuntar al archivo de fuente."};http.inputStream.limited(8_000_000)
                } finally {http.disconnect()}
            }
        }
        ErrorLine(error)
    }
}
