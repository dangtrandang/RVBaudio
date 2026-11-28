package com.rvbaudio.domain.service

import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.VersionType
import java.util.UUID

/**
 * Pure block-editing transformations preserving blockId stability rules:
 * - Edit in place: keeps blockId, updates text & textHash.
 * - Split: first block keeps original blockId; second block gets new UUID with sourceBlockId = original blockId.
 * - Merge with next: keeps first block's blockId, drops second block's blockId.
 * - Delete: removes block and re-indexes ordinals 0..N-1.
 */
class VersionEditService(
    private val textBlockParser: TextBlockParser = TextBlockParser(),
    private val chapterVersionStore: ChapterVersionStore? = null,
) {
    /**
     * Optional hook wired in Stage 5 to mark affected SpeechSegments STALE after an edit.
     */
    var onVersionEdited: (suspend (chapterId: String, updatedBlocks: List<TextBlock>) -> Unit)? = null

    fun editBlock(blocks: List<TextBlock>, targetBlockId: String, newText: String): List<TextBlock> {
        val normalized = textBlockParser.normalizeText(newText)
        if (normalized.isEmpty()) return deleteBlock(blocks, targetBlockId)
        val newHash = textBlockParser.computeTextHash(normalized)
        return blocks.map { block ->
            if (block.blockId == targetBlockId) {
                block.copy(text = normalized, textHash = newHash)
            } else {
                block
            }
        }
    }

    fun splitBlock(
        blocks: List<TextBlock>,
        targetBlockId: String,
        firstPart: String,
        secondPart: String,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): List<TextBlock> {
        val normFirst = textBlockParser.normalizeText(firstPart)
        val normSecond = textBlockParser.normalizeText(secondPart)
        if (normFirst.isEmpty() || normSecond.isEmpty()) return blocks

        val result = mutableListOf<TextBlock>()
        for (block in blocks) {
            if (block.blockId == targetBlockId) {
                result.add(
                    block.copy(
                        text = normFirst,
                        textHash = textBlockParser.computeTextHash(normFirst),
                    ),
                )
                result.add(
                    TextBlock(
                        blockId = idGenerator(),
                        ordinal = 0,
                        text = normSecond,
                        textHash = textBlockParser.computeTextHash(normSecond),
                        sourceBlockId = targetBlockId,
                    ),
                )
            } else {
                result.add(block)
            }
        }
        return result.mapIndexed { idx, b -> b.copy(ordinal = idx) }
    }

    fun mergeWithNext(blocks: List<TextBlock>, targetBlockId: String): List<TextBlock> {
        val index = blocks.indexOfFirst { it.blockId == targetBlockId }
        if (index < 0 || index >= blocks.lastIndex) return blocks
        val first = blocks[index]
        val second = blocks[index + 1]
        val mergedText = textBlockParser.normalizeText("${first.text}\n${second.text}")
        val mergedBlock = first.copy(
            text = mergedText,
            textHash = textBlockParser.computeTextHash(mergedText),
        )
        val result = mutableListOf<TextBlock>()
        blocks.forEachIndexed { idx, b ->
            when (idx) {
                index -> result.add(mergedBlock)
                index + 1 -> Unit
                else -> result.add(b)
            }
        }
        return result.mapIndexed { idx, b -> b.copy(ordinal = idx) }
    }

    fun deleteBlock(blocks: List<TextBlock>, targetBlockId: String): List<TextBlock> {
        return blocks
            .filterNot { it.blockId == targetBlockId }
            .mapIndexed { idx, b -> b.copy(ordinal = idx) }
    }

    suspend fun saveEditedSnapshot(
        novelId: String,
        chapterId: String,
        fromVersionId: String,
        updatedBlocks: List<TextBlock>,
    ): SaveVersionResult {
        val store = chapterVersionStore
            ?: return SaveVersionResult.Rejected("ChapterVersionStore not configured")
        val res = store.saveNewVersion(
            novelId = novelId,
            chapterId = chapterId,
            versionType = VersionType.EDITED,
            blocks = updatedBlocks,
            createdFromVersionId = fromVersionId,
            setAsActive = true,
        )
        if (res is SaveVersionResult.Success) {
            onVersionEdited?.invoke(chapterId, updatedBlocks)
        }
        return res
    }
}
