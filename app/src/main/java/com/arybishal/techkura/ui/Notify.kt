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
import com.arybishal.techkura.data.Countries
import com.arybishal.techkura.data.Prefs
import com.arybishal.techkura.data.PriceWatch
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
                .apply { description = "Price changes, AI launches and app updates" }
        )
        val open = when (alert.type) {
            "price" -> "mydevices"
            "update" -> "settings"
            else -> "notifications"
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("open", open)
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

    /** Periodic background price check (~every 6h) via AlarmManager. */
    fun schedulePriceChecks(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, PriceCheckReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 4242, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            alarm.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 6L * 3600 * 1000,
                6L * 3600 * 1000,
                pending,
            )
        } catch (_: Exception) { }
    }
}

/**
 * Shared price-check run (app open + background alarm): re-checks every
 * My Devices phone, records history, and alerts on >=1% moves.
 * Returns the new alerts created. Blocking network work — call off-main.
 */
fun runPriceChecks(context: Context, force: Boolean = false): List<AlertItem> {
    val prefs = Prefs(context)
    val devices = prefs.myDevices()
    if (devices.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()
    if (!force && now - prefs.lastPriceCheck < 3600_000L) return emptyList()
    prefs.lastPriceCheck = now
    val updated = mutableListOf<com.arybishal.techkura.data.MyDevice>()
    val alerts = mutableListOf<AlertItem>()
    for (device in devices) {
        val country = Countries.byCode(device.countryCode)
        val point = PriceWatch.checkPrice(device.phone, country)
        val previous = device.latest
        updated += PriceWatch.addPoint(device, point)
        if (previous != null && point.amount > 0 && previous.amount > 0 &&
            point.currency == previous.currency
        ) {
            val change = PriceWatch.detectChange(previous.amount, point.amount)
            if (change.direction != PriceWatch.Direction.SAME) {
                val dropped = change.direction == PriceWatch.Direction.DROPPED
                alerts += AlertItem(
                    id = "price-${device.phone.id}-$now",
                    key = "price:${device.phone.id}:${point.amount}:$now",
                    type = "price",
                    title = if (dropped) "Price dropped: ${device.phone.name}"
                        else "Price increased: ${device.phone.name}",
                    body = "Now ${Countries.format(point.amount, country)} in ${country.name} " +
                        "(was ${Countries.format(previous.amount, country)}, " +
                        "${"%.1f".format(change.percent)}% ${if (dropped) "down" else "up"}). " +
                        point.source + ".",
                    createdAt = now,
                    targetId = device.phone.id,
                )
            }
        }
    }
    prefs.saveMyDevices(updated)
    val newAlerts = if (alerts.isEmpty()) emptyList() else prefs.addAlerts(alerts)
    if (prefs.notifyPrice) newAlerts.forEach { Notify.post(context, it) }
    return newAlerts
}

class PriceCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        thread {
            try {
                runPriceChecks(context.applicationContext, force = true)
                Notify.schedulePriceChecks(context.applicationContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Notify.schedulePriceChecks(context.applicationContext)
    }
}
