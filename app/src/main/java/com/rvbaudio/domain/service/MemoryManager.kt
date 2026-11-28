package com.rvbaudio.domain.service

import com.rvbaudio.core.ai.AiGateway
import com.rvbaudio.core.ai.AiResult
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.MemoryDao
import com.rvbaudio.core.database.entity.ChapterSummaryEntity
import com.rvbaudio.core.database.entity.ConfidenceStatus
import com.rvbaudio.core.database.entity.EventStatus
import com.rvbaudio.core.database.entity.MemoryCharacterEntity
import com.rvbaudio.core.database.entity.MemoryEventEntity
import com.rvbaudio.core.database.entity.MemoryTermEntity
import com.rvbaudio.data.repository.ChapterContentResult
import com.rvbaudio.data.repository.ChapterRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
private data class ExtractedMemoryJson(
    val summary: String? = null,
    val characters: List<ExtractedCharJson> = emptyList(),
    val terms: List<ExtractedTermJson> = emptyList(),
    val events: List<ExtractedEventJson> = emptyList(),
)

@Serializable
private data class ExtractedCharJson(
    val name: String,
    val aliases: List<String> = emptyList(),
    val pronouns: String = "",
    val description: String = "",
    val evidence: String? = null,
)

@Serializable
private data class ExtractedTermJson(
    val original: String,
    val translated: String,
    val category: String = "OTHER",
    val notes: String = "",
    val evidence: String? = null,
)

@Serializable
private data class ExtractedEventJson(
    val title: String,
    val summary: String,
    val status: String = EventStatus.OPEN,
    val evidence: String? = null,
)

class MemoryManager(
    private val aiGateway: AiGateway,
    private val chapterDao: ChapterDao,
    private val chapterRepository: ChapterRepository,
    private val memoryDao: MemoryDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun analyzeInitialChapters(novelId: String, maxChapters: Int = 10): AiResult<Int> =
        withContext(Dispatchers.IO) {
            val chapters = chapterDao.getByNovelId(novelId).take(maxChapters)
            if (chapters.isEmpty()) return@withContext AiResult.Error("Truyện chưa có chương để phân tích.")

            var analyzed = 0
            var lastModel = ""
            for (chapter in chapters) {
                when (val res = analyzeChapter(novelId, chapter.id)) {
                    is AiResult.Success -> {
                        analyzed++
                        lastModel = res.modelUsed
                    }
                    is AiResult.Error -> {
                        if (analyzed == 0) return@withContext res
                    }
                }
            }
            AiResult.Success(analyzed, lastModel)
        }

    suspend fun analyzeChapter(novelId: String, chapterId: String): AiResult<Unit> =
        withContext(Dispatchers.IO) {
            val loaded = chapterRepository.loadChapterContent(chapterId)
            if (loaded !is ChapterContentResult.Ready) {
                return@withContext AiResult.Error("Chương chưa có nội dung để phân tích Memory.")
            }

            val chapterText = loaded.blocks.joinToString("\n\n") { it.text }.take(16_000)
            val systemPrompt = """
                Phân tích chương truyện và trích xuất dữ liệu Novel Memory dạng JSON hợp lệ:
                {
                  "summary": "Tóm tắt ngắn gọn 2-3 câu",
                  "characters": [{"name": "...", "aliases": ["..."], "pronouns": "...", "description": "...", "evidence": "..."}],
                  "terms": [{"original": "...", "translated": "...", "category": "ITEM|SKILL|REALM|LOCATION|FACTION|OTHER", "notes": "...", "evidence": "..."}],
                  "events": [{"title": "...", "summary": "...", "status": "OPEN|RESOLVED", "evidence": "..."}]
                }
                Chỉ trích xuất thông tin thực sự có trong chương, không suy đoán tương lai.
            """.trimIndent()

            val userPrompt = "Chương ${loaded.chapter.chapterOrder}: ${loaded.chapter.titleOriginal}\n\n$chapterText"
            when (val aiRes = aiGateway.complete(systemPrompt, userPrompt, expectJson = true)) {
                is AiResult.Error -> aiRes
                is AiResult.Success -> {
                    val extracted = runCatching {
                        json.decodeFromString<ExtractedMemoryJson>(aiRes.data)
                    }.getOrNull() ?: return@withContext AiResult.Error("AI trả về JSON Memory không hợp lệ.")

                    mergeExtracted(
                        novelId = novelId,
                        chapterId = loaded.chapter.id,
                        chapterOrder = loaded.chapter.chapterOrder,
                        extracted = extracted,
                    )
                    AiResult.Success(Unit, aiRes.modelUsed)
                }
            }
        }

    private suspend fun mergeExtracted(
        novelId: String,
        chapterId: String,
        chapterOrder: Int,
        extracted: ExtractedMemoryJson,
    ) {
        val now = System.currentTimeMillis()
        extracted.summary?.trim()?.takeIf { it.isNotEmpty() }?.let { summaryText ->
            memoryDao.upsertSummary(
                ChapterSummaryEntity(
                    chapterId = chapterId,
                    novelId = novelId,
                    chapterOrder = chapterOrder,
                    summaryText = summaryText,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }

        val existingChars = memoryDao.getCharactersUpTo(novelId, Int.MAX_VALUE)
        for (c in extracted.characters) {
            val name = c.name.trim()
            if (name.isEmpty()) continue
            val match = existingChars.firstOrNull { it.canonicalName.equals(name, ignoreCase = true) }
            if (match != null) {
                // Never overwrite user-CONFIRMED data
                if (match.confidenceStatus == ConfidenceStatus.CONFIRMED) continue
                memoryDao.upsertCharacter(
                    match.copy(
                        description = c.description.ifBlank { match.description },
                        pronouns = c.pronouns.ifBlank { match.pronouns },
                        lastUpdatedChapterOrder = maxOf(match.lastUpdatedChapterOrder, chapterOrder),
                        updatedAt = now,
                    ),
                )
            } else {
                memoryDao.upsertCharacter(
                    MemoryCharacterEntity(
                        id = UUID.randomUUID().toString(),
                        novelId = novelId,
                        canonicalName = name,
                        aliasesJson = json.encodeToString(c.aliases.filter { it.isNotBlank() }),
                        pronouns = c.pronouns.trim(),
                        description = c.description.trim(),
                        sourceChapterId = chapterId,
                        firstSeenChapterOrder = chapterOrder,
                        lastUpdatedChapterOrder = chapterOrder,
                        confidenceStatus = ConfidenceStatus.INFERRED,
                        evidenceSnippet = c.evidence?.trim()?.take(200),
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }

        val existingTerms = memoryDao.getTermsUpTo(novelId, Int.MAX_VALUE)
        for (t in extracted.terms) {
            val orig = t.original.trim()
            val trans = t.translated.trim()
            if (orig.isEmpty() || trans.isEmpty()) continue
            val match = existingTerms.firstOrNull { it.termOriginal.equals(orig, ignoreCase = true) }
            if (match != null) {
                if (match.confidenceStatus == ConfidenceStatus.CONFIRMED) continue
                memoryDao.upsertTerm(
                    match.copy(
                        termTranslated = trans,
                        lastUpdatedChapterOrder = maxOf(match.lastUpdatedChapterOrder, chapterOrder),
                        updatedAt = now,
                    ),
                )
            } else {
                memoryDao.upsertTerm(
                    MemoryTermEntity(
                        id = UUID.randomUUID().toString(),
                        novelId = novelId,
                        termOriginal = orig,
                        termTranslated = trans,
                        category = t.category.ifBlank { "OTHER" },
                        notes = t.notes.trim(),
                        sourceChapterId = chapterId,
                        firstSeenChapterOrder = chapterOrder,
                        lastUpdatedChapterOrder = chapterOrder,
                        confidenceStatus = ConfidenceStatus.INFERRED,
                        evidenceSnippet = t.evidence?.trim()?.take(200),
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }

        for (e in extracted.events) {
            if (e.title.isBlank() || e.summary.isBlank()) continue
            memoryDao.upsertEvent(
                MemoryEventEntity(
                    id = UUID.randomUUID().toString(),
                    novelId = novelId,
                    sourceChapterId = chapterId,
                    firstSeenChapterOrder = chapterOrder,
                    lastUpdatedChapterOrder = chapterOrder,
                    title = e.title.trim(),
                    summary = e.summary.trim(),
                    eventStatus = if (e.status == EventStatus.RESOLVED) EventStatus.RESOLVED else EventStatus.OPEN,
                    confidenceStatus = ConfidenceStatus.INFERRED,
                    evidenceSnippet = e.evidence?.trim()?.take(200),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }
}
