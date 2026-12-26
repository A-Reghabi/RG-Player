package com.rgplayer.android.library

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rgplayer.android.MainActivity
import com.rgplayer.android.R
import com.rgplayer.android.RgPlayerApplication
import com.rgplayer.shared.model.ScanProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service keeping massive local library scans (e.g. 64 GB / 10,000+ songs)
 * running smoothly at full speed even when the user leaves the app or locks the screen,
 * with a live Android progress notification.
 */
class RgPlayerLibraryScanService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifyMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = (application as RgPlayerApplication).store
        val initialProgress = store.uiState.value.scanProgress
        if (!initialProgress.isScanning) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        val notification = buildNotification(initialProgress)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                SCAN_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(SCAN_NOTIFICATION_ID, notification)
        }

        if (observerJob == null) {
            observerJob = serviceScope.launch {
                store.uiState
                    .map { it.scanProgress }
                    .distinctUntilChanged()
                    .collect { progress ->
                        if (!progress.isScanning) {
                            releaseWakeLock()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                stopForeground(STOP_FOREGROUND_REMOVE)
                            } else {
                                @Suppress("DEPRECATION")
                                stopForeground(true)
                            }
                            stopSelf()
                        } else {
                            val now = System.currentTimeMillis()
                            if (now - lastNotifyMs >= NOTIFY_THROTTLE_MS || progress.scannedFiles == progress.totalFiles) {
                                lastNotifyMs = now
                                val nm = getSystemService(NotificationManager::class.java)
                                nm?.notify(SCAN_NOTIFICATION_ID, buildNotification(progress))
                            }
                        }
                    }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        observerJob = null
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RG Player:LibraryScan")?.apply {
                setReferenceCounted(false)
                acquire(15L * 60L * 1000L) // Safe 15-minute ceiling
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
            wakeLock = null
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(SCAN_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    SCAN_CHANNEL_ID,
                    "Library Scanning",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shows progress while scanning your local music folders in the background"
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(progress: ScanProgress): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            102,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (progress.totalFiles > 0) {
            "Scanning library (${progress.scannedFiles} / ${progress.totalFiles})"
        } else {
            "Discovering local music files..."
        }
        val subtitle = progress.currentFile.ifBlank { "Scanning in background..." }

        return NotificationCompat.Builder(this, SCAN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_rg_player)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent)
            .setProgress(progress.totalFiles, progress.scannedFiles, progress.totalFiles <= 0)
            .build()
    }

    companion object {
        const val SCAN_CHANNEL_ID = "rgplayer_library_scan"
        const val SCAN_NOTIFICATION_ID = 1002
        private const val NOTIFY_THROTTLE_MS = 350L

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, RgPlayerLibraryScanService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
