package com.xanforge.forgebrowser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.xanforge.forgebrowser.core.DownloadState
import com.xanforge.forgebrowser.core.formatBytes

/**
 * Foreground service keeping downloads alive when the app is
 * backgrounded (Phoenix-style persistent downloads). Shows progress
 * with pause/cancel actions; stops itself when nothing is active.
 */
class DownloadService : Service() {

    private var lastUpdateMs = 0L
    private val listener: () -> Unit = { refresh() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        DownloadEngine.init(this)
        ensureChannel(this)
        DownloadEngine.addListener(listener)
        startForeground(NOTIF_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> intent.getStringExtra(EXTRA_ID)?.let { DownloadEngine.pause(it) }
            ACTION_CANCEL -> intent.getStringExtra(EXTRA_ID)?.let { DownloadEngine.cancel(it) }
            ACTION_RESUME -> intent.getStringExtra(EXTRA_ID)?.let { DownloadEngine.resume(it) }
        }
        refresh(force = true)
        return START_STICKY
    }

    override fun onDestroy() {
        DownloadEngine.removeListener(listener)
        super.onDestroy()
    }

    private fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateMs < 700L) return
        lastUpdateMs = now
        val active = DownloadEngine.queue.all().filter { it.state.isActive }
        if (active.none { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val tasks = DownloadEngine.queue.all().filter { it.state.isActive }
        val current = tasks.firstOrNull { it.state == DownloadState.DOWNLOADING }
            ?: tasks.firstOrNull()
        val title = current?.fileName ?: "Forge downloads"
        val percent = current?.progressPercent
        val text = when {
            current == null -> "No active downloads"
            percent != null ->
                "$percent% · ${formatBytes(current.downloadedBytes)} / ${formatBytes(current.totalBytes)}"
            else -> "${formatBytes(current.downloadedBytes)} downloaded"
        }
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, DownloadsActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (percent != null) builder.setProgress(100, percent, false)
        else builder.setProgress(0, 0, true)
        if (current != null) {
            builder.addAction(
                Notification.Action.Builder(
                    null, "Pause",
                    serviceIntent(ACTION_PAUSE, current.id, 1),
                ).build(),
            )
            builder.addAction(
                Notification.Action.Builder(
                    null, "Cancel",
                    serviceIntent(ACTION_CANCEL, current.id, 2),
                ).build(),
            )
        }
        return builder.build()
    }

    private fun serviceIntent(action: String, id: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply {
            this.action = action
            putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val CHANNEL_ID = "forge_downloads"
        private const val NOTIF_ID = 4201
        const val ACTION_PAUSE = "com.xanforge.forgebrowser.PAUSE"
        const val ACTION_CANCEL = "com.xanforge.forgebrowser.CANCEL"
        const val ACTION_RESUME = "com.xanforge.forgebrowser.RESUME"
        private const val EXTRA_ID = "task_id"

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Downloads",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply { description = "Download progress" },
                )
            }
        }

        fun start(ctx: Context) {
            ensureChannel(ctx)
            val intent = Intent(ctx, DownloadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent)
            }
        }
    }
}
