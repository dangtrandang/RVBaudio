package com.rvbaudio.domain.service

import com.rvbaudio.domain.model.TextBlock

data class ResolvedReadingPosition(
    val blockIndex: Int,
    val scrollOffsetPx: Int,
)

class ReadingPositionResolver {

    /**
     * Resolves a safe scroll target inside [targetBlocks] without crashing or jumping to the start
     * of the novel when switching versions or when blocks were edited/split/merged/deleted.
     */
    fun resolve(
        savedChapterId: String?,
        savedVersionId: String?,
        savedBlockId: String?,
        savedBlockOrdinal: Int,
        savedScrollOffsetPx: Int,
        targetChapterId: String,
        targetVersionId: String,
        targetBlocks: List<TextBlock>,
    ): ResolvedReadingPosition {
        if (targetBlocks.isEmpty() || savedChapterId != targetChapterId) {
            return ResolvedReadingPosition(blockIndex = 0, scrollOffsetPx = 0)
        }

        // Step 1: Exact match (same version + same blockId) -> preserve pixel offset
        if (savedVersionId == targetVersionId && !savedBlockId.isNullOrBlank()) {
            val exactIndex = targetBlocks.indexOfFirst { it.blockId == savedBlockId }
            if (exactIndex >= 0) {
                return ResolvedReadingPosition(
                    blockIndex = exactIndex,
                    scrollOffsetPx = savedScrollOffsetPx.coerceAtLeast(0),
                )
            }
        }

        // Step 2: Cross-version match by blockId or sourceBlockId -> jump to start of matched block
        if (!savedBlockId.isNullOrBlank()) {
            val matchedIndex = targetBlocks.indexOfFirst {
                it.blockId == savedBlockId || it.sourceBlockId == savedBlockId
            }
            if (matchedIndex >= 0) {
                return ResolvedReadingPosition(blockIndex = matchedIndex, scrollOffsetPx = 0)
            }
        }

        // Step 3: Fallback to clamped ordinal when old block was deleted/merged
        val clampedIndex = savedBlockOrdinal.coerceIn(0, targetBlocks.lastIndex)
        return ResolvedReadingPosition(blockIndex = clampedIndex, scrollOffsetPx = 0)
    }
}
