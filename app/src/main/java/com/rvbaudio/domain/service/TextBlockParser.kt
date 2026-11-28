package com.rvbaudio.domain.service

import com.rvbaudio.domain.model.TextBlock
import java.security.MessageDigest
import java.text.Normalizer
import java.util.UUID

class TextBlockParser {

    /**
     * Canonical normalization rule shared across all components:
     * 1. Unify line endings (\r\n and \r -> \n)
     * 2. Trim leading and trailing whitespace
     * 3. Normalize Unicode to NFC
     */
    fun normalizeText(raw: String): String {
        val unified = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        return Normalizer.normalize(unified, Normalizer.Form.NFC)
    }

    fun computeTextHash(rawText: String): String {
        val normalized = normalizeText(rawText)
        return computeSha256Hex(normalized.toByteArray(Charsets.UTF_8))
    }

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (byte in digest) {
            sb.append(String.format("%02x", byte))
        }
        return sb.toString()
    }

    /**
     * Splits raw chapter text into ordered TextBlocks:
     * - Normalizes CRLF and CR to LF.
     * - Splits only on one or more blank lines (preserving single newlines within a block).
     * - Trims each block, drops empty/whitespace-only blocks, and assigns contiguous ordinals from 0.
     * - Every block gets its own unique blockId even when two blocks have identical text.
     */
    fun parseToBlocks(
        rawContent: String,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): List<TextBlock> {
        val unified = rawContent
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        val paragraphs = unified
            .split(BLANK_LINE_REGEX)
            .map { normalizeText(it) }
            .filter { it.isNotEmpty() }

        return paragraphs.mapIndexed { index, normalized ->
            TextBlock(
                blockId = idGenerator(),
                ordinal = index,
                text = normalized,
                textHash = computeSha256Hex(normalized.toByteArray(Charsets.UTF_8)),
                sourceBlockId = null,
            )
        }
    }

    fun countWords(blocks: List<TextBlock>): Int {
        var count = 0
        for (block in blocks) {
            if (block.text.isNotBlank()) {
                count += block.text.split(WHITESPACE_REGEX).count { it.isNotEmpty() }
            }
        }
        return count
    }

    private companion object {
        val BLANK_LINE_REGEX = Regex("\\n(?:[ \\t]*\\n)+")
        val WHITESPACE_REGEX = Regex("\\s+")
    }
}
