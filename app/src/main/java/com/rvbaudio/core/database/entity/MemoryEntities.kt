package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object ConfidenceStatus {
    const val CONFIRMED = "CONFIRMED"
    const val INFERRED = "INFERRED"
}

object EventStatus {
    const val OPEN = "OPEN"
    const val RESOLVED = "RESOLVED"
}

@Entity(
    tableName = "memory_characters",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["id"],
            childColumns = ["novelId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["novelId"]),
        Index(value = ["novelId", "firstSeenChapterOrder"]),
    ],
)
data class MemoryCharacterEntity(
    @PrimaryKey
    val id: String,
    val novelId: String,
    val canonicalName: String,
    val aliasesJson: String = "[]",
    val pronouns: String = "",
    val description: String = "",
    val voiceProfileId: String? = null,
    val sourceChapterId: String,
    val firstSeenChapterOrder: Int,
    val lastUpdatedChapterOrder: Int,
    val confidenceStatus: String = ConfidenceStatus.INFERRED,
    val evidenceSnippet: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "memory_relationships",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["id"],
            childColumns = ["novelId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["novelId"])],
)
data class MemoryRelationshipEntity(
    @PrimaryKey
    val id: String,
    val novelId: String,
    val fromCharacterId: String,
    val toCharacterId: String,
    val relationType: String,
    val addressingStyle: String = "",
    val description: String = "",
    val sourceChapterId: String,
    val firstSeenChapterOrder: Int,
    val lastUpdatedChapterOrder: Int,
    val confidenceStatus: String = ConfidenceStatus.INFERRED,
    val evidenceSnippet: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "memory_terms",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["id"],
            childColumns = ["novelId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["novelId"]),
        Index(value = ["novelId", "firstSeenChapterOrder"]),
    ],
)
data class MemoryTermEntity(
    @PrimaryKey
    val id: String,
    val novelId: String,
    val termOriginal: String,
    val termTranslated: String,
    val category: String = "OTHER",
    val notes: String = "",
    val sourceChapterId: String,
    val firstSeenChapterOrder: Int,
    val lastUpdatedChapterOrder: Int,
    val confidenceStatus: String = ConfidenceStatus.INFERRED,
    val evidenceSnippet: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "memory_events",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["id"],
            childColumns = ["novelId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["novelId"])],
)
data class MemoryEventEntity(
    @PrimaryKey
    val id: String,
    val novelId: String,
    val sourceChapterId: String,
    val firstSeenChapterOrder: Int,
    val lastUpdatedChapterOrder: Int,
    val title: String,
    val summary: String,
    val involvedCharacterIdsJson: String = "[]",
    val eventStatus: String = EventStatus.OPEN,
    val confidenceStatus: String = ConfidenceStatus.INFERRED,
    val evidenceSnippet: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "chapter_summaries",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["novelId", "chapterOrder"])],
)
data class ChapterSummaryEntity(
    @PrimaryKey
    val chapterId: String,
    val novelId: String,
    val chapterOrder: Int,
    val summaryText: String,
    val keyCharactersJson: String = "[]",
    val createdAt: Long,
    val updatedAt: Long,
)
