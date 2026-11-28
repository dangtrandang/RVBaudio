package com.rvbaudio.domain.model

import kotlinx.serialization.Serializable

object SiteProfileSourceType {
    const val BUILTIN = "BUILTIN"
    const val USER_CREATED = "USER_CREATED"
    const val LLM_VERIFIED = "LLM_VERIFIED"
}

object SiteHealthStatus {
    const val HEALTHY = "HEALTHY"
    const val NEEDS_REVIEW = "NEEDS_REVIEW"
    const val BROKEN = "BROKEN"
}

object FetchStrategy {
    const val HTTP_FIRST = "HTTP_FIRST"
    const val WEBVIEW_ONLY = "WEBVIEW_ONLY"
}

@Serializable
data class SiteProfileRules(
    val domain: String,
    val fetchStrategy: String = FetchStrategy.HTTP_FIRST,
    val needsWebViewFor: List<String> = emptyList(),
    val metadataRules: MetadataRules = MetadataRules(),
    val tocRules: TocRules = TocRules(),
    val chapterRules: ChapterRules = ChapterRules(),
)

@Serializable
data class MetadataRules(
    val titleSelector: String? = null,
    val authorSelector: String? = null,
    val descriptionSelector: String? = null,
    val coverSelector: String? = null,
)

@Serializable
data class TocRules(
    val chapterLinkSelector: String? = null,
    val chapterUrlRegex: String? = null,
    val nextPageSelector: String? = null,
)

@Serializable
data class ChapterRules(
    val titleSelector: String? = null,
    val contentSelector: String? = null,
    val removeSelectors: List<String> = listOf("script", "style", ".ads", ".advertisement", ".watermark"),
    val nextChapterSelector: String? = null,
)

data class ExtractedMetadata(
    val title: String,
    val author: String? = null,
    val description: String? = null,
    val coverUrl: String? = null,
)

data class ExtractedTocItem(
    val title: String,
    val url: String,
)

data class ExtractedToc(
    val items: List<ExtractedTocItem>,
    val nextPageUrl: String? = null,
)

data class ExtractedChapter(
    val title: String,
    val content: String,
    val nextChapterUrl: String? = null,
    val usedFallback: Boolean = false,
)
