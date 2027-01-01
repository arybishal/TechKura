package com.arybishal.techkura.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local crash / ANR / last-error log (v2.3.0). No telemetry: entries
 * stay on the phone and are shown in Settings so the user can
 * screenshot exactly what failed instead of "app close bhayo".
 */
object CrashLog {
    private const val MAX_CHARS = 24_000
    @Volatile private var installed = false

    private fun file(context: Context) = File(context.filesDir, "crash_log.txt")

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                record(app, "CRASH", "${thread.name}: ${error.javaClass.name}: ${error.message ?: ""}",
                    error.stackTraceToString().take(6000))
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
        startAnrWatchdog(app)
    }

    /** Main-thread heartbeat: if the UI thread does not answer for
     *  ~10s, record an ANR-suspect entry with the main stack. */
    private fun startAnrWatchdog(context: Context) {
        try {
            val main = Handler(Looper.getMainLooper())
            Thread {
                var lastBeat = System.currentTimeMillis()
                var reportedAt = 0L
                while (true) {
                    try {
                        val sentAt = System.currentTimeMillis()
                        val answered = java.util.concurrent.atomic.AtomicBoolean(false)
                        main.post { answered.set(true); lastBeat = System.currentTimeMillis() }
                        Thread.sleep(5000)
                        val now = System.currentTimeMillis()
                        if (!answered.get() && now - sentAt > 9000 && now - reportedAt > 60_000) {
                            reportedAt = now
                            val stack = Looper.getMainLooper().thread.stackTrace
                                .take(30).joinToString("\n") { "  at $it" }
                            record(context, "ANR-SUSPECT",
                                "Main thread unresponsive >9s (last beat ${now - lastBeat}ms ago)", stack)
                        }
                    } catch (_: Throwable) { }
                }
            }.apply { isDaemon = true; name = "tk-anr-watchdog"; start() }
        } catch (_: Throwable) { }
    }

    @Synchronized
    fun record(context: Context, type: String, message: String, detail: String = "") {
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH).format(Date())
            val entry = "[$stamp] $type $message" +
                if (detail.isNotBlank()) "\n$detail" else ""
            val f = file(context)
            val old = if (f.exists()) f.readText() else ""
            f.writeText((entry + "\n\n" + old).take(MAX_CHARS))
        } catch (_: Throwable) { }
    }

    fun read(context: Context): String = try {
        file(context).takeIf { it.exists() }?.readText()?.trim().orEmpty()
    } catch (_: Throwable) { "" }

    fun clear(context: Context) {
        try { file(context).delete() } catch (_: Throwable) { }
    }

    /** One-line summary for Settings (screenshot-able). */
    fun summary(raw: String): String =
        raw.lineSequence().firstOrNull { it.isNotBlank() } ?: "No crashes recorded."
}
