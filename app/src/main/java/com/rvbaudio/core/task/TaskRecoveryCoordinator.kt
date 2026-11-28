package com.rvbaudio.core.task

import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.storage.FileStorageManager
import com.rvbaudio.domain.model.TaskStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Recovers interrupted RUNNING tasks left behind when Android kills the process
 * and cleans up orphan .tmp files on application startup.
 */
class TaskRecoveryCoordinator(
    private val backgroundTaskDao: BackgroundTaskDao,
    private val fileStorageManager: FileStorageManager,
) {
    suspend fun recoverOnStartup(): Int = withContext(Dispatchers.IO) {
        fileStorageManager.cleanupOrphanTempFiles()

        val stuckRunning = backgroundTaskDao.getByStatus(TaskStatus.RUNNING)
        val now = System.currentTimeMillis()
        for (task in stuckRunning) {
            if (task.autoResume && task.retryCount < task.maxRetries) {
                backgroundTaskDao.updateStatus(
                    taskId = task.id,
                    status = TaskStatus.QUEUED,
                    errorMessage = "RECOVERED_AFTER_RESTART",
                    retryCount = task.retryCount + 1,
                    updatedAt = now,
                )
            } else {
                backgroundTaskDao.updateStatus(
                    taskId = task.id,
                    status = TaskStatus.PAUSED,
                    errorMessage = "INTERRUPTED_BY_SYSTEM",
                    retryCount = task.retryCount,
                    updatedAt = now,
                )
            }
        }
        stuckRunning.size
    }
}
