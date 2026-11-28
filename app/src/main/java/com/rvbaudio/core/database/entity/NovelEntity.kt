package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rvbaudio.domain.model.ReadingStatus

@Entity(tableName = "novels")
data class NovelEntity(
    @PrimaryKey
    val id: String,
    val titleOriginal: String,
    val titleTranslated: String? = null,
    val author: String? = null,
    val descriptionOriginal: String? = null,
    val descriptionTranslated: String? = null,
    val coverPath: String? = null,
    val sourceUrl: String? = null,
    val siteProfileId: String? = null,
    val readingStatus: String = ReadingStatus.PLAN_TO_READ,
    val autoCheckUpdate: Boolean = false,
    val autoDownloadNew: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)
