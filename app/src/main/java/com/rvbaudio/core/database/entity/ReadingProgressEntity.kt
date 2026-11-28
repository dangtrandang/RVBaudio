package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "reading_progress",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["id"],
            childColumns = ["novelId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ReadingProgressEntity(
    @PrimaryKey
    val novelId: String,
    val lastChapterId: String? = null,
    val lastVersionId: String? = null,
    val lastBlockId: String? = null,
    val lastBlockOrdinal: Int = 0,
    val scrollOffsetPx: Int = 0,
    val audioChapterId: String? = null,
    val audioSegmentId: String? = null,
    val audioPositionMs: Long = 0L,
    val updatedAt: Long,
)
