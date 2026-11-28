package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chapter_versions",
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
        Index(value = ["chapterId", "versionType", "revision"], unique = true),
    ],
)
data class ChapterVersionEntity(
    @PrimaryKey
    val id: String,
    val chapterId: String,
    val versionType: String,
    val revision: Int,
    val createdFromVersionId: String? = null,
    val status: String,
    val isCurrent: Boolean,
    val filePath: String,
    val contentHash: String,
    val blockCount: Int,
    val wordCount: Int,
    val modelUsed: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
