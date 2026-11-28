package com.rvbaudio.domain.service

import com.rvbaudio.core.database.dao.MemoryDao
import com.rvbaudio.core.database.entity.ChapterSummaryEntity
import com.rvbaudio.core.database.entity.MemoryCharacterEntity
import com.rvbaudio.core.database.entity.MemoryEventEntity
import com.rvbaudio.core.database.entity.MemoryRelationshipEntity
import com.rvbaudio.core.database.entity.MemoryTermEntity
import kotlinx.serialization.json.Json

/**
 * Deterministic, anti-spoiler context builder for Novel Memory (no Vector DB in v1).
 * Filters strictly by firstSeenChapterOrder <= currentChapterOrder and selects only
 * entities relevant to the target chapter plus rolling summaries and open events.
 */
class MemoryContextBuilder(
    private val memoryDao: MemoryDao? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun buildContextForChapter(
        novelId: String,
        currentChapterOrder: Int,
        chapterRawText: String,
    ): String? {
        val dao = memoryDao ?: return null
        val characters = dao.getCharactersUpTo(novelId, currentChapterOrder)
        val terms = dao.getTermsUpTo(novelId, currentChapterOrder)
        val relationships = dao.getRelationshipsUpTo(novelId, currentChapterOrder)
        val openEvents = dao.getOpenEventsUpTo(novelId, currentChapterOrder, limit = 6)
        val summaries = dao.getRecentSummariesBefore(novelId, currentChapterOrder, limit = 4)

        return formatContext(
            currentChapterOrder = currentChapterOrder,
            chapterRawText = chapterRawText,
            characters = characters,
            relationships = relationships,
            terms = terms,
            openEvents = openEvents,
            recentSummaries = summaries,
        )
    }

    fun formatContext(
        currentChapterOrder: Int,
        chapterRawText: String,
        characters: List<MemoryCharacterEntity>,
        relationships: List<MemoryRelationshipEntity>,
        terms: List<MemoryTermEntity>,
        openEvents: List<MemoryEventEntity>,
        recentSummaries: List<ChapterSummaryEntity>,
    ): String? {
        // Strict anti-spoiler guard even on direct calls
        val allowedChars = characters.filter { it.firstSeenChapterOrder <= currentChapterOrder }
        val allowedTerms = terms.filter { it.firstSeenChapterOrder <= currentChapterOrder }
        val allowedRels = relationships.filter { it.firstSeenChapterOrder <= currentChapterOrder }
        val allowedEvents = openEvents.filter { it.firstSeenChapterOrder <= currentChapterOrder }
        val allowedSummaries = recentSummaries
            .filter { it.chapterOrder < currentChapterOrder }
            .sortedBy { it.chapterOrder }

        val matchedChars = allowedChars.filter { char ->
            val aliases = runCatching { json.decodeFromString<List<String>>(char.aliasesJson) }.getOrDefault(emptyList())
            val names = listOf(char.canonicalName) + aliases
            names.any { name -> name.length >= 2 && chapterRawText.contains(name, ignoreCase = true) }
        }
        val matchedCharIds = matchedChars.map { it.id }.toSet()

        val matchedTerms = allowedTerms.filter { term ->
            (term.termOriginal.length >= 2 && chapterRawText.contains(term.termOriginal, ignoreCase = true)) ||
                (term.termTranslated.length >= 2 && chapterRawText.contains(term.termTranslated, ignoreCase = true))
        }

        val relevantRels = allowedRels.filter {
            it.fromCharacterId in matchedCharIds || it.toCharacterId in matchedCharIds
        }

        val sb = StringBuilder()
        if (matchedChars.isNotEmpty()) {
            sb.append("Nhân vật xuất hiện:\n")
            matchedChars.forEach { c ->
                val aliases = runCatching { json.decodeFromString<List<String>>(c.aliasesJson) }.getOrDefault(emptyList())
                val aliasText = if (aliases.isNotEmpty()) " (bí danh: ${aliases.joinToString(", ")})" else ""
                val pronounText = if (c.pronouns.isNotBlank()) " [xưng hô: ${c.pronouns}]" else ""
                sb.append("- ${c.canonicalName}$aliasText$pronounText: ${c.description}\n")
            }
        }
        if (relevantRels.isNotEmpty()) {
            val nameMap = allowedChars.associate { it.id to it.canonicalName }
            sb.append("Quan hệ & xưng hô:\n")
            relevantRels.forEach { r ->
                val from = nameMap[r.fromCharacterId] ?: r.fromCharacterId
                val to = nameMap[r.toCharacterId] ?: r.toCharacterId
                sb.append("- $from -> $to (${r.relationType}): ${r.addressingStyle}\n")
            }
        }
        if (matchedTerms.isNotEmpty()) {
            sb.append("Thuật ngữ bắt buộc nhất quán:\n")
            matchedTerms.forEach { t ->
                sb.append("- ${t.termOriginal} => ${t.termTranslated} (${t.category})\n")
            }
        }
        if (allowedSummaries.isNotEmpty()) {
            sb.append("Tóm tắt các chương trước:\n")
            allowedSummaries.forEach { s ->
                sb.append("- Chương ${s.chapterOrder}: ${s.summaryText}\n")
            }
        }
        if (allowedEvents.isNotEmpty()) {
            sb.append("Sự kiện đang mở:\n")
            allowedEvents.forEach { e ->
                sb.append("- ${e.title}: ${e.summary}\n")
            }
        }

        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }
}
