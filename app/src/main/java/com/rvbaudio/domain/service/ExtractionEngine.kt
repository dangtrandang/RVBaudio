package com.rvbaudio.domain.service

import com.rvbaudio.domain.model.ExtractedChapter
import com.rvbaudio.domain.model.ExtractedMetadata
import com.rvbaudio.domain.model.ExtractedToc
import com.rvbaudio.domain.model.ExtractedTocItem
import com.rvbaudio.domain.model.PageSnapshot
import com.rvbaudio.domain.model.SiteProfileRules
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI

class ExtractionEngine(
    private val readabilityFallback: ReadabilityFallback = ReadabilityFallback(),
) {

    fun extractDomain(url: String): String {
        return runCatching {
            val host = URI(url).host.orEmpty().lowercase()
            host.removePrefix("www.")
        }.getOrDefault("")
    }

    fun extractMetadata(snapshot: PageSnapshot, rules: SiteProfileRules?): ExtractedMetadata {
        val doc = Jsoup.parse(snapshot.rawHtml, snapshot.finalUrl)
        val meta = rules?.metadataRules

        val title = selectTextOrAttr(doc, meta?.titleSelector)
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: snapshot.pageTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.title().trim().ifEmpty { extractDomain(snapshot.finalUrl).ifEmpty { "Truyện mới" } }

        val author = selectTextOrAttr(doc, meta?.authorSelector)
            ?: doc.selectFirst("meta[name=author]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }

        val description = selectTextOrAttr(doc, meta?.descriptionSelector)
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }

        val coverUrl = selectUrl(doc, meta?.coverSelector)
            ?: doc.selectFirst("meta[property=og:image]")?.absUrl("content")?.takeIf { it.isNotBlank() }

        return ExtractedMetadata(
            title = title,
            author = author,
            description = description,
            coverUrl = coverUrl,
        )
    }

    fun extractToc(snapshot: PageSnapshot, rules: SiteProfileRules?): ExtractedToc {
        val doc = Jsoup.parse(snapshot.rawHtml, snapshot.finalUrl)
        val tocRules = rules?.tocRules
        val urlRegex = tocRules?.chapterUrlRegex?.takeIf { it.isNotBlank() }?.let { runCatching { Regex(it) }.getOrNull() }

        val linkElements = if (!tocRules?.chapterLinkSelector.isNullOrBlank()) {
            doc.select(tocRules!!.chapterLinkSelector!!)
        } else {
            // Heuristic fallback when no SiteProfile exists
            doc.select("a[href]").filter { el ->
                val href = el.absUrl("href")
                val text = el.text().trim()
                href.isNotBlank() && text.length in 2..120 &&
                    (HEURISTIC_CHAPTER_URL.containsMatchIn(href) || HEURISTIC_CHAPTER_TEXT.containsMatchIn(text))
            }
        }

        val seenUrls = LinkedHashSet<String>()
        val items = mutableListOf<ExtractedTocItem>()
        for (el in linkElements) {
            val absUrl = el.absUrl("href").trim()
            val title = el.text().trim()
            if (absUrl.isBlank() || title.isBlank()) continue
            if (urlRegex != null && !urlRegex.containsMatchIn(absUrl)) continue
            if (seenUrls.add(absUrl)) {
                items.add(ExtractedTocItem(title = title, url = absUrl))
            }
        }

        val nextPageUrl = selectUrl(doc, tocRules?.nextPageSelector)
        return ExtractedToc(items = items, nextPageUrl = nextPageUrl)
    }

    fun extractChapter(snapshot: PageSnapshot, rules: SiteProfileRules?): ExtractedChapter {
        val doc = Jsoup.parse(snapshot.rawHtml, snapshot.finalUrl)
        val chapterRules = rules?.chapterRules

        val title = selectTextOrAttr(doc, chapterRules?.titleSelector)
            ?: doc.selectFirst("h1, h2")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.title().trim().ifEmpty { "Chương" }

        val nextChapterUrl = selectUrl(doc, chapterRules?.nextChapterSelector)

        if (!chapterRules?.contentSelector.isNullOrBlank()) {
            val container = doc.selectFirst(chapterRules!!.contentSelector!!)
            if (container != null) {
                chapterRules.removeSelectors.forEach { sel ->
                    if (sel.isNotBlank()) container.select(sel).remove()
                }
                val content = ReadabilityFallback.elementToParagraphText(container)
                if (content.isNotBlank()) {
                    return ExtractedChapter(
                        title = title,
                        content = content,
                        nextChapterUrl = nextChapterUrl,
                        usedFallback = false,
                    )
                }
            }
        }

        val fallbackContent = readabilityFallback.extractMainText(snapshot.rawHtml, snapshot.finalUrl)
        return ExtractedChapter(
            title = title,
            content = fallbackContent,
            nextChapterUrl = nextChapterUrl,
            usedFallback = true,
        )
    }

    private fun selectTextOrAttr(doc: Document, rawSelector: String?): String? {
        if (rawSelector.isNullOrBlank()) return null
        val parts = rawSelector.split("@", limit = 2)
        val element = doc.selectFirst(parts[0].trim()) ?: return null
        val value = if (parts.size == 2) element.attr(parts[1].trim()) else element.text()
        return value.trim().takeIf { it.isNotEmpty() }
    }

    private fun selectUrl(doc: Document, rawSelector: String?): String? {
        if (rawSelector.isNullOrBlank()) return null
        val parts = rawSelector.split("@", limit = 2)
        val element = doc.selectFirst(parts[0].trim()) ?: return null
        val attrName = if (parts.size == 2) {
            parts[1].trim()
        } else if (element.tagName().equals("img", ignoreCase = true)) {
            "src"
        } else {
            "href"
        }
        return element.absUrl(attrName).trim().takeIf { it.isNotEmpty() }
    }

    private companion object {
        val HEURISTIC_CHAPTER_URL = Regex("(?:chuong|chapter|chap|ch|episode|ep)[-_/?=]?\\d+", RegexOption.IGNORE_CASE)
        val HEURISTIC_CHAPTER_TEXT = Regex("^(?:Chương|Hồi|Chapter|Ch\\.?|第[0-9零一二三四五六七八九十百千万两]+[章节回])", RegexOption.IGNORE_CASE)
    }
}
