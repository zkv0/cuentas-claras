package co.cuentasclaras.app

import android.app.Application
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Appearance(val theme: String = "Grafito", val font: String = "Atkinson Hyperlegible Next", val radius: Int = 16,
    val contrast: Boolean = false, val accent: String = "#A5D9BF", val background: String = "#111713",
    val surface: String = "#1D2621", val ink: String = "#EBF2EC", val muted: String = "#B0C0B6")
data class Connection(val url: String = "", val model: String = "", val token: String = "", val remember: Boolean = false)

class Repository(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("cuentas-nativa", Context.MODE_PRIVATE)
    private val stored = prefs.getString("book", null)
    var message by mutableStateOf("")
    var book by mutableStateOf(stored?.let { runCatching { Backup.decode(it) }.onFailure {
        message = "No se pudo leer el archivo académico. Recupera una copia desde Ajustes."
    }.getOrNull() } ?: Book())
        private set
    var look by mutableStateOf(Appearance(prefs.getString("theme","Grafito")!!,prefs.getString("font","Atkinson Hyperlegible Next")!!,
        prefs.getInt("radius",16),prefs.getBoolean("contrast",false),prefs.getString("accent","#A5D9BF")!!,
        prefs.getString("background","#111713")!!,prefs.getString("surface","#1D2621")!!,
        prefs.getString("ink","#EBF2EC")!!,prefs.getString("muted","#B0C0B6")!!))
        private set
    var connection by mutableStateOf(loadConnection())
        private set
    private var undoBook: Book? by mutableStateOf(null)
    var savedThemes by mutableStateOf(readMap("themes"))
        private set
    var importedFonts by mutableStateOf(readMap("fonts"))
        private set
    private fun readMap(key:String): Map<String,String> {
        val data=JSONObject(prefs.getString(key,"{}") ?: "{}")
        return data.keys().asSequence().associateWith {data.getString(it)}
    }
    fun saveTheme(name:String,a:Appearance) {
        val colors=obj("background" to a.background,"surface" to a.surface,"accent" to a.accent,"ink" to a.ink,"muted" to a.muted)
        savedThemes=savedThemes+(name to colors.toString())
        prefs.edit().putString("themes",JSONObject(savedThemes).toString()).apply()
        changeLook(a.copy(theme=name))
    }
    fun chooseTheme(name:String) {
        val colors=savedThemes[name]?.let(::JSONObject)
        changeLook(if(colors==null) look.copy(theme=name) else look.copy(theme=name,background=colors.str("background"),
            surface=colors.str("surface"),accent=colors.str("accent"),ink=colors.str("ink"),muted=colors.str("muted")))
    }
    fun useImportedFont(name:String,file:java.io.File) {
        importedFonts=importedFonts+(name to file.name)
        prefs.edit().putString("fonts",JSONObject(importedFonts).toString()).apply()
        changeLook(look.copy(font=name))
    }
    val canUndo get() = undoBook != null
    val needsMigration get() = stored == null && !prefs.getBoolean("migrated",false)
    fun migrated() { prefs.edit().putBoolean("migrated",true).apply() }
    fun save(next: Book, undoable: Boolean = false) {
        val before = book
        check(prefs.edit().putString("book", Backup.encode(next)).commit()) { "No se pudo guardar en este dispositivo." }
        book = next
        undoBook = if (undoable) before else null
    }
    fun undo() { undoBook?.let { save(it) } }
    fun changeLook(next: Appearance) {
        prefs.edit().putString("theme",next.theme).putString("font",next.font).putInt("radius",next.radius)
            .putBoolean("contrast",next.contrast).putString("accent",next.accent).putString("background",next.background)
            .putString("surface",next.surface).putString("ink",next.ink).putString("muted",next.muted).apply()
        look = next
    }
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("cc-api", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("cc-api", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun loadConnection(): Connection = runCatching {
        val saved = prefs.getString("connection",null) ?: return Connection()
        val data = JSONObject(saved)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128, Base64.decode(data.getString("iv"),0)))
        val token = String(cipher.doFinal(Base64.decode(data.getString("token"),0)),Charsets.UTF_8)
        Connection(data.str("url"),data.str("model"),token,true)
    }.getOrDefault(Connection())
    fun connect(next: Connection) {
        val edit = prefs.edit().remove("connection")
        if (next.remember) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE,key()) }
            val token = cipher.doFinal(next.token.toByteArray())
            edit.putString("connection",obj("url" to next.url,"model" to next.model,"iv" to Base64.encodeToString(cipher.iv,2),
                "token" to Base64.encodeToString(token,2)).toString())
        }
        check(edit.commit()); connection = next
    }
    fun reset() {
        check(prefs.edit().clear().putBoolean("migrated",true).commit())
        if (java.io.File(getApplication<Application>().applicationInfo.dataDir,"app_webview").exists())
            android.webkit.WebStorage.getInstance().deleteAllData()
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keys.containsAlias("cc-api")) keys.deleteEntry("cc-api")
        val dir=java.io.File(getApplication<Application>().filesDir,"fonts")
        dir.listFiles()?.forEach { it.delete() }
        savedThemes=emptyMap(); importedFonts=emptyMap()
        book = Book(); look = Appearance(); connection = Connection(); undoBook = null
    }
}
