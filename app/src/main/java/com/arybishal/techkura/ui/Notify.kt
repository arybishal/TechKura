package com.arybishal.techkura.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.arybishal.techkura.MainActivity
import com.arybishal.techkura.R
import com.arybishal.techkura.data.AlertItem
import com.arybishal.techkura.data.NewsNotify
import com.arybishal.techkura.data.OfflinePrefetch
import com.arybishal.techkura.data.Prefs
import com.arybishal.techkura.data.LaunchFeed
import com.arybishal.techkura.data.AppsFeed
import java.util.Calendar
import kotlin.concurrent.thread

object Notify {
    private const val CHANNEL = "techkura_alerts"

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, alert: AlertItem) {
        if (!hasPermission(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "TechKura alerts", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Tech and AI news, phone launches and app updates" }
        )
        val open = when (alert.type) {
            "launch" -> "notifications"
            "update" -> "settings"
            "news", "ai" -> "article"
            else -> "notifications"
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("open", open)
            if (open == "article") putExtra("articleId", alert.targetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, alert.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            manager.notify(alert.id.hashCode(), notification)
        } catch (_: SecurityException) { }
    }


    /** Periodic latest-news check (user choice 2h/3h/off) via AlarmManager. */
    fun scheduleNewsChecks(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, NewsCheckReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 4243, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            val prefs = Prefs(context)
            val hours = if (prefs.notifyNews) prefs.newsNotifyHours else 0
            if (hours <= 0) {
                alarm.cancel(pending)
                return
            }
            val interval = hours * 3600_000L
            alarm.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + interval,
                interval,
                pending,
            )
        } catch (_: Exception) { }
    }
}

/**
 * Shared latest-news check (background alarm + app open when due):
 * fetch + cache everything offline, then notify up to 5 newest
 * important unseen stories. First ever run only seeds the seen list
 * so an update never floods the user with old headlines.
 * Blocking network work — call off-main. Returns new alerts.
 */
fun runNewsCheck(context: Context, force: Boolean = false): List<AlertItem> {
    val prefs = Prefs(context)
    if (!prefs.notifyNews || prefs.newsNotifyHours <= 0) return emptyList()
    val now = System.currentTimeMillis()
    val last = prefs.lastNewsNotifyCheck
    if (!force && last > 0 && now - last < prefs.newsNotifyHours * 3600_000L) {
        return emptyList()
    }
    val items = OfflinePrefetch.fetchAndCacheNews(prefs)
    try { LaunchFeed.refresh(prefs) } catch (_: Exception) { }
    try { AppsFeed.refresh(prefs) } catch (_: Exception) { }
    OfflinePrefetch.prefetchBodiesAndImages(prefs, items)
    prefs.lastNewsNotifyCheck = now
    val seen = prefs.notifiedNewsIds()
    if (last == 0L) {
        prefs.saveNotifiedNewsIds(NewsNotify.mergeSeen(seen, items.map { it.id }))
        return emptyList()
    }
    val picked = NewsNotify.pick(items, seen.toSet(), last, now)
    prefs.saveNotifiedNewsIds(NewsNotify.mergeSeen(seen, items.map { it.id }))
    if (picked.isEmpty()) return emptyList()
    val added = prefs.addAlerts(picked.map { NewsNotify.alertFor(it, now) })
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    if (!NewsNotify.isQuietHour(hour)) {
        added.forEach { Notify.post(context, it) }
    }
    return added
}

class NewsCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        thread {
            try {
                runNewsCheck(context.applicationContext, force = true)
                Notify.scheduleNewsChecks(context.applicationContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Notify.scheduleNewsChecks(context.applicationContext)
    }
}
