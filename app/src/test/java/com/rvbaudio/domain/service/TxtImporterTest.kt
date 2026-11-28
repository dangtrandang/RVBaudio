package com.rvbaudio.domain.service

import org.junit.Assert.assertEquals
import org.junit.Test

class TxtImporterTest {

    private val importer = TxtImporter()

    @Test
    fun parse_splitsMultipleVietnameseChaptersAndKeepsPrologue() {
        val raw = """
            Lời tựa mở đầu của tác giả.

            Chương 1: Khởi đầu
            Đoạn 1 chương 1.

            Đoạn 2 chương 1.

            Chương 2: Lên đường
            Đoạn 1 chương 2.
        """.trimIndent()

        val chapters = importer.parse(raw, splitMultipleChapters = true)

        assertEquals(3, chapters.size)
        assertEquals("Mở đầu", chapters[0].title)
        assertEquals("Chương 1: Khởi đầu", chapters[1].title)
        assertEquals("Chương 2: Lên đường", chapters[2].title)
    }

    @Test
    fun parse_splitsEnglishAndChineseChapterHeadings() {
        val raw = """
            Chapter 1: Awakening
            First body.

            第2章 启程
            Second body.
        """.trimIndent()

        val chapters = importer.parse(raw, splitMultipleChapters = true)

        assertEquals(2, chapters.size)
        assertEquals("Chapter 1: Awakening", chapters[0].title)
        assertEquals("第2章 启程", chapters[1].title)
    }

    @Test
    fun parse_singleChapterModeDoesNotSplit() {
        val raw = "Chương 1\nNội dung 1\n\nChương 2\nNội dung 2"
        val chapters = importer.parse(raw, splitMultipleChapters = false, fallbackTitle = "Bản đầy đủ")

        assertEquals(1, chapters.size)
        assertEquals("Bản đầy đủ", chapters[0].title)
    }
}
