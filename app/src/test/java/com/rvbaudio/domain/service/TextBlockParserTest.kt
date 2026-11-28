package com.rvbaudio.domain.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.text.Normalizer

class TextBlockParserTest {

    private val parser = TextBlockParser()

    @Test
    fun parseToBlocks_singleNewlinesStayInSameBlock() {
        val raw = "Dòng thứ nhất.\nDòng thứ hai cùng đoạn."
        val blocks = parser.parseToBlocks(raw)

        assertEquals(1, blocks.size)
        assertEquals(0, blocks[0].ordinal)
        assertEquals("Dòng thứ nhất.\nDòng thứ hai cùng đoạn.", blocks[0].text)
    }

    @Test
    fun parseToBlocks_blankLineSplitsIntoTwoBlocks() {
        val raw = "Đoạn một.\n\nĐoạn hai."
        val blocks = parser.parseToBlocks(raw)

        assertEquals(2, blocks.size)
        assertEquals(listOf(0, 1), blocks.map { it.ordinal })
        assertEquals(listOf("Đoạn một.", "Đoạn hai."), blocks.map { it.text })
    }

    @Test
    fun parseToBlocks_multipleConsecutiveBlankLinesDoNotCreateEmptyBlocks() {
        val raw = "Đoạn một.\n\n   \t  \n\n\nĐoạn hai.\n   \n\nĐoạn ba."
        val blocks = parser.parseToBlocks(raw)

        assertEquals(3, blocks.size)
        assertEquals(listOf(0, 1, 2), blocks.map { it.ordinal })
        assertEquals(listOf("Đoạn một.", "Đoạn hai.", "Đoạn ba."), blocks.map { it.text })
    }

    @Test
    fun parseToBlocks_crlfAndLfProduceEquivalentTextAndHash() {
        val lf = "Đoạn 1 dòng A.\nĐoạn 1 dòng B.\n\nĐoạn 2."
        val crlf = "Đoạn 1 dòng A.\r\nĐoạn 1 dòng B.\r\n\r\nĐoạn 2."

        val lfBlocks = parser.parseToBlocks(lf)
        val crlfBlocks = parser.parseToBlocks(crlf)

        assertEquals(2, lfBlocks.size)
        assertEquals(lfBlocks.map { it.ordinal }, crlfBlocks.map { it.ordinal })
        assertEquals(lfBlocks.map { it.text }, crlfBlocks.map { it.text })
        assertEquals(lfBlocks.map { it.textHash }, crlfBlocks.map { it.textHash })
    }

    @Test
    fun parseToBlocks_leadingAndTrailingWhitespaceDoNotCreateEmptyBlocks() {
        val raw = "   \r\n\t\n\n  Đoạn duy nhất.  \n\n   \t  "
        val blocks = parser.parseToBlocks(raw)

        assertEquals(1, blocks.size)
        assertEquals(0, blocks[0].ordinal)
        assertEquals("Đoạn duy nhất.", blocks[0].text)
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
        val raw = "Hắn gật đầu.\n\nHắn gật đầu."
        val blocks = parser.parseToBlocks(raw)

        assertEquals(2, blocks.size)
        assertEquals(blocks[0].text, blocks[1].text)
        assertEquals(blocks[0].textHash, blocks[1].textHash)
        assertNotEquals(blocks[0].blockId, blocks[1].blockId)
        assertEquals(0, blocks[0].ordinal)
        assertEquals(1, blocks[1].ordinal)
    }
}
