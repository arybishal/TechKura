package com.arybishal.techkura.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import com.arybishal.techkura.MainActivity
import com.arybishal.techkura.R
import com.arybishal.techkura.data.VoicePlayState
import com.arybishal.techkura.data.VoicePlayer

/**
 * Listen background playback (v2.3.0): foreground service +
 * platform MediaSession so reading continues with the screen off /
 * app backgrounded, with lockscreen + notification pause/resume/stop.
 * Playback itself stays in VoicePlayer; this service only owns the
 * session, the notification and the foreground lifetime.
 */
class ListenService : Service() {
    private var session: MediaSession? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(NotificationChannel(
                CHANNEL, "Listen", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Article reading playback controls"
            })
            session = MediaSession(this, "TechKuraListen").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() { VoicePlayer.togglePause(); refresh() }
                    override fun onPause() { VoicePlayer.togglePause(); refresh() }
                    override fun onStop() { VoicePlayer.stop(); stopSelf() }
                })
                isActive = true
            }
        } catch (_: Throwable) { }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_RESUME -> VoicePlayer.togglePause()
            ACTION_STOP -> { VoicePlayer.stop(); stopSelf(); return START_NOT_STICKY }
            else -> title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: title
        }
        if (VoicePlayer.state == VoicePlayState.IDLE ||
            VoicePlayer.state == VoicePlayState.ERROR) {
            stopSelf(); return START_NOT_STICKY
        }
        refresh()
        return START_NOT_STICKY
    }

    private fun refresh() {
        try {
            val playing = VoicePlayer.state == VoicePlayState.PLAYING ||
                VoicePlayer.state == VoicePlayState.LOADING
            session?.setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "TechKura Listen")
                .build())
            session?.setPlaybackState(PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_STOP or PlaybackState.ACTION_PLAY_PAUSE)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build())
            val open = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            fun action(code: Int, label: String, act: String, icon: Int) =
                Notification.Action.Builder(icon, label,
                    PendingIntent.getService(this, code,
                        Intent(this, ListenService::class.java).setAction(act),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    .build()
            val notification = Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(if (playing) "Reading article…" else "Paused")
                .setContentIntent(open)
                .setOngoing(playing)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(action(1, if (playing) "Pause" else "Resume",
                    ACTION_PAUSE_RESUME, android.R.drawable.ic_media_pause))
                .addAction(action(2, "Stop", ACTION_STOP,
                    android.R.drawable.ic_menu_close_clear_cancel))
                .setStyle(Notification.MediaStyle()
                    .setMediaSession(session?.sessionToken)
                    .setShowActionsInCompactView(0, 1))
                .build()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Throwable) { }
    }

    override fun onDestroy() {
        try { session?.release() } catch (_: Throwable) { }
        session = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "listen"
        private const val NOTIF_ID = 4201
        const val ACTION_PAUSE_RESUME = "com.arybishal.techkura.LISTEN_PAUSE_RESUME"
        const val ACTION_STOP = "com.arybishal.techkura.LISTEN_STOP"
        private const val EXTRA_TITLE = "title"
        @Volatile var title: String = "TechKura article"

        fun start(context: Context, articleTitle: String) {
            title = articleTitle.ifBlank { "TechKura article" }
            try {
                val intent = Intent(context, ListenService::class.java)
                    .putExtra(EXTRA_TITLE, title)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Throwable) { }
        }

        fun update(context: Context) {
            try {
                context.startService(Intent(context, ListenService::class.java))
            } catch (_: Throwable) { }
        }

        fun stop(context: Context) {
            try { context.stopService(Intent(context, ListenService::class.java)) }
            catch (_: Throwable) { }
        }
    }
}
