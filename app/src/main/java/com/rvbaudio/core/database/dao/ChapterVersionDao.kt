package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.rvbaudio.core.database.entity.ChapterVersionEntity

@Dao
interface ChapterVersionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(version: ChapterVersionEntity)

    @Query("SELECT * FROM chapter_versions WHERE id = :versionId LIMIT 1")
    suspend fun getById(versionId: String): ChapterVersionEntity?

    @Query(
        "SELECT * FROM chapter_versions WHERE chapterId = :chapterId " +
            "ORDER BY versionType ASC, revision ASC",
    )
    suspend fun getByChapterId(chapterId: String): List<ChapterVersionEntity>

    @Query(
        "SELECT * FROM chapter_versions " +
            "WHERE chapterId = :chapterId AND versionType = :versionType AND isCurrent = 1 AND status = 'READY' " +
            "LIMIT 1",
    )
    suspend fun getCurrentReadyByType(chapterId: String, versionType: String): ChapterVersionEntity?

    @Query(
        "SELECT MAX(revision) FROM chapter_versions " +
            "WHERE chapterId = :chapterId AND versionType = :versionType",
    )
    suspend fun getMaxRevision(chapterId: String, versionType: String): Int?

    @Query(
        "UPDATE chapter_versions SET isCurrent = 0, updatedAt = :updatedAt " +
            "WHERE chapterId = :chapterId AND versionType = :versionType AND isCurrent = 1",
    )
    suspend fun clearCurrentForType(chapterId: String, versionType: String, updatedAt: Long)

    @Query(
        "UPDATE chapter_versions SET status = :status, isCurrent = :isCurrent, updatedAt = :updatedAt " +
            "WHERE id = :versionId",
    )
    suspend fun updateStatusAndCurrent(
        versionId: String,
        status: String,
        isCurrent: Boolean,
        updatedAt: Long,
    )
}
