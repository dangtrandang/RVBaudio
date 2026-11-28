package com.rvbaudio.core.task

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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rvbaudio.MainActivity
import com.rvbaudio.RvbAudioApp
import com.rvbaudio.domain.model.TaskStatus
import com.rvbaudio.domain.model.TaskType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ForegroundTaskService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runnerJob: Job? = null
    @Volatile
    private var activeTaskId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val appContainer = (application as RvbAudioApp).appContainer

        when (intent?.action) {
            ACTION_PAUSE -> {
                val id = activeTaskId
                if (id != null) {
                    serviceScope.launch { appContainer.taskQueueManager.pauseTask(id) }
                }
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                val id = activeTaskId
                if (id != null) {
                    serviceScope.launch { appContainer.taskQueueManager.cancelTask(id) }
                }
                return START_NOT_STICKY
            }
        }

        val initialNotification = buildNotification("Đang chuẩn bị tác vụ nền...", 0, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        if (runnerJob?.isActive != true) {
            runnerJob = serviceScope.launch {
                try {
                    processQueue(appContainer)
                } finally {
                    activeTaskId = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun processQueue(appContainer: com.rvbaudio.app.di.AppContainer) {
        val dao = appContainer.backgroundTaskDao
        while (true) {
            val next = dao.getByStatus(TaskStatus.QUEUED).firstOrNull() ?: break
            activeTaskId = next.id
            when (next.taskType) {
                TaskType.DOWNLOAD_CHAPTERS -> {
                    appContainer.chapterDownloadExecutor.execute(next) { done, total, title ->
                        updateNotification("Đang tải ($done/$total): $title", done, total)
                    }
                }
                TaskType.TRANSLATE_CHAPTERS -> {
                    appContainer.chapterTranslateExecutor.execute(next) { done, total, title ->
                        updateNotification("Đang dịch ($done/$total): $title", done, total)
                    }
                }
                else -> {
                    dao.updateStatus(
                        taskId = next.id,
                        status = TaskStatus.FAILED,
                        errorMessage = "Unsupported taskType: ${next.taskType}",
                        retryCount = next.retryCount,
                        updatedAt = System.currentTimeMillis(),
                    )
                }
            }
        }
    }

    private fun updateNotification(text: String, progress: Int, max: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(text, progress, max))
    }

    private fun buildNotification(text: String, progress: Int, max: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ForegroundTaskService::class.java).apply { action = ACTION_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ForegroundTaskService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("RVBaudio")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress, max == 0)
            .addAction(0, "Tạm dừng", pauseIntent)
            .addAction(0, "Hủy", cancelIntent)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tác vụ nền RVBaudio",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val CHANNEL_ID = "rvbaudio_tasks"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_PAUSE = "com.rvbaudio.task.PAUSE"
        private const val ACTION_CANCEL = "com.rvbaudio.task.CANCEL"

        fun start(context: Context) {
            val intent = Intent(context, ForegroundTaskService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
