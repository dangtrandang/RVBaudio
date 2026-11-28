package com.rvbaudio.domain.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.text.Normalizer

class TextBlockParserTest {

    private val parser = TextBlockParser()

    @Test
    fun parseToBlocks_preservesOrdinalOrder() {
        val raw = "Đoạn một.\r\n\r\nĐoạn hai.\nĐoạn ba."
        val blocks = parser.parseToBlocks(raw)

        assertEquals(3, blocks.size)
        assertEquals(listOf(0, 1, 2), blocks.map { it.ordinal })
        assertEquals(listOf("Đoạn một.", "Đoạn hai.", "Đoạn ba."), blocks.map { it.text })
    }

    @Test
    fun computeTextHash_identicalAfterNormalization() {
        val nfc = "  Tiếng Việt\r\nĐêm khuya  "
        val nfd = Normalizer.normalize("Tiếng Việt\nĐêm khuya", Normalizer.Form.NFD)

        val hash1 = parser.computeTextHash(nfc)
        val hash2 = parser.computeTextHash(nfd)

        assertEquals(hash1, hash2)
    }

    @Test
    fun computeTextHash_differentContentProducesDifferentHash() {
        val hash1 = parser.computeTextHash("Đêm khuya, gió lạnh.")
        val hash2 = parser.computeTextHash("Đêm khuya, gió ấm.")

        assertNotEquals(hash1, hash2)
    }

    @Test
    fun parseToBlocks_duplicateParagraphsHaveDistinctBlockIds() {
        val raw = "Hắn gật đầu.\nHắn gật đầu."
        val blocks = parser.parseToBlocks(raw)

        assertEquals(2, blocks.size)
        assertEquals(blocks[0].text, blocks[1].text)
        assertEquals(blocks[0].textHash, blocks[1].textHash)
        assertNotEquals(blocks[0].blockId, blocks[1].blockId)
        assertEquals(0, blocks[0].ordinal)
        assertEquals(1, blocks[1].ordinal)
    }
}
