package com.rvbaudio.core.task

import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.data.repository.SiteProfileRepository
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.model.TaskStatus
import com.rvbaudio.domain.model.VersionType
import com.rvbaudio.domain.service.ExtractionEngine
import com.rvbaudio.domain.service.ImportCoordinator
import com.rvbaudio.domain.service.TextBlockParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class ChapterDownloadExecutor(
    private val backgroundTaskDao: BackgroundTaskDao,
    private val chapterDao: ChapterDao,
    private val chapterVersionDao: ChapterVersionDao,
    private val siteProfileRepository: SiteProfileRepository,
    private val importCoordinator: ImportCoordinator,
    private val extractionEngine: ExtractionEngine,
    private val textBlockParser: TextBlockParser,
    private val chapterVersionStore: ChapterVersionStore,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun execute(
        task: BackgroundTaskEntity,
        onProgress: (completed: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ) = withContext(Dispatchers.IO) {
        val payload = runCatching {
            json.decodeFromString<DownloadChaptersPayload>(task.payloadJson)
        }.getOrNull()

        if (payload == null || payload.chapterIds.isEmpty()) {
            backgroundTaskDao.updateStatus(
                taskId = task.id,
                status = TaskStatus.FAILED,
                errorMessage = "Invalid download payload",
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
            if (chapter == null) {
                completed++
                backgroundTaskDao.updateProgress(task.id, completed, chapterId, System.currentTimeMillis())
                continue
            }

            // Idempotent check: skip if ORIGINAL READY already exists
            val existingOriginal = chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.ORIGINAL)
            if (existingOriginal != null) {
                chapterDao.updateDownloadStatus(chapterId, DownloadStatus.DOWNLOADED, System.currentTimeMillis())
                completed++
                backgroundTaskDao.updateProgress(task.id, completed, chapterId, System.currentTimeMillis())
                onProgress(completed, total, chapter.titleOriginal)
                continue
            }

            val sourceUrl = chapter.sourceUrl
            if (sourceUrl.isNullOrBlank()) {
                failedCount++
                completed++
                chapterDao.updateDownloadStatus(chapterId, DownloadStatus.FAILED, System.currentTimeMillis())
                backgroundTaskDao.updateProgress(task.id, completed, chapterId, System.currentTimeMillis())
                continue
            }

            val now = System.currentTimeMillis()
            chapterDao.updateDownloadStatus(chapterId, DownloadStatus.DOWNLOADING, now)
            backgroundTaskDao.updateProgress(task.id, completed, chapterId, now)
            onProgress(completed, total, chapter.titleOriginal)

            val domain = extractionEngine.extractDomain(sourceUrl)
            val profile = siteProfileRepository.getByDomain(domain)
            val rules = profile?.let { siteProfileRepository.parseRules(it) }

            try {
                val snapshot = importCoordinator.fetchSnapshot(sourceUrl)
                val extracted = extractionEngine.extractChapter(snapshot, rules)
                val blocks = textBlockParser.parseToBlocks(extracted.content)
                if (blocks.isEmpty()) {
                    throw IllegalStateException("Nội dung chương rỗng sau trích xuất")
                }

                when (
                    val saveRes = chapterVersionStore.saveNewVersion(
                        novelId = payload.novelId,
                        chapterId = chapterId,
                        versionType = VersionType.ORIGINAL,
                        blocks = blocks,
                        setAsActive = true,
                    )
                ) {
                    is SaveVersionResult.Success -> {
                        chapterDao.updateDownloadStatus(chapterId, DownloadStatus.DOWNLOADED, System.currentTimeMillis())
                        profile?.let { siteProfileRepository.recordSuccess(it.id) }
                    }
                    is SaveVersionResult.Rejected -> {
                        chapterDao.updateDownloadStatus(chapterId, DownloadStatus.DOWNLOADED, System.currentTimeMillis())
                    }
                    is SaveVersionResult.StorageError -> {
                        failedCount++
                        lastError = saveRes.reason
                        chapterDao.updateDownloadStatus(chapterId, DownloadStatus.FAILED, System.currentTimeMillis())
                    }
                }
            } catch (t: Throwable) {
                failedCount++
                lastError = t.message ?: "Lỗi tải chương"
                chapterDao.updateDownloadStatus(chapterId, DownloadStatus.FAILED, System.currentTimeMillis())
                profile?.let { siteProfileRepository.recordFailure(it.id) }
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
