package com.rvbaudio.core.task

import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.domain.model.TaskStatus
import com.rvbaudio.domain.model.TranslationStatus
import com.rvbaudio.domain.service.TranslateChapterResult
import com.rvbaudio.domain.service.TranslationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class ChapterTranslateExecutor(
    private val backgroundTaskDao: BackgroundTaskDao,
    private val chapterDao: ChapterDao,
    private val translationManager: TranslationManager,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun execute(
        task: BackgroundTaskEntity,
        onProgress: (completed: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ) = withContext(Dispatchers.IO) {
        val payload = runCatching {
            json.decodeFromString<TranslateChaptersPayload>(task.payloadJson)
        }.getOrNull()

        if (payload == null || payload.chapterIds.isEmpty()) {
            backgroundTaskDao.updateStatus(
                taskId = task.id,
                status = TaskStatus.FAILED,
                errorMessage = "Invalid translate payload",
                retryCount = task.retryCount,
                updatedAt = System.currentTimeMillis(),
            )
            return@withContext
        }

        backgroundTaskDao.updateStatus(
            taskId = task.id,
            status = TaskStatus.RUNNING,
            errorMessage = null,
            retryCount = task.retryCount,
            updatedAt = System.currentTimeMillis(),
        )

        val total = payload.chapterIds.size
        var completed = 0
        var failedCount = 0
        var lastError: String? = null

        for (chapterId in payload.chapterIds) {
            val latestTask = backgroundTaskDao.getById(task.id)
            if (latestTask == null ||
                latestTask.status == TaskStatus.PAUSED ||
                latestTask.status == TaskStatus.CANCELLED
            ) {
                return@withContext
            }

            val chapter = chapterDao.getById(chapterId)
            if (chapter == null || chapter.translationStatus == TranslationStatus.TRANSLATED) {
                completed++
                backgroundTaskDao.updateProgress(task.id, completed, chapterId, System.currentTimeMillis())
                continue
            }

            onProgress(completed, total, chapter.titleOriginal)
            backgroundTaskDao.updateProgress(task.id, completed, chapterId, System.currentTimeMillis())

            when (val res = translationManager.translateChapter(payload.novelId, chapterId)) {
                is TranslateChapterResult.Success -> Unit
                is TranslateChapterResult.Failure -> {
                    failedCount++
                    lastError = res.reason
                }
            }

            completed++
            backgroundTaskDao.updateProgress(task.id, completed, chapterId, System.currentTimeMillis())
            onProgress(completed, total, chapter.titleOriginal)
        }

        val finalStatus = if (failedCount == total && total > 0) TaskStatus.FAILED else TaskStatus.COMPLETED
        backgroundTaskDao.updateStatus(
            taskId = task.id,
            status = finalStatus,
            errorMessage = lastError,
            retryCount = task.retryCount,
            updatedAt = System.currentTimeMillis(),
        )
    }
}
