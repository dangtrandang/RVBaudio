package com.rvbaudio.core.task

import kotlinx.serialization.Serializable

@Serializable
data class DownloadChaptersPayload(
    val novelId: String,
    val chapterIds: List<String>,
)

@Serializable
data class TranslateChaptersPayload(
    val novelId: String,
    val chapterIds: List<String>,
)
