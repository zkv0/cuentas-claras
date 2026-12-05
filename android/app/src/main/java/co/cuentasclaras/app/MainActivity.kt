package co.cuentasclaras.app

import android.os.Bundle
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val repo: Repository by viewModels()
    private var legacy: WebView? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        var loading by mutableStateOf(repo.needsMigration && File(applicationInfo.dataDir,"app_webview").exists())
        setContent { AppTheme(repo.look,repo.importedFonts[repo.look.font]) { if (loading) Surface { Text("Recuperando tus semestres…") } else Planner(repo) } }
        if (loading) migrate { loading = false }
    }
    // The previous APK kept its data under this local origin. This reader runs once,
    // never renders the app and makes no network requests.
    @Suppress("SetJavaScriptEnabled")
    private fun migrate(finish: () -> Unit) {
        val reader = WebView(this)
        legacy = reader
        reader.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; blockNetworkLoads = true; allowFileAccess = false; allowContentAccess = false }
        reader.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript("JSON.stringify(Object.fromEntries(Object.keys(localStorage).filter(k => /^(calc-notas-|cuentas-claras-|nota-clara-)/.test(k)).map(k => [k,localStorage.getItem(k)])))") { raw ->
                    if (isDestroyed || isFinishing) return@evaluateJavascript
                    runCatching {
                        if (raw != null && raw != "null") {
                            val entries = JSONObject(JSONArray("[$raw]").getString(0))
                            val data = entries.str("calc-notas-v2")
                            if (data.isNotBlank()) repo.save(Backup.decode(data))
                            val previous = entries.str("calc-notas-ai")
                            if (previous.isNotBlank()) {
                                val ai = JSONObject(previous)
                                if (ai.str("baseUrl").startsWith("https://"))
                                    repo.connect(Connection(ai.str("baseUrl"),ai.str("model"),ai.str("apiKey"),true))
                            }
                            val theme = mapOf("rose" to "Rosa","red" to "Carmesí","white" to "Porcelana","blue" to "Cielo",
                                "eclipse" to "Eclipse","jade" to "Jade","amber" to "Ámbar")
                            repo.changeLook(repo.look.copy(theme=theme[entries.str("cuentas-claras-theme")] ?: "Grafito",
                                radius=entries.str("cuentas-claras-radius").toIntOrNull()?.coerceIn(0,32) ?: 16,
                                contrast=entries.str("cuentas-claras-high-contrast")=="true"))
                        }
                        repo.migrated()
                        disposeReader()
                    }.onFailure { repo.message = "La migración no se completó. Puedes restaurar tu copia JSON en Ajustes."; disposeReader() }
                    finish()
                }
            }
        }
        reader.loadDataWithBaseURL("https://appassets.androidplatform.net/index.html","<html></html>","text/html","UTF-8",null)
    }
    private fun disposeReader() { legacy?.destroy(); legacy = null }
    override fun onDestroy() { disposeReader(); super.onDestroy() }
}
