package com.rvbaudio.domain.service

import com.rvbaudio.core.database.entity.ChapterSummaryEntity
import com.rvbaudio.core.database.entity.MemoryCharacterEntity
import com.rvbaudio.core.database.entity.MemoryEventEntity
import com.rvbaudio.core.database.entity.MemoryTermEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryContextBuilderTest {

    private val builder = MemoryContextBuilder()

    @Test
    fun formatContext_preventsFutureSpoilersAndMatchesOnlyMentionedEntities() {
        val now = 1L
        val chars = listOf(
            MemoryCharacterEntity(
                id = "c1",
                novelId = "n1",
                canonicalName = "Trần Bình An",
                aliasesJson = """["Bình An"]""",
                pronouns = "hắn",
                description = "Thiếu niên trấn nhỏ",
                sourceChapterId = "ch1",
                firstSeenChapterOrder = 1,
                lastUpdatedChapterOrder = 5,
                createdAt = now,
                updatedAt = now,
            ),
            MemoryCharacterEntity(
                id = "c2",
                novelId = "n1",
                canonicalName = "Tề Tĩnh Xuân",
                description = "Nhân vật xuất hiện sau",
                sourceChapterId = "ch15",
                firstSeenChapterOrder = 15,
                lastUpdatedChapterOrder = 15,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val terms = listOf(
            MemoryTermEntity(
                id = "t1",
                novelId = "n1",
                termOriginal = "Kiếm Khí Trường Thành",
                termTranslated = "Kiếm Khí Trường Thành",
                category = "LOCATION",
                sourceChapterId = "ch2",
                firstSeenChapterOrder = 2,
                lastUpdatedChapterOrder = 2,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val events = listOf(
            MemoryEventEntity(
                id = "e1",
                novelId = "n1",
                sourceChapterId = "ch12",
                firstSeenChapterOrder = 12,
                lastUpdatedChapterOrder = 12,
                title = "Sự kiện chương 12",
                summary = "Spoiler tương lai",
                createdAt = now,
                updatedAt = now,
            ),
        )
        val summaries = listOf(
            ChapterSummaryEntity("ch9", "n1", 9, "Tóm tắt chương 9", createdAt = now, updatedAt = now),
            ChapterSummaryEntity("ch10", "n1", 10, "Tóm tắt chương 10", createdAt = now, updatedAt = now),
        )

        val context = builder.formatContext(
            currentChapterOrder = 10,
            chapterRawText = "Bình An rời khỏi trấn hướng về Kiếm Khí Trường Thành. Tề Tĩnh Xuân.",
            characters = chars,
            relationships = emptyList(),
            terms = terms,
            openEvents = events,
            recentSummaries = summaries,
        )

        assertNotNull(context)
        assertTrue(context!!.contains("Trần Bình An"))
        assertTrue(context.contains("Kiếm Khí Trường Thành"))
        assertTrue(context.contains("Tóm tắt chương 9"))
        // Future spoiler entities (chapter > 10) and current chapter summary must be excluded
        assertFalse(context.contains("Tề Tĩnh Xuân"))
        assertFalse(context.contains("Spoiler tương lai"))
        assertFalse(context.contains("Tóm tắt chương 10"))
    }
}
