package com.rvbaudio.domain.service

data class ParsedChapter(
    val title: String,
    val rawContent: String,
)

class TxtImporter {

    fun parse(
        rawText: String,
        splitMultipleChapters: Boolean,
        fallbackTitle: String = "Chương 1",
    ): List<ParsedChapter> {
        val unified = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (unified.isEmpty()) return emptyList()

        if (!splitMultipleChapters) {
            return listOf(
                ParsedChapter(
                    title = fallbackTitle.trim().ifEmpty { "Chương 1" },
                    rawContent = unified,
                ),
            )
        }

        val lines = unified.split('\n')
        val headingIndices = mutableListOf<Int>()
        for (i in lines.indices) {
            val trimmed = lines[i].trim()
            if (trimmed.isNotEmpty() && trimmed.length <= 120 && CHAPTER_HEADING_REGEX.matches(trimmed)) {
                headingIndices.add(i)
            }
        }

        if (headingIndices.size < 2) {
            val singleTitle = if (headingIndices.size == 1 && headingIndices[0] == 0) {
                lines[0].trim()
            } else {
                fallbackTitle.trim().ifEmpty { "Chương 1" }
            }
            val body = if (headingIndices.size == 1 && headingIndices[0] == 0) {
                lines.drop(1).joinToString("\n").trim()
            } else {
                unified
            }
            if (body.isEmpty()) return emptyList()
            return listOf(ParsedChapter(title = singleTitle, rawContent = body))
        }

        val result = mutableListOf<ParsedChapter>()

        // Optional prologue before the first heading
        val firstHeading = headingIndices.first()
        if (firstHeading > 0) {
            val prologue = lines.subList(0, firstHeading).joinToString("\n").trim()
            if (prologue.isNotEmpty()) {
                result.add(ParsedChapter(title = "Mở đầu", rawContent = prologue))
            }
        }

        for (idx in headingIndices.indices) {
            val startLine = headingIndices[idx]
            val endLine = if (idx + 1 < headingIndices.size) headingIndices[idx + 1] else lines.size
            val title = lines[startLine].trim()
            val body = if (startLine + 1 < endLine) {
                lines.subList(startLine + 1, endLine).joinToString("\n").trim()
            } else {
                ""
            }
            if (body.isNotEmpty()) {
                result.add(ParsedChapter(title = title, rawContent = body))
            }
        }

        return result
    }

    private companion object {
        val CHAPTER_HEADING_REGEX = Regex(
            pattern = "^(?:(?:Quyển|Tập|Phần|Book|Part|Volume)\\s+\\S+\\s*[-–—:,]?\\s*)?" +
                "(?:(?:Chương|Hồi|Tiết|Chapter|Ch\\.?|Episode|Ep\\.?)\\s+[0-9IVXLCDM]+(?:[\\s:：.\\-–—].*)?|" +
                "第[0-9零一二三四五六七八九十百千万两]+[章节回卷节](?:[\\s:：.\\-–—].*)?)$",
            option = RegexOption.IGNORE_CASE,
        )
    }
}
