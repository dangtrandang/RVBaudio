package com.rvbaudio.domain.service

import com.rvbaudio.domain.model.TextBlock
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingPositionResolverTest {

    private val resolver = ReadingPositionResolver()

    private val sampleBlocks = listOf(
        TextBlock("b0", 0, "Zero", "h0"),
        TextBlock("b1", 1, "One", "h1"),
        TextBlock("b2", 2, "Two", "h2", sourceBlockId = "orig-2"),
    )

    @Test
    fun resolve_exactVersionAndBlockPreservesOffset() {
        val pos = resolver.resolve(
            savedChapterId = "c1",
            savedVersionId = "v1",
            savedBlockId = "b1",
            savedBlockOrdinal = 1,
            savedScrollOffsetPx = 120,
            targetChapterId = "c1",
            targetVersionId = "v1",
            targetBlocks = sampleBlocks,
        )
        assertEquals(ResolvedReadingPosition(blockIndex = 1, scrollOffsetPx = 120), pos)
    }

    @Test
    fun resolve_crossVersionMatchesBySourceBlockId() {
        val pos = resolver.resolve(
            savedChapterId = "c1",
            savedVersionId = "v-orig",
            savedBlockId = "orig-2",
            savedBlockOrdinal = 0,
            savedScrollOffsetPx = 80,
            targetChapterId = "c1",
            targetVersionId = "v-trans",
            targetBlocks = sampleBlocks,
        )
        assertEquals(ResolvedReadingPosition(blockIndex = 2, scrollOffsetPx = 0), pos)
    }

    @Test
    fun resolve_missingBlockFallsBackToClampedOrdinal() {
        val pos = resolver.resolve(
            savedChapterId = "c1",
            savedVersionId = "v1",
            savedBlockId = "deleted-block",
            savedBlockOrdinal = 99,
            savedScrollOffsetPx = 50,
            targetChapterId = "c1",
            targetVersionId = "v2",
            targetBlocks = sampleBlocks,
        )
        assertEquals(ResolvedReadingPosition(blockIndex = 2, scrollOffsetPx = 0), pos)
    }

    @Test
    fun resolve_emptyChapterOrDifferentChapterReturnsStartSafely() {
        val emptyPos = resolver.resolve(
            savedChapterId = "c1",
            savedVersionId = "v1",
            savedBlockId = "b1",
            savedBlockOrdinal = 1,
            savedScrollOffsetPx = 40,
            targetChapterId = "c1",
            targetVersionId = "v1",
            targetBlocks = emptyList(),
        )
        assertEquals(ResolvedReadingPosition(0, 0), emptyPos)

        val otherChapterPos = resolver.resolve(
            savedChapterId = "c1",
            savedVersionId = "v1",
            savedBlockId = "b1",
            savedBlockOrdinal = 1,
            savedScrollOffsetPx = 40,
            targetChapterId = "c2",
            targetVersionId = "v1",
            targetBlocks = sampleBlocks,
        )
        assertEquals(ResolvedReadingPosition(0, 0), otherChapterPos)
    }
}
