package com.rvbaudio.data.repository

import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.dao.ReadingProgressDao
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.core.storage.StorageReadResult
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.VersionType
import com.rvbaudio.domain.service.ParsedChapter
import com.rvbaudio.domain.service.TextBlockParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

data class ImportChaptersReport(
    val importedCount: Int,
    val failedCount: Int,
    val lastError: String? = null,
)

sealed interface ChapterContentResult {
    data class Ready(
        val chapter: ChapterEntity,
        val version: ChapterVersionEntity,
        val blocks: List<TextBlock>,
    ) : ChapterContentResult

    data class MissingContent(
        val chapter: ChapterEntity,
        val reason: String,
    ) : ChapterContentResult

    data class CorruptedContent(
        val chapter: ChapterEntity,
        val reason: String,
    ) : ChapterContentResult

    data object ChapterNotFound : ChapterContentResult
}

class ChapterRepository(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val chapterVersionDao: ChapterVersionDao,
    private val readingProgressDao: ReadingProgressDao,
    private val chapterVersionStore: ChapterVersionStore,
    private val textBlockParser: TextBlockParser,
) {
    fun observeChapters(novelId: String): Flow<List<ChapterEntity>> =
        chapterDao.observeByNovelId(novelId)

    suspend fun getChapters(novelId: String): List<ChapterEntity> = withContext(Dispatchers.IO) {
        chapterDao.getByNovelId(novelId)
    }

    suspend fun getChapterById(chapterId: String): ChapterEntity? = withContext(Dispatchers.IO) {
        chapterDao.getById(chapterId)
    }

    fun observeReadingProgress(novelId: String): Flow<ReadingProgressEntity?> =
        readingProgressDao.observeByNovelId(novelId)

    suspend fun getReadingProgress(novelId: String): ReadingProgressEntity? = withContext(Dispatchers.IO) {
        readingProgressDao.getByNovelId(novelId)
    }

    suspend fun saveReadingProgress(progress: ReadingProgressEntity) = withContext(Dispatchers.IO) {
        readingProgressDao.upsert(progress)
    }

    suspend fun deleteChapter(chapterId: String) = withContext(Dispatchers.IO) {
        chapterDao.softDelete(chapterId, System.currentTimeMillis())
    }

    suspend fun importChapters(
        novelId: String,
        parsedChapters: List<ParsedChapter>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): ImportChaptersReport = withContext(Dispatchers.IO) {
        if (parsedChapters.isEmpty()) return@withContext ImportChaptersReport(0, 0)
        val novel = novelDao.getById(novelId)
            ?: return@withContext ImportChaptersReport(0, parsedChapters.size, "Không tìm thấy truyện")

        var nextOrder = (chapterDao.getMaxChapterOrder(novelId) ?: 0) + 1
        var imported = 0
        var failed = 0
        var lastError: String? = null

        parsedChapters.forEachIndexed { index, parsed ->
            val now = System.currentTimeMillis()
            val blocks = textBlockParser.parseToBlocks(parsed.rawContent)
            if (blocks.isEmpty()) {
                failed++
                lastError = "Chương \"${parsed.title}\" không có nội dung hợp lệ"
                onProgress(index + 1, parsedChapters.size)
                return@forEachIndexed
            }

            val chapterId = UUID.randomUUID().toString()
            val chapter = ChapterEntity(
                id = chapterId,
                novelId = novelId,
                chapterOrder = nextOrder,
                titleOriginal = parsed.title.trim(),
                downloadStatus = DownloadStatus.DOWNLOADED,
                createdAt = now,
                updatedAt = now,
            )
            chapterDao.upsert(chapter)

            when (
                val saveResult = chapterVersionStore.saveNewVersion(
                    novelId = novelId,
                    chapterId = chapterId,
                    versionType = VersionType.ORIGINAL,
                    blocks = blocks,
                    setAsActive = true,
                    nowMillis = now,
                )
            ) {
                is SaveVersionResult.Success -> {
                    imported++
                    nextOrder++
                }
                is SaveVersionResult.Rejected -> {
                    chapterDao.softDelete(chapterId, now)
                    failed++
                    lastError = saveResult.reason
                }
                is SaveVersionResult.StorageError -> {
                    chapterDao.softDelete(chapterId, now)
                    failed++
                    lastError = saveResult.reason
                }
            }
            onProgress(index + 1, parsedChapters.size)
        }

        if (imported > 0) {
            novelDao.upsert(novel.copy(updatedAt = System.currentTimeMillis()))
        }

        ImportChaptersReport(
            importedCount = imported,
            failedCount = failed,
            lastError = lastError,
        )
    }

    suspend fun loadChapterContent(
        chapterId: String,
        preferredVersionId: String? = null,
    ): ChapterContentResult = withContext(Dispatchers.IO) {
        val chapter = chapterDao.getById(chapterId) ?: return@withContext ChapterContentResult.ChapterNotFound
        val versionId = preferredVersionId ?: chapter.activeVersionId
            ?: return@withContext ChapterContentResult.MissingContent(
                chapter = chapter,
                reason = "Chương này chưa có nội dung được tải hoặc nhập.",
            )

        val version = chapterVersionDao.getById(versionId)
            ?: chapter.activeVersionId?.let { chapterVersionDao.getById(it) }
            ?: return@withContext ChapterContentResult.MissingContent(
                chapter = chapter,
                reason = "Không tìm thấy phiên bản nội dung của chương.",
            )

        when (val readResult = chapterVersionStore.loadVersionSnapshot(version.id)) {
            is StorageReadResult.Success -> ChapterContentResult.Ready(
                chapter = chapter,
                version = version,
                blocks = readResult.snapshot.blocks,
            )
            is StorageReadResult.MissingFile -> ChapterContentResult.MissingContent(
                chapter = chapter,
                reason = "Tệp nội dung chương bị thiếu (${readResult.relativePath}). Hãy nhập hoặc tải lại chương.",
            )
            is StorageReadResult.CorruptedFile -> ChapterContentResult.CorruptedContent(
                chapter = chapter,
                reason = "Tệp nội dung chương bị hỏng hoặc sai mã kiểm tra: ${readResult.reason}",
            )
        }
    }
}
