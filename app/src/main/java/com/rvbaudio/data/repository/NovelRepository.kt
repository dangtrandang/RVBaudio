package com.rvbaudio.data.repository

import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.dao.ReadingProgressDao
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.storage.FileStorageManager
import com.rvbaudio.domain.model.ReadingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class NovelWithProgress(
    val novel: NovelEntity,
    val chapterCount: Int,
    val progress: ReadingProgressEntity?,
)

class NovelRepository(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val readingProgressDao: ReadingProgressDao,
    private val fileStorageManager: FileStorageManager,
) {
    fun observeNovelsWithProgress(): Flow<List<NovelWithProgress>> = combine(
        novelDao.observeActiveNovels(),
        chapterDao.observeChapterCounts(),
        readingProgressDao.observeAll(),
    ) { novels, counts, progresses ->
        val countMap = counts.associate { it.novelId to it.count }
        val progressMap = progresses.associateBy { it.novelId }
        novels.map { novel ->
            NovelWithProgress(
                novel = novel,
                chapterCount = countMap[novel.id] ?: 0,
                progress = progressMap[novel.id],
            )
        }
    }

    suspend fun getNovelById(novelId: String): NovelEntity? = withContext(Dispatchers.IO) {
        novelDao.getById(novelId)
    }

    fun resolveCoverFile(coverPath: String?): File? {
        if (coverPath.isNullOrBlank()) return null
        return runCatching {
            val file = fileStorageManager.resolveFile(coverPath)
            if (file.isFile) file else null
        }.getOrNull()
    }

    suspend fun createNovel(
        title: String,
        author: String? = null,
        description: String? = null,
        readingStatus: String = ReadingStatus.PLAN_TO_READ,
        coverBytes: ByteArray? = null,
        sourceUrl: String? = null,
        siteProfileId: String? = null,
    ): NovelEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val coverPath = coverBytes?.let { fileStorageManager.writeNovelCover(id, it) }
        val entity = NovelEntity(
            id = id,
            titleOriginal = title.trim(),
            author = author?.trim()?.takeIf { it.isNotEmpty() },
            descriptionOriginal = description?.trim()?.takeIf { it.isNotEmpty() },
            coverPath = coverPath,
            sourceUrl = sourceUrl?.trim()?.takeIf { it.isNotEmpty() },
            siteProfileId = siteProfileId,
            readingStatus = readingStatus,
            createdAt = now,
            updatedAt = now,
        )
        novelDao.upsert(entity)
        entity
    }

    suspend fun updateNovel(
        novelId: String,
        title: String,
        author: String?,
        description: String?,
        readingStatus: String,
        coverBytes: ByteArray? = null,
    ): NovelEntity? = withContext(Dispatchers.IO) {
        val existing = novelDao.getById(novelId) ?: return@withContext null
        val newCoverPath = if (coverBytes != null) {
            fileStorageManager.writeNovelCover(novelId, coverBytes) ?: existing.coverPath
        } else {
            existing.coverPath
        }
        val updated = existing.copy(
            titleOriginal = title.trim(),
            author = author?.trim()?.takeIf { it.isNotEmpty() },
            descriptionOriginal = description?.trim()?.takeIf { it.isNotEmpty() },
            readingStatus = readingStatus,
            coverPath = newCoverPath,
            updatedAt = System.currentTimeMillis(),
        )
        novelDao.upsert(updated)
        updated
    }

    suspend fun updateReadingStatus(novelId: String, status: String) = withContext(Dispatchers.IO) {
        val existing = novelDao.getById(novelId) ?: return@withContext
        novelDao.upsert(existing.copy(readingStatus = status, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteNovel(novelId: String) = withContext(Dispatchers.IO) {
        novelDao.softDelete(novelId, System.currentTimeMillis())
    }
}
