package com.arybishal.techkura

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.arybishal.techkura.data.CrashLog
import com.arybishal.techkura.ui.Notify
import com.arybishal.techkura.ui.TechKuraApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light masthead => dark status-bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        // Non-essential startup work must never block/crash launch.
        try { CrashLog.install(this) } catch (_: Throwable) { }
        try { Notify.scheduleNewsChecks(this) } catch (_: Exception) { }
        // v2.3.1 audio removed: delete downloaded voice packs + prefs once.
        Thread {
            try {
                java.io.File(filesDir, "voices").deleteRecursively()
                getSharedPreferences("techkura", MODE_PRIVATE).edit()
                    .remove("voice_kind").remove("kokoro_speaker")
                    .remove("voice_last_error").remove("listen_speed").apply()
            } catch (_: Throwable) { }
        }.start()
        val open = intent?.getStringExtra("open") ?: ""
        val articleId = intent?.getStringExtra("articleId") ?: ""
        setContent { TechKuraApp(open, articleId) }
    }
}
