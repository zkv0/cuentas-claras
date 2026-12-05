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

class MainActivity : ComponentActivity() {
    private val repo: Repository by viewModels()
    private var legacy: WebView? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        var loading by mutableStateOf(repo.needsMigration && File(applicationInfo.dataDir,"app_webview").exists())
        setContent { AppTheme(repo.look) { if (loading) Surface { Text("Recuperando tus semestres…") } else Planner(repo) } }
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
                view.evaluateJavascript("localStorage.getItem('calc-notas-v2')") { raw ->
                    if (isDestroyed || isFinishing) return@evaluateJavascript
                    runCatching {
                        if (raw != null && raw != "null") {
                            val data = JSONArray("[$raw]").getString(0)
                            repo.save(Backup.decode(data))
                        }
                        repo.migrated()
                        view.evaluateJavascript("localStorage.clear()") { disposeReader() }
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
