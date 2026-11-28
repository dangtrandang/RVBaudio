package com.rvbaudio.domain.service

import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import com.rvbaudio.domain.model.TextBlock
import org.junit.Assert.assertEquals
import org.junit.Test

class StaleSegmentDetectorTest {

    private val detector = StaleSegmentDetector()

    @Test
    fun findStaleSegmentIds_marksOnlyEditedOrDeletedBlocksStale() {
        val segments = (0 until 5).map { idx ->
            SpeechSegmentEntity(
                id = "seg-$idx",
                scriptId = "script-1",
                chapterId = "ch-1",
                segmentOrder = idx,
                sourceBlockId = "b-$idx",
                sourceBlockHash = "hash-$idx",
                spokenText = "Text $idx",
                spokenTextHash = "shash-$idx",
                updatedAt = 1L,
            )
        }

        // Only b-2 hash changed; b-4 was deleted; b-0, b-1, b-3 unchanged
        val updatedBlocks = listOf(
            TextBlock("b-0", 0, "Text 0", "hash-0"),
            TextBlock("b-1", 1, "Text 1", "hash-1"),
            TextBlock("b-2", 2, "Text 2 edited", "hash-2-new"),
            TextBlock("b-3", 3, "Text 3", "hash-3"),
        )

        val staleIds = detector.findStaleSegmentIds(segments, updatedBlocks)
        assertEquals(listOf("seg-2", "seg-4"), staleIds)
    }
}
