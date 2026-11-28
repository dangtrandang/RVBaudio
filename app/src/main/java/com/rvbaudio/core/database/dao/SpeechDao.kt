package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rvbaudio.core.database.entity.SpeechScriptEntity
import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SpeechDao {

    @Upsert
    suspend fun upsertScript(script: SpeechScriptEntity)

    @Query("SELECT * FROM speech_scripts WHERE chapterId = :chapterId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestScriptForChapter(chapterId: String): SpeechScriptEntity?

    @Query("SELECT * FROM speech_scripts WHERE chapterId = :chapterId ORDER BY updatedAt DESC LIMIT 1")
    fun observeLatestScriptForChapter(chapterId: String): Flow<SpeechScriptEntity?>

    @Query("UPDATE speech_scripts SET status = :status, updatedAt = :updatedAt WHERE id = :scriptId")
    suspend fun updateScriptStatus(scriptId: String, status: String, updatedAt: Long)

    @Upsert
    suspend fun upsertSegments(segments: List<SpeechSegmentEntity>)

    @Upsert
    suspend fun upsertSegment(segment: SpeechSegmentEntity)

    @Query("SELECT * FROM speech_segments WHERE scriptId = :scriptId ORDER BY segmentOrder ASC")
    suspend fun getSegmentsByScript(scriptId: String): List<SpeechSegmentEntity>

    @Query("SELECT * FROM speech_segments WHERE scriptId = :scriptId ORDER BY segmentOrder ASC")
    fun observeSegmentsByScript(scriptId: String): Flow<List<SpeechSegmentEntity>>

    @Query("UPDATE speech_segments SET status = :status, updatedAt = :updatedAt WHERE id IN (:segmentIds)")
    suspend fun updateSegmentsStatus(segmentIds: List<String>, status: String, updatedAt: Long)
}
