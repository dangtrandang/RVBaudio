package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object TtsEngineType {
    const val LOCAL_ANDROID = "LOCAL_ANDROID"
    const val API = "API"
}

object AudioSegmentStatus {
    const val PENDING = "PENDING"
    const val SYNTHESIZING = "SYNTHESIZING"
    const val READY = "READY"
    const val FAILED = "FAILED"
}

@Entity(
    tableName = "audio_segments",
    foreignKeys = [
        ForeignKey(
            entity = SpeechSegmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["speechSegmentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["speechSegmentId"]),
        Index(value = ["speechSegmentId", "renderConfigHash"], unique = true),
    ],
)
data class AudioSegmentEntity(
    @PrimaryKey
    val id: String,
    val speechSegmentId: String,
    val renderConfigHash: String,
    val ttsEngineType: String,
    val voiceId: String,
    val filePath: String? = null,
    val audioFormat: String = "WAV",
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val isPinned: Boolean = false,
    val status: String = AudioSegmentStatus.PENDING,
    val lastAccessedAt: Long,
    val createdAt: Long,
)
