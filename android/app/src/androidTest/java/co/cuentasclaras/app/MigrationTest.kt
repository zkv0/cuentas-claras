package co.cuentasclaras.app

import android.content.Context
import android.os.SystemClock
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MigrationTest {
    @Test fun restoresPreviousApkOriginBeforeFirstNativeSession() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val prefs=context.getSharedPreferences("cuentas-nativa",Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val s=Subject("Física del APK anterior",credits=3.0,rows=listOf(Grade("Parcial",100.0,4.5)),blocks=listOf(Block(1,"08:00","10:00")))
        val before=Book(listOf(Period("Semestre anterior",subjects=listOf(s),absences=mapOf("2026-11-02" to setOf(s.id)))))
        val saved=CountDownLatch(1)
        instrumentation.runOnMainSync {
            val source=WebView(context)
            source.settings.javaScriptEnabled=true
            source.settings.domStorageEnabled=true
            source.webViewClient=object:WebViewClient(){
                override fun onPageFinished(view:WebView,url:String){
                    view.evaluateJavascript("localStorage.setItem('calc-notas-v2',"+JSONObject.quote(Backup.encode(before))+")"){
                        view.destroy();saved.countDown()
                    }
                }
            }
            source.loadDataWithBaseURL("https://appassets.androidplatform.net/index.html","<html></html>","text/html","UTF-8",null)
        }
        assertTrue(saved.await(25,TimeUnit.SECONDS))
        ActivityScenario.launch(MainActivity::class.java).use {
            val timeout=SystemClock.elapsedRealtime()+25_000
            while(!prefs.getBoolean("migrated",false) && SystemClock.elapsedRealtime()<timeout) SystemClock.sleep(100)
            assertEquals(before,Backup.decode(requireNotNull(prefs.getString("book",null))))
        }
        prefs.edit().clear().putBoolean("migrated",true).commit()
    }

    @Test fun weeklyPngIncludesAllTimeSlots() {
        val p=Period(subjects=listOf(Subject("Sistemas de información",blocks=listOf(Block(1,"07:00","09:00"),Block(3,"18:00","20:00")))))
        val image=scheduleImage(p,0xff000000.toInt(),0xff222222.toInt(),0xffffffff.toInt(),0xff76ffaa.toInt())
        assertEquals(1800,image.width);assertTrue(image.height>=370);image.recycle()
    }
}
