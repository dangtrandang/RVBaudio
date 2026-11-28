package com.rvbaudio.domain.service

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Heuristic Readability-style main content extractor used when no SiteProfile exists
 * or when saved selectors fail.
 */
class ReadabilityFallback {

    fun extractMainText(rawHtml: String, baseUri: String = ""): String {
        if (rawHtml.isBlank()) return ""
        val doc: Document = Jsoup.parse(rawHtml, baseUri)
        doc.select(BOILERPLATE_SELECTORS).remove()

        val candidates = doc.select("article, main, section, div")
        var bestElement: Element? = null
        var bestScore = 0.0

        for (element in candidates) {
            val paragraphs = element.select("> p")
            val ownTextLen = element.ownText().length
            val pTextLen = paragraphs.sumOf { it.text().trim().length }
            val totalLen = pTextLen + ownTextLen
            if (totalLen < 120) continue

            val linkTextLen = element.select("a").sumOf { it.text().length }
            val linkDensity = linkTextLen.toDouble() / totalLen.coerceAtLeast(1)
            if (linkDensity > 0.35) continue

            val score = (pTextLen * 1.2) + (ownTextLen * 0.8) + (paragraphs.size * 25.0)
            if (score > bestScore) {
                bestScore = score
                bestElement = element
            }
        }

        val target = bestElement ?: doc.body() ?: return ""
        return elementToParagraphText(target)
    }

    companion object {
        private const val BOILERPLATE_SELECTORS =
            "script, style, nav, header, footer, aside, form, iframe, noscript, svg, .ads, .advertisement, .comments, #comments"

        fun elementToParagraphText(container: Element): String {
            val clone = container.clone()
            clone.select("br").after("\n\n")
            clone.select("p, div").forEach { el ->
                if (el.select("p").isEmpty()) {
                    el.prepend("\n\n")
                    el.append("\n\n")
                }
            }
            val lines = clone.wholeText()
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .split(Regex("\\n(?:[ \\t]*\\n)+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return lines.joinToString("\n\n")
        }
    }
}
