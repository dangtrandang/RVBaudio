package com.rvbaudio.domain.service

import com.rvbaudio.core.ai.AiGateway
import com.rvbaudio.core.ai.AiResult
import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.database.entity.SpeechScriptEntity
import com.rvbaudio.core.database.entity.SpeechScriptStatus
import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import com.rvbaudio.core.database.entity.SpeechSegmentStatus
import com.rvbaudio.core.database.entity.SpeechSegmentType
import com.rvbaudio.data.repository.ChapterContentResult
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.domain.model.TextBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class SpeakingStyle(
    val rate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val pauseAfterMs: Int = 350,
)

@Serializable
private data class AiSpeechAnnotation(
    val ordinal: Int,
    val segmentType: String = SpeechSegmentType.NARRATION,
    val emotion: String = "NEUTRAL",
    val rate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val pauseAfterMs: Int = 350,
)

@Serializable
private data class AiSpeechScriptResponse(
    val segments: List<AiSpeechAnnotation> = emptyList(),
)

class SpeechScriptManager(
    private val chapterRepository: ChapterRepository,
    private val speechDao: SpeechDao,
    private val textBlockParser: TextBlockParser,
    private val aiGateway: AiGateway,
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /**
     * Generates or returns a ready SpeechScript for the chapter's current version.
     * Supports fast local heuristic segmentation (offline) or AI-enhanced emotion/dialogue analysis.
     */
    suspend fun generateScript(
        chapterId: String,
        useAiEnhancement: Boolean = false,
    ): SpeechScriptEntity? = withContext(Dispatchers.IO) {
        val loaded = chapterRepository.loadChapterContent(chapterId)
        if (loaded !is ChapterContentResult.Ready || loaded.blocks.isEmpty()) return@withContext null

        val now = System.currentTimeMillis()
        val scriptId = UUID.randomUUID().toString()
        val aiAnnotations: Map<Int, AiSpeechAnnotation> = if (useAiEnhancement) {
            requestAiAnnotations(loaded.blocks)
        } else {
            emptyMap()
        }

        val segments = loaded.blocks.mapIndexed { idx, block ->
            val annotation = aiAnnotations[block.ordinal]
            val segType = annotation?.segmentType ?: detectHeuristicType(block.text)
            val emotion = annotation?.emotion ?: "NEUTRAL"
            val style = SpeakingStyle(
                rate = (annotation?.rate ?: 1.0f).coerceIn(0.6f, 1.8f),
                pitch = (annotation?.pitch ?: 1.0f).coerceIn(0.7f, 1.5f),
                pauseAfterMs = (annotation?.pauseAfterMs ?: 350).coerceIn(100, 1500),
            )
            SpeechSegmentEntity(
                id = UUID.randomUUID().toString(),
                scriptId = scriptId,
                chapterId = chapterId,
                segmentOrder = idx,
                sourceBlockId = block.blockId,
                sourceBlockHash = block.textHash,
                segmentType = segType,
                speakerCharacterId = null,
                emotion = emotion,
                speakingStyleJson = json.encodeToString(style),
                spokenText = block.text,
                spokenTextHash = textBlockParser.computeTextHash(block.text),
                status = SpeechSegmentStatus.ACTIVE,
                updatedAt = now,
            )
        }

        val script = SpeechScriptEntity(
            id = scriptId,
            chapterId = chapterId,
            sourceVersionId = loaded.version.id,
            status = SpeechScriptStatus.READY,
            createdAt = now,
            updatedAt = now,
        )
        speechDao.upsertScript(script)
        speechDao.upsertSegments(segments)
        script
    }

    suspend fun ensureScriptReady(chapterId: String): SpeechScriptEntity? = withContext(Dispatchers.IO) {
        val existing = speechDao.getLatestScriptForChapter(chapterId)
        if (existing != null && existing.status == SpeechScriptStatus.READY) {
            val segments = speechDao.getSegmentsByScript(existing.id)
            if (segments.isNotEmpty()) return@withContext existing
        }
        generateScript(chapterId, useAiEnhancement = false)
    }

    suspend fun updateSegment(
        segment: SpeechSegmentEntity,
        newSpokenText: String,
        newType: String,
        newEmotion: String,
        newStyle: SpeakingStyle,
    ) = withContext(Dispatchers.IO) {
        val normalized = textBlockParser.normalizeText(newSpokenText)
        if (normalized.isEmpty()) return@withContext
        speechDao.upsertSegment(
            segment.copy(
                spokenText = normalized,
                spokenTextHash = textBlockParser.computeTextHash(normalized),
                segmentType = newType,
                emotion = newEmotion,
                speakingStyleJson = json.encodeToString(newStyle),
                status = SpeechSegmentStatus.ACTIVE,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun parseStyle(styleJson: String): SpeakingStyle = runCatching {
        json.decodeFromString<SpeakingStyle>(styleJson)
    }.getOrDefault(SpeakingStyle())

    private fun detectHeuristicType(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.startsWith("\"") || trimmed.startsWith("“") || trimmed.startsWith("「") || trimmed.startsWith("- ")) {
            SpeechSegmentType.DIALOGUE
        } else {
            SpeechSegmentType.NARRATION
        }
    }

    private suspend fun requestAiAnnotations(blocks: List<TextBlock>): Map<Int, AiSpeechAnnotation> {
        val prompt = buildString {
            append("Phân loại từng đoạn thành NARRATION hoặc DIALOGUE và cảm xúc (NEUTRAL, CALM, EXCITED, ANGRY, SAD, TENSE). ")
            append("Trả về JSON: {\"segments\": [{\"ordinal\": 0, \"segmentType\": \"NARRATION\", \"emotion\": \"NEUTRAL\", \"rate\": 1.0, \"pitch\": 1.0, \"pauseAfterMs\": 350}]}.\n\n")
            blocks.take(60).forEach { b ->
                append("[${b.ordinal}] ${b.text.take(240)}\n")
            }
        }
        val res = aiGateway.complete(
            systemPrompt = "Bạn là đạo diễn lồng tiếng audiobook. Trả về duy nhất JSON hợp lệ.",
            userPrompt = prompt,
            expectJson = true,
        )
        if (res !is AiResult.Success) return emptyMap()
        val parsed = runCatching { json.decodeFromString<AiSpeechScriptResponse>(res.data) }.getOrNull()
            ?: return emptyMap()
        return parsed.segments.associateBy { it.ordinal }
    }
}
