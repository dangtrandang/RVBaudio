package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.model.TranslationStatus

@Entity(
    tableName = "chapters",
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
        Index(value = ["novelId", "chapterOrder"]),
    ],
)
data class ChapterEntity(
    @PrimaryKey
    val id: String,
    val novelId: String,
    val chapterOrder: Int,
    val titleOriginal: String,
    val titleTranslated: String? = null,
    val sourceUrl: String? = null,
    val downloadStatus: String = DownloadStatus.NOT_DOWNLOADED,
    val translationStatus: String = TranslationStatus.NONE,
    val activeVersionId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)
