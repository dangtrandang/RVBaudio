package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object SpeechScriptStatus {
    const val GENERATING = "GENERATING"
    const val READY = "READY"
    const val PARTIAL_STALE = "PARTIAL_STALE"
    const val FAILED = "FAILED"
}

object SpeechSegmentType {
    const val NARRATION = "NARRATION"
    const val DIALOGUE = "DIALOGUE"
}

object SpeechSegmentStatus {
    const val ACTIVE = "ACTIVE"
    const val STALE = "STALE"
}

@Entity(
    tableName = "speech_scripts",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["chapterId"]),
        Index(value = ["sourceVersionId"]),
    ],
)
data class SpeechScriptEntity(
    @PrimaryKey
    val id: String,
    val chapterId: String,
    val sourceVersionId: String,
    val status: String = SpeechScriptStatus.READY,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "speech_segments",
    foreignKeys = [
        ForeignKey(
            entity = SpeechScriptEntity::class,
            parentColumns = ["id"],
            childColumns = ["scriptId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["scriptId"]),
        Index(value = ["chapterId"]),
        Index(value = ["sourceBlockId"]),
    ],
)
data class SpeechSegmentEntity(
    @PrimaryKey
    val id: String,
    val scriptId: String,
    val chapterId: String,
    val segmentOrder: Int,
    val sourceBlockId: String,
    val sourceBlockHash: String,
    val segmentType: String = SpeechSegmentType.NARRATION,
    val speakerCharacterId: String? = null,
    val emotion: String = "NEUTRAL",
    val speakingStyleJson: String = """{"rate":1.0,"pitch":1.0,"pauseAfterMs":350}""",
    val spokenText: String,
    val spokenTextHash: String,
    val status: String = SpeechSegmentStatus.ACTIVE,
    val updatedAt: Long,
)
