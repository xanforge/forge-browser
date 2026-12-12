package com.xanforge.forgebrowser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder

/** Background music playback with a foreground notification. */
class MusicService : Service() {
    private var player: MediaPlayer? = null
    private var title: String = "Forge Music"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val uri = intent.getStringExtra(EXTRA_URI)
                title = intent.getStringExtra(EXTRA_TITLE) ?: "Forge Music"
                if (uri != null) play(Uri.parse(uri))
            }
            ACTION_TOGGLE -> {
                player?.let { if (it.isPlaying) it.pause() else it.start() }
                notifyNow()
            }
            ACTION_STOP -> {
                player?.release(); player = null
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
        }
        return START_STICKY
    }

    private fun play(uri: Uri) {
        player?.release()
        player = MediaPlayer().apply {
            setDataSource(this@MusicService, uri)
            setOnPreparedListener { it.start(); notifyNow() }
            setOnCompletionListener {
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
            prepareAsync()
        }
        notifyNow()
    }

    private fun notifyNow() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Forge Music",
                    NotificationManager.IMPORTANCE_LOW),
            )
        }
        fun actionPending(action: String, code: Int): PendingIntent =
            PendingIntent.getService(
                this, code,
                Intent(this, MusicService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val playing = player?.isPlaying == true
        val notification: Notification = Notification.Builder(this, CHANNEL)
            .setContentTitle(title)
            .setContentText(if (playing) "Playing in background" else "Paused")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .addAction(0, if (playing) "⏸ Pause" else "▶ Play",
                actionPending(ACTION_TOGGLE, 1))
            .addAction(0, "⏹ Stop", actionPending(ACTION_STOP, 2))
            .build()
        startForeground(NOTIF_ID, notification)
    }

    override fun onDestroy() {
        player?.release(); player = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.xanforge.forgebrowser.MUSIC_PLAY"
        const val ACTION_TOGGLE = "com.xanforge.forgebrowser.MUSIC_TOGGLE"
        const val ACTION_STOP = "com.xanforge.forgebrowser.MUSIC_STOP"
        const val EXTRA_URI = "uri"
        const val EXTRA_TITLE = "title"
        private const val CHANNEL = "forge_music"
        private const val NOTIF_ID = 77
    }
}
