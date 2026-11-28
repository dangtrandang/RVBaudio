package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "background_tasks",
    indices = [
        Index(value = ["novelId"]),
        Index(value = ["status"]),
    ],
)
data class BackgroundTaskEntity(
    @PrimaryKey
    val id: String,
    val taskType: String,
    val novelId: String? = null,
    val payloadJson: String,
    val status: String,
    val autoResume: Boolean = true,
    val totalItems: Int = 0,
    val completedItems: Int = 0,
    val currentItemId: String? = null,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val errorMessage: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
