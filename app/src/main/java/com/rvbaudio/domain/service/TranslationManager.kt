package com.rvbaudio.domain.service

import com.rvbaudio.core.ai.AiGateway
import com.rvbaudio.core.ai.AiResult
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.core.storage.StorageReadResult
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.TranslationStatus
import com.rvbaudio.domain.model.VersionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

sealed interface TranslateChapterResult {
    data class Success(val versionId: String, val revision: Int) : TranslateChapterResult
    data class Failure(val reason: String) : TranslateChapterResult
}

@Serializable
private data class TranslatedChapterJson(
    val title: String? = null,
    val paragraphs: List<String> = emptyList(),
)

@Serializable
private data class TranslatedMetadataJson(
    val title: String? = null,
    val description: String? = null,
)

class TranslationManager(
    private val aiGateway: AiGateway,
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val chapterVersionDao: ChapterVersionDao,
    private val chapterVersionStore: ChapterVersionStore,
    private val textBlockParser: TextBlockParser,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Optional hook populated in Stage 4 (Novel Memory) to inject chapter-scoped context.
     */
    var memoryContextProvider: (suspend (novelId: String, chapterOrder: Int, rawText: String) -> String?)? = null

    suspend fun translateChapter(
        novelId: String,
        chapterId: String,
    ): TranslateChapterResult = withContext(Dispatchers.IO) {
        val chapter = chapterDao.getById(chapterId)
            ?: return@withContext TranslateChapterResult.Failure("Không tìm thấy chương.")
        val originalVersion = chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.ORIGINAL)
            ?: return@withContext TranslateChapterResult.Failure("Chương chưa có bản gốc để dịch.")

        val readRes = chapterVersionStore.loadVersionSnapshot(originalVersion.id)
        if (readRes !is StorageReadResult.Success) {
            return@withContext TranslateChapterResult.Failure("Không đọc được bản gốc của chương.")
        }
        val originalBlocks = readRes.snapshot.blocks
        if (originalBlocks.isEmpty()) {
            return@withContext TranslateChapterResult.Failure("Bản gốc của chương đang rỗng.")
        }

        val nowStart = System.currentTimeMillis()
        chapterDao.updateTranslationStatus(chapterId, TranslationStatus.TRANSLATING, nowStart)

        val rawJoined = originalBlocks.joinToString("\n\n") { it.text }
        val memoryContext = runCatching {
            memoryContextProvider?.invoke(novelId, chapter.chapterOrder, rawJoined)
        }.getOrNull()

        val systemPrompt = buildString {
            append("Bạn là biên dịch viên tiểu thuyết văn học chuyên nghiệp sang tiếng Việt tự nhiên, giữ nguyên sắc thái, xưng hô và cấu trúc đoạn văn. ")
            append("Trả về duy nhất JSON hợp lệ theo định dạng: {\"title\": \"...\", \"paragraphs\": [\"đoạn 1\", \"đoạn 2\", ...]}. ")
            append("Mảng paragraphs phải có ĐÚNG ${originalBlocks.size} phần tử tương ứng từng đoạn đầu vào.")
        }

        val userPrompt = buildString {
            if (!memoryContext.isNullOrBlank()) {
                append("=== NGỮ CẢNH TRUYỆN (NOVEL MEMORY) ===\n")
                append(memoryContext)
                append("\n\n")
            }
            append("Tiêu đề gốc: ${chapter.titleOriginal}\n\n")
            append("Các đoạn gốc (tổng ${originalBlocks.size} đoạn):\n")
            originalBlocks.forEachIndexed { idx, block ->
                append("[$idx] ${block.text}\n\n")
            }
        }

        when (val aiRes = aiGateway.complete(systemPrompt, userPrompt, expectJson = true)) {
            is AiResult.Error -> {
                chapterDao.updateTranslationStatus(chapterId, TranslationStatus.FAILED, System.currentTimeMillis())
                TranslateChapterResult.Failure(aiRes.message)
            }
            is AiResult.Success -> {
                val parsedJson = runCatching {
                    json.decodeFromString<TranslatedChapterJson>(aiRes.data)
                }.getOrNull()

                val translatedBlocks: List<TextBlock> = if (parsedJson != null && parsedJson.paragraphs.isNotEmpty()) {
                    parsedJson.paragraphs.mapIndexedNotNull { idx, rawPara ->
                        val normalized = textBlockParser.normalizeText(rawPara)
                        if (normalized.isEmpty()) return@mapIndexedNotNull null
                        TextBlock(
                            blockId = UUID.randomUUID().toString(),
                            ordinal = idx,
                            text = normalized,
                            textHash = textBlockParser.computeTextHash(normalized),
                            sourceBlockId = originalBlocks.getOrNull(idx)?.blockId,
                        )
                    }.mapIndexed { newIdx, block -> block.copy(ordinal = newIdx) }
                } else {
                    textBlockParser.parseToBlocks(aiRes.data).mapIndexed { idx, block ->
                        block.copy(sourceBlockId = originalBlocks.getOrNull(idx)?.blockId)
                    }
                }

                if (translatedBlocks.isEmpty()) {
                    chapterDao.updateTranslationStatus(chapterId, TranslationStatus.FAILED, System.currentTimeMillis())
                    return@withContext TranslateChapterResult.Failure("AI trả về bản dịch rỗng.")
                }

                val saveRes = chapterVersionStore.saveNewVersion(
                    novelId = novelId,
                    chapterId = chapterId,
                    versionType = VersionType.TRANSLATION,
                    blocks = translatedBlocks,
                    createdFromVersionId = originalVersion.id,
                    setAsActive = true,
                    modelUsed = aiRes.modelUsed,
                )

                when (saveRes) {
                    is SaveVersionResult.Success -> {
                        chapterDao.updateTranslationResult(
                            chapterId = chapterId,
                            titleTranslated = parsedJson?.title?.trim()?.takeIf { it.isNotEmpty() },
                            status = TranslationStatus.TRANSLATED,
                            updatedAt = System.currentTimeMillis(),
                        )
                        TranslateChapterResult.Success(saveRes.version.id, saveRes.version.revision)
                    }
                    is SaveVersionResult.Rejected -> {
                        chapterDao.updateTranslationStatus(chapterId, TranslationStatus.FAILED, System.currentTimeMillis())
                        TranslateChapterResult.Failure(saveRes.reason)
                    }
                    is SaveVersionResult.StorageError -> {
                        chapterDao.updateTranslationStatus(chapterId, TranslationStatus.FAILED, System.currentTimeMillis())
                        TranslateChapterResult.Failure(saveRes.reason)
                    }
                }
            }
        }
    }

    suspend fun translateNovelMetadata(novelId: String): AiResult<Unit> = withContext(Dispatchers.IO) {
        val novel = novelDao.getById(novelId)
            ?: return@withContext AiResult.Error("Không tìm thấy truyện.")

        val systemPrompt = "Dịch tên truyện và mô tả sang tiếng Việt tự nhiên. Trả về duy nhất JSON: {\"title\": \"...\", \"description\": \"...\"}."
        val userPrompt = "Tên gốc: ${novel.titleOriginal}\nMô tả gốc: ${novel.descriptionOriginal.orEmpty()}"

        when (val res = aiGateway.complete(systemPrompt, userPrompt, expectJson = true)) {
            is AiResult.Error -> res
            is AiResult.Success -> {
                val parsed = runCatching {
                    json.decodeFromString<TranslatedMetadataJson>(res.data)
                }.getOrNull()
                if (parsed == null) {
                    AiResult.Error("Không đọc được JSON bản dịch metadata.")
                } else {
                    novelDao.upsert(
                        novel.copy(
                            titleTranslated = parsed.title?.trim()?.takeIf { it.isNotEmpty() } ?: novel.titleTranslated,
                            descriptionTranslated = parsed.description?.trim()?.takeIf { it.isNotEmpty() } ?: novel.descriptionTranslated,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    AiResult.Success(Unit, res.modelUsed)
                }
            }
        }
    }
}
