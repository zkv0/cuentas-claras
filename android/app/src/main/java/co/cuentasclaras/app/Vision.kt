package co.cuentasclaras.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

fun InputStream.limited(max: Int): ByteArray = use { input->
    val out=ByteArrayOutputStream();val bytes=ByteArray(8192)
    while(true){val n=input.read(bytes);if(n<0)break;require(out.size()+n<=max){"El archivo supera el tamaño admitido."};out.write(bytes,0,n)}
    out.toByteArray()
}
fun readBitmap(context:Context,uri:Uri,side:Int=1800):Bitmap {
    val resolver=context.contentResolver
    fun stream()=requireNotNull(resolver.openInputStream(uri)){"No se pudo abrir la imagen."}
    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    stream().use { BitmapFactory.decodeStream(it,null,bounds) }
    require(bounds.outWidth>0 && bounds.outHeight>0){"Imagen inválida."}
    var sample=1
    while(maxOf(bounds.outWidth,bounds.outHeight)/sample>side*1.5) sample*=2
    return stream().use { requireNotNull(BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply {inSampleSize=sample})){"Imagen inválida."} }
}
object Vision {
    val presets=linkedMapOf("OpenAI" to ("https://api.openai.com/v1" to "gpt-4o-mini"),
        "Gemini" to ("https://generativelanguage.googleapis.com/v1beta/openai" to "gemini-2.5-flash"),
        "OpenRouter" to ("https://openrouter.ai/api/v1" to "openai/gpt-4o-mini"),
        "DeepSeek" to ("https://api.deepseek.com" to "deepseek-flash"),"Otra API" to ("" to ""))
    fun request(config:Connection,path:String,body:JSONObject?=null):JSONObject {
        val base=URL(config.url.trimEnd('/')+path)
        require(base.protocol=="https" && base.userInfo==null && base.host.isNotBlank()){"Introduce una URL HTTPS válida."}
        val http=base.openConnection() as HttpURLConnection
        try {
            http.instanceFollowRedirects=false;http.connectTimeout=15000;http.readTimeout=90000
            if(config.token.isNotBlank()) http.setRequestProperty("Authorization","Bearer "+config.token)
            if(body!=null) {
                http.requestMethod="POST";http.doOutput=true;http.setRequestProperty("Content-Type","application/json; charset=utf-8")
                http.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code=http.responseCode
            if(code !in 200..299) {
                val detail=http.errorStream?.let { runCatching { JSONObject(String(it.limited(20000))).optJSONObject("error")?.str("message") }.getOrNull() }
                error("El proveedor respondió $code. "+detail.orEmpty().take(220))
            }
            return JSONObject(String(http.inputStream.limited(4_000_000),Charsets.UTF_8))
        } finally {http.disconnect()}
    }
    fun read(context:Context,image:Uri,config:Connection,prompt:String):String {
        val bmp=readBitmap(context,image)
        val bytes=ByteArrayOutputStream()
        try { check(bmp.compress(Bitmap.CompressFormat.JPEG,88,bytes)) } finally {bmp.recycle()}
        val imageUrl="data:image/jpeg;base64,"+Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)
        val content=JSONArray().put(obj("type" to "text","text" to prompt)).put(obj("type" to "image_url","image_url" to obj("url" to imageUrl)))
        val body=obj("model" to config.model,"messages" to JSONArray().put(obj("role" to "user","content" to content)))
        return request(config,"/chat/completions",body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }
}
