package com.rvbaudio.core.storage

import com.rvbaudio.domain.model.ChapterVersionSnapshot
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.VersionType
import com.rvbaudio.domain.service.TextBlockParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileStorageManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val parser = TextBlockParser()

    @Test
    fun writeAndReadChapterSnapshot_succeedsAndPreservesOrdinalOrder() {
        val storage = FileStorageManager(tempFolder.root, parser)
        val unsortedBlocks = listOf(
            TextBlock("b2", 1, "Đoạn hai", parser.computeTextHash("Đoạn hai")),
            TextBlock("b1", 0, "Đoạn một", parser.computeTextHash("Đoạn một")),
        )
        val snapshot = ChapterVersionSnapshot(
            versionId = "ver-1",
            chapterId = "chap-1",
            versionType = VersionType.ORIGINAL,
            revision = 1,
            createdFromVersionId = null,
            blocks = unsortedBlocks,
        )

        val writeResult = storage.writeChapterSnapshot("novel-1", "chap-1", snapshot)
        assertTrue(writeResult is StorageWriteResult.Success)
        val successWrite = writeResult as StorageWriteResult.Success

        assertTrue(storage.exists(successWrite.relativePath))
        // Ensure no .tmp file remains
        val tmpFile = File(storage.resolveFile(successWrite.relativePath).path + ".tmp")
        assertFalse(tmpFile.exists())

        val readResult = storage.readChapterSnapshot(successWrite.relativePath, successWrite.contentHash)
        assertTrue(readResult is StorageReadResult.Success)
        val loaded = (readResult as StorageReadResult.Success).snapshot

        assertEquals(listOf(0, 1), loaded.blocks.map { it.ordinal })
        assertEquals(listOf("b1", "b2"), loaded.blocks.map { it.blockId })
        assertEquals(listOf("Đoạn một", "Đoạn hai"), loaded.blocks.map { it.text })
    }

    @Test
    fun readChapterSnapshot_missingFileReturnsMissingFileWithoutCrashing() {
        val storage = FileStorageManager(tempFolder.root, parser)
        val result = storage.readChapterSnapshot("novels/n1/chapters/c1/ORIGINAL_missing.json")
        assertTrue(result is StorageReadResult.MissingFile)
    }

    @Test
    fun readChapterSnapshot_corruptedJsonOrHashMismatchReturnsCorruptedFile() {
        val storage = FileStorageManager(tempFolder.root, parser)
        val blocks = parser.parseToBlocks("Nội dung chuẩn.")
        val snapshot = ChapterVersionSnapshot(
            versionId = "ver-2",
            chapterId = "chap-2",
            versionType = VersionType.ORIGINAL,
            revision = 1,
            blocks = blocks,
        )
        val writeSuccess = storage.writeChapterSnapshot("n1", "chap-2", snapshot) as StorageWriteResult.Success

        // Corrupt hash check
        val mismatch = storage.readChapterSnapshot(writeSuccess.relativePath, expectedContentHash = "deadbeef")
        assertTrue(mismatch is StorageReadResult.CorruptedFile)

        // Corrupt JSON on disk
        storage.resolveFile(writeSuccess.relativePath).writeText("{broken-json")
        val broken = storage.readChapterSnapshot(writeSuccess.relativePath)
        assertTrue(broken is StorageReadResult.CorruptedFile)
    }

    @Test
    fun cleanupOrphanTempFiles_removesLeftoverTmpFiles() {
        val storage = FileStorageManager(tempFolder.root, parser)
        val orphan = File(tempFolder.root, "novels/n1/chapters/c1/ORIGINAL_x.json.tmp")
        orphan.parentFile?.mkdirs()
        orphan.writeText("partial")

        val removed = storage.cleanupOrphanTempFiles()
        assertEquals(1, removed)
        assertFalse(orphan.exists())
    }
}
