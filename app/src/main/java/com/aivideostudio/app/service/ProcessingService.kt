package com.aivideostudio.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.aivideostudio.app.R
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.data.JobManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps long offline renders alive and shows a progress notification. */
class ProcessingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    // One collector for the service lifetime; onStartCommand may be called repeatedly.
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.processing_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                    description = getString(R.string.processing_channel_desc)
                }
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification("Preparing…", 0),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (collectorJob != null) return START_NOT_STICKY
        collectorJob = scope.launch {
            JobManager.jobs.collect { jobs ->
                val active = jobs.filter { it.status == JobStatus.RUNNING || it.status == JobStatus.QUEUED }
                if (active.isEmpty()) {
                    ServiceCompat.stopForeground(this@ProcessingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val current = active.firstOrNull { it.status == JobStatus.RUNNING } ?: active.first()
                    val pct = (current.progress * 100).toInt()
                    val text = "${current.title} — ${current.stage.ifBlank { "Queued" }} ($pct%)"
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIFICATION_ID, buildNotification(text, pct))
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(text: String, percent: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.processing_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, percent == 0)
            .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "processing"
        const val NOTIFICATION_ID = 42
    }
}
