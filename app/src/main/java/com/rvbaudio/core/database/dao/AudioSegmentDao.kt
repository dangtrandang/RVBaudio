package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rvbaudio.core.database.entity.AudioSegmentEntity

@Dao
interface AudioSegmentDao {

    @Upsert
    suspend fun upsert(segment: AudioSegmentEntity)

    @Query("SELECT * FROM audio_segments WHERE speechSegmentId = :speechSegmentId AND renderConfigHash = :renderConfigHash LIMIT 1")
    suspend fun findByRenderConfig(speechSegmentId: String, renderConfigHash: String): AudioSegmentEntity?

    @Query("SELECT * FROM audio_segments WHERE isPinned = 0 ORDER BY lastAccessedAt ASC")
    suspend fun getUnpinnedOldestFirst(): List<AudioSegmentEntity>

    @Query("SELECT * FROM audio_segments WHERE speechSegmentId IN (SELECT id FROM speech_segments WHERE status = 'STALE')")
    suspend fun getStaleAudioSegments(): List<AudioSegmentEntity>

    @Query("UPDATE audio_segments SET lastAccessedAt = :timestamp WHERE id = :id")
    suspend fun touch(id: String, timestamp: Long)

    @Query("UPDATE audio_segments SET isPinned = :pinned, filePath = :filePath WHERE id = :id")
    suspend fun updatePinnedPath(id: String, pinned: Boolean, filePath: String)

    @Query("DELETE FROM audio_segments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM audio_segments WHERE isPinned = 0")
    suspend fun getTotalCacheBytes(): Long
}
