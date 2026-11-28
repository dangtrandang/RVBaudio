package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rvbaudio.core.database.entity.ChapterEntity
import kotlinx.coroutines.flow.Flow

data class NovelChapterCount(
    val novelId: String,
    val count: Int,
)

@Dao
interface ChapterDao {

    @Upsert
    suspend fun upsert(chapter: ChapterEntity)

    @Upsert
    suspend fun upsertAll(chapters: List<ChapterEntity>)

    @Query("SELECT * FROM chapters WHERE id = :chapterId AND deletedAt IS NULL LIMIT 1")
    suspend fun getById(chapterId: String): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE novelId = :novelId AND deletedAt IS NULL ORDER BY chapterOrder ASC")
    suspend fun getByNovelId(novelId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE novelId = :novelId AND deletedAt IS NULL ORDER BY chapterOrder ASC")
    fun observeByNovelId(novelId: String): Flow<List<ChapterEntity>>

    @Query("SELECT MAX(chapterOrder) FROM chapters WHERE novelId = :novelId AND deletedAt IS NULL")
    suspend fun getMaxChapterOrder(novelId: String): Int?

    @Query("SELECT novelId, COUNT(*) AS count FROM chapters WHERE deletedAt IS NULL GROUP BY novelId")
    fun observeChapterCounts(): Flow<List<NovelChapterCount>>

    @Query("UPDATE chapters SET activeVersionId = :versionId, updatedAt = :updatedAt WHERE id = :chapterId")
    suspend fun updateActiveVersionId(chapterId: String, versionId: String?, updatedAt: Long)

    @Query("UPDATE chapters SET downloadStatus = :status, updatedAt = :updatedAt WHERE id = :chapterId")
    suspend fun updateDownloadStatus(chapterId: String, status: String, updatedAt: Long)

    @Query("UPDATE chapters SET translationStatus = :status, updatedAt = :updatedAt WHERE id = :chapterId")
    suspend fun updateTranslationStatus(chapterId: String, status: String, updatedAt: Long)

    @Query("UPDATE chapters SET titleTranslated = :titleTranslated, translationStatus = :status, updatedAt = :updatedAt WHERE id = :chapterId")
    suspend fun updateTranslationResult(chapterId: String, titleTranslated: String?, status: String, updatedAt: Long)

    @Query("UPDATE chapters SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :chapterId")
    suspend fun softDelete(chapterId: String, deletedAt: Long)
}
