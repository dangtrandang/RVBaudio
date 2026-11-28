package com.rvbaudio.domain.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VersionEditServiceTest {

    private val parser = TextBlockParser()
    private val service = VersionEditService(parser)

    @Test
    fun editSplitMergeDelete_maintainBlockIdStabilityAndContiguousOrdinals() {
        val initial = parser.parseToBlocks("Đoạn A.\n\nĐoạn B.\n\nĐoạn C.")
        val idA = initial[0].blockId
        val idB = initial[1].blockId
        val idC = initial[2].blockId

        // 1. Edit in place keeps blockId and updates hash only for edited block
        val edited = service.editBlock(initial, idB, "Đoạn B đã sửa.")
        assertEquals(idB, edited[1].blockId)
        assertNotEquals(initial[1].textHash, edited[1].textHash)
        assertEquals(initial[0].textHash, edited[0].textHash)
        assertEquals(initial[2].textHash, edited[2].textHash)

        // 2. Split keeps first blockId, assigns new blockId with sourceBlockId for second part
        val split = service.splitBlock(edited, idB, "Nửa đầu B.", "Nửa sau B.")
        assertEquals(4, split.size)
        assertEquals(listOf(0, 1, 2, 3), split.map { it.ordinal })
        assertEquals(idB, split[1].blockId)
        assertNotEquals(idB, split[2].blockId)
        assertEquals(idB, split[2].sourceBlockId)

        // 3. Merge with next keeps first blockId
        val merged = service.mergeWithNext(split, idB)
        assertEquals(3, merged.size)
        assertEquals(listOf(0, 1, 2), merged.map { it.ordinal })
        assertEquals(idB, merged[1].blockId)
        assertEquals("Nửa đầu B.\nNửa sau B.", merged[1].text)

        // 4. Delete removes block and re-indexes ordinals
        val deleted = service.deleteBlock(merged, idA)
        assertEquals(2, deleted.size)
        assertEquals(listOf(0, 1), deleted.map { it.ordinal })
        assertEquals(listOf(idB, idC), deleted.map { it.blockId })
    }
}
