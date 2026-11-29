package dev.velo.downloader.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dev.velo.downloader.MainActivity
import dev.velo.downloader.R
import dev.velo.downloader.VeloApp
import dev.velo.downloader.ui.common.Formatters
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class DownloadForegroundService : LifecycleService() {

    companion object {
        const val CHANNEL_ID = "velo_downloads"
        const val COMPLETED_CHANNEL_ID = "velo_completed"
        const val NOTIFICATION_ID = 4096
        const val EXTRA_OPEN_DOWNLOAD_ID = "dev.velo.downloader.EXTRA_OPEN_DOWNLOAD_ID"
        private const val ACTION_PAUSE_ALL = "dev.velo.downloader.ACTION_PAUSE_ALL"
        private const val WAKELOCK_TAG = "Velo:DownloadWakeLock"

        fun start(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun notifyCompleted(
            context: Context,
            downloadId: Long,
            fileName: String,
            totalBytes: Long
        ) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        COMPLETED_CHANNEL_ID,
                        "Completed Downloads",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Notifies when files finish downloading"
                    }
                    nm.createNotificationChannel(channel)
                }
                val openIntent = PendingIntent.getActivity(
                    context,
                    downloadId.toInt(),
                    Intent(context, MainActivity::class.java).apply {
                        putExtra(EXTRA_OPEN_DOWNLOAD_ID, downloadId)
                        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val sizeLabel = if (totalBytes > 0L) Formatters.formatBytes(totalBytes) else "Completed"
                val notification = NotificationCompat.Builder(context, COMPLETED_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(fileName)
                    .setContentText("Download complete • $sizeLabel")
                    .setAutoCancel(true)
                    .setContentIntent(openIntent)
                    .addAction(android.R.drawable.ic_menu_view, "Open", openIntent)
                    .build()
                nm.notify(5000 + (downloadId.toInt() and 0x0FFF), notification)
            }
        }
    }

    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private val wakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG)?.apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    @SuppressLint("WakelockTimeout")
    private fun updateWakeLock(shouldHold: Boolean) {
        runCatching {
            val lock = wakeLock ?: return
            if (shouldHold) {
                if (!lock.isHeld) lock.acquire()
            } else {
                if (lock.isHeld) lock.release()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val initial = buildNotification(activeCount = 1, totalSpeed = 0L, overallProgress = -1, title = "Starting Velo Engine...")
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    initial,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, initial)
            }
        }.isSuccess
        if (!started) {
            stopSelf()
            return
        }

        val app = application as VeloApp
        var lastNotifyTime = 0L
        var lastNotifyKey = ""
        lifecycleScope.launch {
            combine(
                app.repository.downloadsFlow,
                app.repository.settingsFlow
            ) { items, settings ->
                items to settings.keepCpuAwake
            }.collectLatest { (items, keepAwake) ->
                val active = items.map { it.download }.filter { it.isActive }
                if (active.isEmpty()) {
                    lastNotifyKey = ""
                    updateWakeLock(false)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    updateWakeLock(keepAwake)
                    val totalSpeed = active.sumOf { it.speedBytesPerSec }
                    val knownTotals = active.filter { it.totalBytes > 0L }
                    val progress = if (knownTotals.isNotEmpty()) {
                        val sumTotal = knownTotals.sumOf { it.totalBytes }.coerceAtLeast(1L)
                        val sumDone = knownTotals.sumOf { it.downloadedBytes }
                        ((sumDone * 100L) / sumTotal).toInt().coerceIn(0, 100)
                    } else {
                        -1
                    }
                    val title = if (active.size == 1) {
                        active.first().fileName
                    } else {
                        "${active.size} active downloads"
                    }
                    val now = System.currentTimeMillis()
                    val notifyKey = "${active.size}:$title:$progress"
                    if (notifyKey != lastNotifyKey || now - lastNotifyTime >= 900L) {
                        lastNotifyKey = notifyKey
                        lastNotifyTime = now
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            buildNotification(active.size, totalSpeed, progress, title)
                        )
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_PAUSE_ALL) {
            (application as VeloApp).coordinator.pauseAll()
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int) {
        (application as? VeloApp)?.coordinator?.pauseAllForTimeout()
        updateWakeLock(false)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        (application as? VeloApp)?.coordinator?.pauseAllForTimeout()
        updateWakeLock(false)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        updateWakeLock(false)
        super.onDestroy()
    }

    private fun buildNotification(
        activeCount: Int,
        totalSpeed: Long,
        overallProgress: Int,
        title: String
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_PAUSE_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val speedText = if (totalSpeed > 0L) "${Formatters.formatSpeed(totalSpeed)} • " else ""
        val contentText = when {
            overallProgress >= 0 -> "$speedText$overallProgress% ($activeCount active)"
            else -> "${speedText}Downloading ($activeCount active)"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setProgress(100, overallProgress.coerceAtLeast(0), overallProgress < 0)
            .addAction(android.R.drawable.ic_media_pause, "Pause All", pauseIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.download_channel_desc)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}
