package com.rvbaudio.core.task

import android.content.Context
import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.domain.model.TaskStatus
import com.rvbaudio.domain.model.TaskType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class TaskQueueManager(
    private val appContext: Context,
    private val backgroundTaskDao: BackgroundTaskDao,
) {
    private val json = Json { encodeDefaults = true }

    fun observeAllTasks(): Flow<List<BackgroundTaskEntity>> = backgroundTaskDao.observeAll()

    fun observeTasksForNovel(novelId: String): Flow<List<BackgroundTaskEntity>> =
        backgroundTaskDao.observeAll().map { tasks ->
            tasks.filter { it.novelId == novelId }
        }

    suspend fun enqueueDownloadChapters(
        novelId: String,
        chapterIds: List<String>,
    ): String? = withContext(Dispatchers.IO) {
        if (chapterIds.isEmpty()) return@withContext null
        val now = System.currentTimeMillis()
        val taskId = UUID.randomUUID().toString()
        val payload = json.encodeToString(DownloadChaptersPayload(novelId, chapterIds))
        backgroundTaskDao.insert(
            BackgroundTaskEntity(
                id = taskId,
                taskType = TaskType.DOWNLOAD_CHAPTERS,
                novelId = novelId,
                payloadJson = payload,
                status = TaskStatus.QUEUED,
                autoResume = true,
                totalItems = chapterIds.size,
                completedItems = 0,
                currentItemId = null,
                retryCount = 0,
                maxRetries = 3,
                createdAt = now,
                updatedAt = now,
            ),
        )
        ForegroundTaskService.start(appContext)
        taskId
    }

    suspend fun enqueueTranslateChapters(
        novelId: String,
        chapterIds: List<String>,
    ): String? = withContext(Dispatchers.IO) {
        if (chapterIds.isEmpty()) return@withContext null
        val now = System.currentTimeMillis()
        val taskId = UUID.randomUUID().toString()
        val payload = json.encodeToString(TranslateChaptersPayload(novelId, chapterIds))
        backgroundTaskDao.insert(
            BackgroundTaskEntity(
                id = taskId,
                taskType = TaskType.TRANSLATE_CHAPTERS,
                novelId = novelId,
                payloadJson = payload,
                status = TaskStatus.QUEUED,
                autoResume = true,
                totalItems = chapterIds.size,
                completedItems = 0,
                currentItemId = null,
                retryCount = 0,
                maxRetries = 3,
                createdAt = now,
                updatedAt = now,
            ),
        )
        ForegroundTaskService.start(appContext)
        taskId
    }

    suspend fun pauseTask(taskId: String) = withContext(Dispatchers.IO) {
        val task = backgroundTaskDao.getById(taskId) ?: return@withContext
        backgroundTaskDao.updateStatus(
            taskId = taskId,
            status = TaskStatus.PAUSED,
            errorMessage = null,
            retryCount = task.retryCount,
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun resumeTask(taskId: String) = withContext(Dispatchers.IO) {
        val task = backgroundTaskDao.getById(taskId) ?: return@withContext
        backgroundTaskDao.updateStatus(
            taskId = taskId,
            status = TaskStatus.QUEUED,
            errorMessage = null,
            retryCount = task.retryCount,
            updatedAt = System.currentTimeMillis(),
        )
        ForegroundTaskService.start(appContext)
    }

    suspend fun cancelTask(taskId: String) = withContext(Dispatchers.IO) {
        val task = backgroundTaskDao.getById(taskId) ?: return@withContext
        backgroundTaskDao.updateStatus(
            taskId = taskId,
            status = TaskStatus.CANCELLED,
            errorMessage = null,
            retryCount = task.retryCount,
            updatedAt = System.currentTimeMillis(),
        )
    }
}
