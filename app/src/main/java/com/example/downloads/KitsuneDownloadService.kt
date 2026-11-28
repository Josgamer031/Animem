package com.example.downloads

import android.app.Notification
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.example.R

@OptIn(UnstableApi::class)
class KitsuneDownloadService : DownloadService(
    OfflineMediaEngine.DOWNLOAD_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    OfflineMediaEngine.DOWNLOAD_NOTIFICATION_CHANNEL_ID,
    R.string.notification_channel_downloads_name,
    R.string.notification_channel_downloads_desc
) {
    private var notificationHelper: DownloadNotificationHelper? = null

    override fun getDownloadManager(): DownloadManager =
        OfflineMediaEngine.getDownloadManager(this)

    override fun getScheduler(): Scheduler? =
        runCatching { PlatformScheduler(this, JOB_ID) }.getOrNull()

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notRequirements: Int
    ): Notification {
        val helper = notificationHelper ?: DownloadNotificationHelper(
            this,
            OfflineMediaEngine.DOWNLOAD_NOTIFICATION_CHANNEL_ID
        ).also { notificationHelper = it }
        return helper.buildProgressNotification(
            this,
            R.drawable.ic_stat_kitsune,
            null,
            null,
            downloads,
            notRequirements
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel(this)
        return super.onStartCommand(intent, flags, startId)
    }

    companion object {
        private const val JOB_ID = 7711

        fun ensureNotificationChannel(context: Context) {
            runCatching {
                NotificationUtil.createNotificationChannel(
                    context,
                    OfflineMediaEngine.DOWNLOAD_NOTIFICATION_CHANNEL_ID,
                    R.string.notification_channel_downloads_name,
                    R.string.notification_channel_downloads_desc,
                    NotificationUtil.IMPORTANCE_LOW
                )
            }
        }
    }
}
