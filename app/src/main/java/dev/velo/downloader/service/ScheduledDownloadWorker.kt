package dev.velo.downloader.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.velo.downloader.VeloApp
import dev.velo.downloader.data.db.DownloadStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

class ScheduledDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val KEY_MODE = "mode"
        private const val MODE_START_DOWNLOAD = "start_download"
        private const val MODE_AUTO_UPDATE = "auto_update"
        private const val KEY_DOWNLOAD_ID = "download_id"
        private const val PERIODIC_UPDATE_WORK = "velo_auto_update_extensions"

        fun scheduleDownload(
            context: Context,
            downloadId: Long,
            triggerAtMillis: Long,
            wifiOnly: Boolean
        ) {
            val delayMillis = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(1000L)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .build()

            val data = Data.Builder()
                .putString(KEY_MODE, MODE_START_DOWNLOAD)
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .build()

            val request = OneTimeWorkRequestBuilder<ScheduledDownloadWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "velo_scheduled_$downloadId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun schedulePeriodicExtensionUpdates(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val data = Data.Builder()
                .putString(KEY_MODE, MODE_AUTO_UPDATE)
                .build()
            val request = PeriodicWorkRequestBuilder<ScheduledDownloadWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_UPDATE_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? VeloApp ?: return Result.failure()
        return when (inputData.getString(KEY_MODE)) {
            MODE_START_DOWNLOAD -> {
                val id = inputData.getLong(KEY_DOWNLOAD_ID, -1L)
                if (id > 0L) {
                    runCatching { setForeground(createForegroundInfo()) }
                    app.coordinator.triggerScheduledDownload(id)
                    // Keep WorkManager foreground execution alive while scheduled download finishes
                    withTimeoutOrNull(10 * 60_000L) {
                        app.repository.downloadsFlow.first { list ->
                            val st = list.firstOrNull { it.download.id == id }?.download?.status
                            st == null ||
                                st == DownloadStatus.COMPLETED ||
                                st == DownloadStatus.FAILED ||
                                st == DownloadStatus.PAUSED ||
                                st == DownloadStatus.CANCELED
                        }
                    }
                }
                Result.success()
            }
            MODE_AUTO_UPDATE -> {
                app.extensions.runAutoUpdatesIfDue()
                Result.success()
            }
            else -> Result.success()
        }
    }

    private fun createForegroundInfo(): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                DownloadForegroundService.CHANNEL_ID,
                "Active Downloads",
                NotificationManager.IMPORTANCE_LOW
            )
            nm?.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(applicationContext, DownloadForegroundService.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Scheduled Download Starting")
            .setContentText("Preparing Velo engine...")
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                DownloadForegroundService.NOTIFICATION_ID + 1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(DownloadForegroundService.NOTIFICATION_ID + 1, notification)
        }
    }
}
