package com.example.tvcast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Lightweight foreground service keeping the local HTTP stream proxy active when the user
 * minimizes KitsuneStream or turns off the phone screen while casting independently to a Smart TV.
 */
class TvCastForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            onStopRequested?.invoke()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        val tvName = intent?.getStringExtra(EXTRA_TV_NAME).orEmpty().ifBlank { "Smart TV" }
        val mediaLabel = intent?.getStringExtra(EXTRA_MEDIA_LABEL).orEmpty()
        ensureChannel()
        val notification = buildNotification(tvName, mediaLabel)
        runCatching {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.cast_tv_notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.cast_tv_notif_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(tvName: String, mediaLabel: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TvCastForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(R.string.cast_tv_connected_playing, tvName)
        val content = mediaLabel.ifBlank { getString(R.string.cast_tv_independent_badge) }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.cast_tv_notif_stop), stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "kitsune_independent_tv_cast"
        private const val NOTIFICATION_ID = 4208
        private const val ACTION_STOP = "com.example.tvcast.ACTION_STOP"
        private const val EXTRA_TV_NAME = "tv_name"
        private const val EXTRA_MEDIA_LABEL = "media_label"

        @Volatile
        var onStopRequested: (() -> Unit)? = null

        fun startOrUpdate(context: Context, tvName: String, mediaLabel: String) {
            val intent = Intent(context, TvCastForegroundService::class.java).apply {
                putExtra(EXTRA_TV_NAME, tvName)
                putExtra(EXTRA_MEDIA_LABEL, mediaLabel)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, TvCastForegroundService::class.java))
            }
        }
    }
}
