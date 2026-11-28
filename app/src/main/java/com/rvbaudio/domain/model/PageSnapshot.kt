package com.rvbaudio.domain.model

enum class FetchSource {
    HTTP,
    WEBVIEW,
}

data class PageSnapshot(
    val finalUrl: String,
    val rawHtml: String,
    val capturedAt: Long = System.currentTimeMillis(),
    val fetchSource: FetchSource,
    val httpStatusCode: Int? = null,
    val pageTitle: String? = null,
)
