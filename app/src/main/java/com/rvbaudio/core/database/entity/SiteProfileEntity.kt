package com.rvbaudio.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "site_profiles",
    indices = [
        Index(value = ["domain"], unique = true),
    ],
)
data class SiteProfileEntity(
    @PrimaryKey
    val id: String,
    val domain: String,
    val displayName: String,
    val rulesJson: String,
    val sourceType: String,
    val healthStatus: String,
    val consecutiveFailures: Int = 0,
    val version: Int = 1,
    val createdAt: Long,
    val updatedAt: Long,
)
