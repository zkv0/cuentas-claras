package co.cuentasclaras.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

object QrCodec {
    private const val alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    fun parts(json:String):List<String> {
        val chunks=("LZ1:"+compress(json)).chunked(600)
        require(chunks.size<=99){"La copia supera 99 códigos. Expórtala como JSON."}
        val group=id().take(8).uppercase()
        return chunks.mapIndexed {i,s->"CCQR1|$group|${i+1}|${chunks.size}|$s"}
    }
    // Match the web app's LZString.compressToBase64, including UTF-16 surrogate pairs.
    internal fun compress(text:String):String {
        val codes=mutableMapOf<String,Int>()
        val literals=mutableSetOf<String>()
        val output=StringBuilder()
        var width=2; var remaining=2; var next=3; var used=0; var symbol=0
        fun write(value:Int,bits:Int) {
            for (bit in 0 until bits) {
                symbol=(symbol shl 1) or ((value ushr bit) and 1)
                if(++used==6){output.append(alphabet[symbol]);symbol=0;used=0}
            }
        }
        fun consume(){if(--remaining==0){remaining=1 shl width;width++}}
        fun emit(word:String) {
            if(literals.remove(word)){
                val char=word.first().code
                write(if(char<256) 0 else 1,width);write(char,if(char<256) 8 else 16);consume()
            }else write(codes.getValue(word),width)
            consume()
        }
        var word=""
        for(ch in text){
            val letter=ch.toString()
            if(letter !in codes){codes[letter]=next++;literals+=letter}
            val combined=word+letter
            if(combined in codes) word=combined else {emit(word);codes[combined]=next++;word=letter}
        }
        if(word.isNotEmpty())emit(word)
        write(2,width)
        write(0,6-used)
        while(output.length%4!=0)output.append('=')
        return output.toString()
    }
    fun join(parts:List<String>):String? {
        val split=parts.map { it.trim().split('|',limit=5) }
        require(split.isNotEmpty())
        split.forEach { p->require(p.size==5 && p[0]=="CCQR1" && p[1].matches(Regex("[A-Z0-9]{4,16}")) &&
            p[3].toInt() in 1..200 && p[2].toInt() in 1..p[3].toInt() && p[4].length in 1..2000){"QR de Cuentas Claras inválido."} }
        val first=split.first()
        require(split.all {it[1]==first[1] && it[3]==first[3]}){"El código pertenece a otra copia."}
        require(split.groupBy {it[2]}.values.all { duplicates->duplicates.distinctBy {it[4]}.size==1 }){"Hay dos códigos distintos con el mismo número de parte."}
        val byIndex=split.associate {it[2].toInt() to it[4]}
        if(byIndex.size<first[3].toInt())return null
        val payload=(1..byIndex.size).joinToString("") {byIndex.getValue(it)}
        return when {
            payload.startsWith("B64:")->String(Base64.decode(payload.drop(4)),Charsets.UTF_8)
            payload.startsWith("LZ1:")->inflate(payload.drop(4))
            else->error("Formato QR desconocido.")
        }.also { require(it.isNotBlank()) { "La copia QR está vacía o dañada." } }
    }
    // lz-string Base64 packs little-endian dictionary codes into six-bit symbols, MSB first.
    private fun inflate(text:String):String {
        var cursor=0
        fun read(n:Int):Int {
            var value=0
            for(i in 0 until n) {
                require(cursor/6<text.length){"QR incompleto."}
                val symbol=alphabet.indexOf(text[cursor/6]);require(symbol>=0)
                value=value or (((symbol shr (5-cursor%6)) and 1) shl i);cursor++
            }
            return value
        }
        val first=when(read(2)){0->read(8);1->read(16);2->return "";else->error("QR dañado.")}
        var prev=first.toChar().toString()
        val dict=mutableListOf("","","",prev)
        val out=StringBuilder(prev);var width=3;var remaining=4
        fun consume(){remaining--;if(remaining==0){remaining=1 shl width;width++}}
        while(true) {
            var code=read(width)
            if(code==2)return out.toString()
            if(code==0 || code==1){dict+=read(if(code==0) 8 else 16).toChar().toString();code=dict.lastIndex;consume()}
            val entry=dict.getOrNull(code) ?: if(code==dict.size) prev+prev.first() else error("Diccionario QR inválido.")
            require(entry.isNotEmpty() && out.length+entry.length<=8_000_000){"Copia QR inválida o demasiado grande."}
            out.append(entry);dict+=prev+entry.first();consume();prev=entry
        }
    }
}
private fun qrImage(text:String):Bitmap {
    val size=680
    val matrix=QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,size,size)
    val pixels=IntArray(size*size){i->if(matrix[i%size,i/size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE}
    return Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888)
}
private fun readQr(context:Context,uri:Uri):String {
    val bmp=readBitmap(context,uri,1600)
    val w=bmp.width;val h=bmp.height;val pixels=IntArray(w*h)
    try{bmp.getPixels(pixels,0,w,0,0,w,h)} finally {bmp.recycle()}
    return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(w,h,pixels))),
        mapOf(DecodeHintType.TRY_HARDER to true,DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))).text
}
@Composable fun TransferSheet(repo:Repository,close:()->Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var mode by rememberSaveable {mutableStateOf("")}
    var input by rememberSaveable {mutableStateOf("")}
    var error by rememberSaveable {mutableStateOf("")}
    var parts by rememberSaveable {mutableStateOf(arrayListOf<String>())}
    var index by rememberSaveable {mutableIntStateOf(0)}
    var candidate by remember {mutableStateOf<Book?>(null)}
    var complete by remember {mutableStateOf(false)}
    var includeConnection by remember {mutableStateOf(false)}
    var incomingConnection by remember {mutableStateOf<Connection?>(null)}
    var acceptConnection by remember {mutableStateOf(false)}
    fun review(text:String) {
        runCatching {Backup.decode(text,repo.book)}.onSuccess {
            complete=runCatching {org.json.JSONObject(text).has("semesters")}.getOrDefault(false)
            incomingConnection=runCatching {org.json.JSONObject(text).getJSONObject("ai")}.getOrNull()?.let {ai->
                Connection(ai.str("baseUrl"),ai.str("model"),ai.str("apiKey"),true).takeIf {c->c.url.startsWith("https://") && c.model.isNotBlank()}
            }
            acceptConnection=false
            candidate=it;error=""
        }.onFailure {error=it.localizedMessage ?: "Copia inválida."}
    }
    fun scan(raw:String){
        runCatching {
            val next=(parts+raw).distinct()
            val json=QrCodec.join(next)
            parts=ArrayList(next)
            if(json!=null){review(json);parts=arrayListOf()}
        }.onFailure {error=it.localizedMessage ?: "Código ilegible."}
    }
    val read=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch {
        runCatching {withContext(Dispatchers.IO){context.contentResolver.openInputStream(uri)!!.limited(8_000_000).toString(Charsets.UTF_8)}}
            .onSuccess(::review).onFailure {error="No se pudo abrir el archivo JSON."}
    }}
    val write=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->if(uri!=null)scope.launch {
        val json=Backup.encode(repo.book)
        runCatching {withContext(Dispatchers.IO){requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use {it.write(json.toByteArray())}}}
            .onSuccess {repo.message="Copia guardada.";close()}.onFailure {error="No se pudo guardar el archivo."}
    }}
    val camera=rememberLauncherForActivityResult(ScanContract()){result->result.contents?.let(::scan)}
    val image=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch {
        runCatching {withContext(Dispatchers.Default){readQr(context,uri)}}.onSuccess(::scan).onFailure {error="No se encontró un QR legible."}
    }}
    Sheet("Copias de seguridad",close) {
        when(mode) {
            "" -> {
                Entry("Guardar archivo JSON",icon=Icons.Outlined.FileDownload){write.launch("Cuentas-Claras.json")}
                Entry("Restaurar archivo JSON",icon=Icons.Outlined.Restore){read.launch(arrayOf("application/json","text/*","application/octet-stream"))}
                Entry("Copiar o compartir texto",icon=Icons.Outlined.Share){mode="export"}
                Entry("Pegar copia de texto",icon=Icons.Outlined.ContentPaste){mode="paste"}
                Entry("Mostrar códigos QR",icon=Icons.Outlined.QrCode2){includeConnection=false;mode="qr-options"}
                Entry("Leer códigos QR",icon=Icons.Outlined.QrCodeScanner){parts=arrayListOf();mode="scan"}
            }
            "export" -> {
                Action("Copiar JSON",icon=Icons.Outlined.ContentCopy){copyText(context,"Cuentas Claras",Backup.encode(repo.book));repo.message="Copia en el portapapeles."}
                OutlinedButton({shareText(context,Backup.encode(repo.book))}){Text("Compartir texto")}
            }
            "paste"->{Field("Copia JSON",input,{input=it},multi=true);Action("Revisar copia",input.isNotBlank()){review(input)}}
            "qr-options" -> {
                if(repo.connection.url.isNotBlank()){
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Checkbox(includeConnection,{includeConnection=it});Text("Incluir conexión y clave de IA")
                    }
                    if(includeConnection) Muted("Quien escanee estos códigos podrá leer la clave.")
                }
                Action("Generar códigos",icon=Icons.Outlined.QrCode2){
                    val payload=org.json.JSONObject(Backup.encode(repo.book))
                    if(includeConnection) repo.connection.let {c->payload.put("ai",obj("provider" to "custom","baseUrl" to c.url,"model" to c.model,"apiKey" to c.token,"remember" to true))}
                    runCatching {QrCodec.parts(payload.toString())}.onSuccess {parts=ArrayList(it);index=0;mode="qr"}.onFailure {error=it.message.orEmpty()}
                }
            }
            "qr" -> if(index in parts.indices){
                val bitmap=remember(parts[index]){qrImage(parts[index])}
                Image(bitmap.asImageBitmap(),"Código de respaldo ${index+1}",Modifier.fillMaxWidth().height(280.dp))
                Text("Código ${index+1} de ${parts.size}")
                Row { TextButton({index--},enabled=index>0){Text("Anterior")};TextButton({index++},enabled=index<parts.lastIndex){Text("Siguiente")} }
            }
            "scan"->{
                Action("Escanear con la cámara",icon=Icons.Outlined.PhotoCamera){camera.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Escanea el QR de Cuentas Claras").setBeepEnabled(false).setOrientationLocked(false))}
                OutlinedButton({image.launch(arrayOf("image/*"))}){Text("Elegir imagen del QR")}
                if(parts.isNotEmpty()) {Text("${parts.size} de ${parts.first().split('|')[3]} códigos leídos");TextButton({parts=arrayListOf();error=""}){Text("Empezar de nuevo")}}
            }
        }
        ErrorLine(error);if(mode.isNotBlank())TextButton({mode="";parts=arrayListOf();error=""}){Text("Volver a copias")}
    }
    candidate?.let {next->
        AlertDialog(onDismissRequest={candidate=null},title={Text("Restaurar copia")},text={Column{
            Text(if(complete) "Se reemplazarán tus datos por ${next.periods.size} semestres y ${next.periods.sumOf {it.subjects.size}} materias."
                else "Se agregarán ${next.active.subjects.size-repo.book.active.subjects.size} materias al semestre actual.")
            incomingConnection?.let {c->Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                Checkbox(acceptConnection,{acceptConnection=it});Text("Restaurar también la conexión a ${c.url} y su clave")
            }}
        }},dismissButton={TextButton({candidate=null}){Text("Volver")}},confirmButton={TextButton({
            runCatching {if(acceptConnection) incomingConnection?.let(repo::connect);repo.save(next,true)}
                .onSuccess {candidate=null;repo.message="Copia restaurada.";close()}.onFailure {candidate=null;error="No se pudo restaurar la copia."}
        }){Text("Restaurar")}})
    }
}
