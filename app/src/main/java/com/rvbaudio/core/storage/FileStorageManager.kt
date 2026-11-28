package com.rvbaudio.core.storage

import com.rvbaudio.domain.model.ChapterVersionSnapshot
import com.rvbaudio.domain.service.TextBlockParser
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

sealed interface StorageWriteResult {
    data class Success(
        val relativePath: String,
        val contentHash: String,
        val blockCount: Int,
        val wordCount: Int,
    ) : StorageWriteResult

    data class Failure(
        val reason: String,
        val cause: Throwable? = null,
    ) : StorageWriteResult
}

sealed interface StorageReadResult {
    data class Success(
        val snapshot: ChapterVersionSnapshot,
        val contentHash: String,
    ) : StorageReadResult

    data class MissingFile(
        val relativePath: String,
    ) : StorageReadResult

    data class CorruptedFile(
        val relativePath: String,
        val reason: String,
        val cause: Throwable? = null,
    ) : StorageReadResult
}

/**
 * Manages internal app files for chapter content snapshots and covers.
 * Uses relative paths rooted at [rootDir] (app filesDir) and atomic .tmp write protocol.
 */
class FileStorageManager(
    private val rootDir: File,
    private val textBlockParser: TextBlockParser = TextBlockParser(),
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    fun chapterVersionRelativePath(
        novelId: String,
        chapterId: String,
        versionType: String,
        versionId: String,
    ): String = "novels/$novelId/chapters/$chapterId/${versionType}_${versionId}.json"

    fun novelCoverRelativePath(novelId: String): String = "novels/$novelId/cover.jpg"

    fun writeNovelCover(novelId: String, bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        val relativePath = novelCoverRelativePath(novelId)
        var tempFile: File? = null
        return try {
            val targetFile = resolveFile(relativePath)
            val parentDir = targetFile.parentFile ?: return null
            if (!parentDir.exists() && !parentDir.mkdirs()) return null
            tempFile = File(parentDir, "${targetFile.name}$TEMP_SUFFIX")
            FileOutputStream(tempFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            moveAtomically(tempFile, targetFile)
            relativePath
        } catch (_: Throwable) {
            tempFile?.let { if (it.exists()) it.delete() }
            null
        }
    }

    fun resolveFile(relativePath: String): File {
        val canonicalRoot = rootDir.canonicalFile
        val resolved = File(canonicalRoot, relativePath).canonicalFile
        require(resolved.path.startsWith(canonicalRoot.path + File.separator) || resolved == canonicalRoot) {
            "Invalid relative path outside storage root: $relativePath"
        }
        return resolved
    }

    fun exists(relativePath: String): Boolean = runCatching {
        resolveFile(relativePath).isFile
    }.getOrDefault(false)

    fun deleteFile(relativePath: String): Boolean = runCatching {
        val file = resolveFile(relativePath)
        !file.exists() || file.delete()
    }.getOrDefault(false)

    /**
     * Safe 3-step filesystem write before Room metadata update:
     * 1. Write bytes to {target}.tmp with flush + fsync
     * 2. Verify non-empty, valid JSON parse, block count, and compute SHA-256 contentHash
     * 3. Atomically rename .tmp to final target path
     */
    fun writeChapterSnapshot(
        novelId: String,
        chapterId: String,
        snapshot: ChapterVersionSnapshot,
    ): StorageWriteResult {
        val relativePath = chapterVersionRelativePath(
            novelId = novelId,
            chapterId = chapterId,
            versionType = snapshot.versionType,
            versionId = snapshot.versionId,
        )
        val orderedSnapshot = snapshot.copy(
            blocks = snapshot.blocks.sortedBy { it.ordinal },
        )

        var tempFile: File? = null
        return try {
            val targetFile = resolveFile(relativePath)
            val parentDir = targetFile.parentFile
                ?: return StorageWriteResult.Failure("Missing parent directory for $relativePath")
            if (!parentDir.exists() && !parentDir.mkdirs()) {
                return StorageWriteResult.Failure("Failed to create directory: ${parentDir.path}")
            }

            tempFile = File(parentDir, "${targetFile.name}$TEMP_SUFFIX")
            val serializedBytes = json.encodeToString(orderedSnapshot).toByteArray(Charsets.UTF_8)

            // Step 1: Write to temporary file and fsync
            FileOutputStream(tempFile).use { fos ->
                fos.write(serializedBytes)
                fos.flush()
                fos.fd.sync()
            }

            // Step 2: Verify written temporary file
            val verifiedBytes = tempFile.readBytes()
            if (verifiedBytes.isEmpty()) {
                tempFile.delete()
                return StorageWriteResult.Failure("Written temporary file is empty: ${tempFile.name}")
            }
            val parsedBack = json.decodeFromString<ChapterVersionSnapshot>(
                verifiedBytes.toString(Charsets.UTF_8),
            )
            if (parsedBack.versionId != orderedSnapshot.versionId ||
                parsedBack.blocks.size != orderedSnapshot.blocks.size
            ) {
                tempFile.delete()
                return StorageWriteResult.Failure("Verification mismatch after writing snapshot")
            }
            val contentHash = textBlockParser.computeSha256Hex(verifiedBytes)

            // Step 3: Atomic move from .tmp to final target
            moveAtomically(tempFile, targetFile)

            StorageWriteResult.Success(
                relativePath = relativePath,
                contentHash = contentHash,
                blockCount = orderedSnapshot.blocks.size,
                wordCount = textBlockParser.countWords(orderedSnapshot.blocks),
            )
        } catch (t: Throwable) {
            tempFile?.let { if (it.exists()) it.delete() }
            StorageWriteResult.Failure(
                reason = t.message ?: "Failed to write chapter snapshot",
                cause = t,
            )
        }
    }

    fun readChapterSnapshot(
        relativePath: String,
        expectedContentHash: String? = null,
    ): StorageReadResult {
        val file = try {
            resolveFile(relativePath)
        } catch (t: Throwable) {
            return StorageReadResult.CorruptedFile(
                relativePath = relativePath,
                reason = t.message ?: "Invalid file path",
                cause = t,
            )
        }

        if (!file.exists() || !file.isFile) {
            return StorageReadResult.MissingFile(relativePath)
        }

        return try {
            val bytes = file.readBytes()
            if (bytes.isEmpty()) {
                return StorageReadResult.CorruptedFile(
                    relativePath = relativePath,
                    reason = "Snapshot file is empty",
                )
            }
            val actualHash = textBlockParser.computeSha256Hex(bytes)
            if (expectedContentHash != null && actualHash != expectedContentHash) {
                return StorageReadResult.CorruptedFile(
                    relativePath = relativePath,
                    reason = "Content hash mismatch (expected=$expectedContentHash, actual=$actualHash)",
                )
            }
            val parsed = json.decodeFromString<ChapterVersionSnapshot>(bytes.toString(Charsets.UTF_8))
            val ordered = parsed.copy(blocks = parsed.blocks.sortedBy { it.ordinal })
            StorageReadResult.Success(snapshot = ordered, contentHash = actualHash)
        } catch (t: Throwable) {
            StorageReadResult.CorruptedFile(
                relativePath = relativePath,
                reason = t.message ?: "Failed to parse snapshot JSON",
                cause = t,
            )
        }
    }

    /**
     * Deletes any leftover .tmp files under rootDir/novels left behind by abrupt process termination.
     */
    fun cleanupOrphanTempFiles(): Int {
        val novelsDir = File(rootDir, "novels")
        if (!novelsDir.exists()) return 0
        var removed = 0
        novelsDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(TEMP_SUFFIX) }
            .forEach { file ->
                if (file.delete()) removed++
            }
        return removed
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private companion object {
        const val TEMP_SUFFIX = ".tmp"
    }
}
