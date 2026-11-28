package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rvbaudio.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NovelDao {

    @Upsert
    suspend fun upsert(novel: NovelEntity)

    @Query("SELECT * FROM novels WHERE id = :novelId AND deletedAt IS NULL LIMIT 1")
    suspend fun getById(novelId: String): NovelEntity?

    @Query("SELECT * FROM novels WHERE sourceUrl = :sourceUrl AND deletedAt IS NULL LIMIT 1")
    suspend fun getBySourceUrl(sourceUrl: String): NovelEntity?

    @Query("SELECT * FROM novels WHERE autoCheckUpdate = 1 AND sourceUrl IS NOT NULL AND deletedAt IS NULL")
    suspend fun getAutoUpdateNovels(): List<NovelEntity>

    @Query("SELECT * FROM novels WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    suspend fun getActiveNovels(): List<NovelEntity>

    @Query("SELECT * FROM novels WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeActiveNovels(): Flow<List<NovelEntity>>

    @Query("UPDATE novels SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :novelId")
    suspend fun softDelete(novelId: String, deletedAt: Long)

    @Query("DELETE FROM novels WHERE id = :novelId")
    suspend fun hardDelete(novelId: String)
}
