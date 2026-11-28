package com.rvbaudio.domain.service

import com.rvbaudio.core.ai.AiGateway
import com.rvbaudio.core.ai.AiResult
import com.rvbaudio.core.network.DomSimplifier
import com.rvbaudio.domain.model.PageSnapshot
import com.rvbaudio.domain.model.SiteProfileRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed interface SiteAnalysisResult {
    data class Validated(
        val rules: SiteProfileRules,
        val previewTitle: String,
        val previewTocCount: Int,
        val previewChapterCharCount: Int,
    ) : SiteAnalysisResult

    data class Failure(val reason: String) : SiteAnalysisResult
}

/**
 * Analyzes simplified DOM with AI Gateway to propose a SiteProfile, then validates it
 * against the real PageSnapshot via ExtractionEngine before user confirmation.
 * Never auto-overwrites an existing working SiteProfile.
 */
class LlmSiteAnalyzer(
    private val aiGateway: AiGateway,
    private val domSimplifier: DomSimplifier,
    private val extractionEngine: ExtractionEngine,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun analyzeAndValidate(snapshot: PageSnapshot): SiteAnalysisResult = withContext(Dispatchers.IO) {
        val domain = extractionEngine.extractDomain(snapshot.finalUrl)
        if (domain.isBlank()) return@withContext SiteAnalysisResult.Failure("Domain không hợp lệ.")

        val simplifiedDom = domSimplifier.simplify(snapshot.rawHtml, snapshot.finalUrl).take(18_000)
        val systemPrompt = """
            Bạn là chuyên gia phân tích cấu trúc HTML trang đọc truyện.
            Hãy trả về duy nhất JSON hợp lệ đúng schema SiteProfileRules:
            {
              "domain": "$domain",
              "fetchStrategy": "HTTP_FIRST",
              "needsWebViewFor": [],
              "metadataRules": {"titleSelector": "...", "authorSelector": "...", "descriptionSelector": "...", "coverSelector": "..."},
              "tocRules": {"chapterLinkSelector": "...", "chapterUrlRegex": null, "nextPageSelector": null},
              "chapterRules": {"titleSelector": "...", "contentSelector": "...", "removeSelectors": [".ads", "script", "style"], "nextChapterSelector": null}
            }
            Chỉ trả về CSS selector thực sự tồn tại trong HTML được cung cấp.
        """.trimIndent()

        val userPrompt = "URL: ${snapshot.finalUrl}\n\nSimplified DOM:\n$simplifiedDom"

        when (val aiRes = aiGateway.complete(systemPrompt, userPrompt, expectJson = true)) {
            is AiResult.Error -> SiteAnalysisResult.Failure(aiRes.message)
            is AiResult.Success -> {
                val rules = runCatching {
                    json.decodeFromString<SiteProfileRules>(aiRes.data).copy(domain = domain)
                }.getOrNull() ?: return@withContext SiteAnalysisResult.Failure("AI trả về JSON SiteProfile không hợp lệ.")

                // Validate proposed rules against the real snapshot
                val meta = extractionEngine.extractMetadata(snapshot, rules)
                val toc = extractionEngine.extractToc(snapshot, rules)
                val chapter = extractionEngine.extractChapter(snapshot, rules)

                if (toc.items.isEmpty() && chapter.usedFallback) {
                    SiteAnalysisResult.Failure(
                        "Selector AI đề xuất không trích xuất được TOC hoặc nội dung chương trên trang thực tế.",
                    )
                } else {
                    SiteAnalysisResult.Validated(
                        rules = rules,
                        previewTitle = meta.title,
                        previewTocCount = toc.items.size,
                        previewChapterCharCount = chapter.content.length,
                    )
                }
            }
        }
    }
}
