package com.rvbaudio.core.storage

import androidx.room.withTransaction
import com.rvbaudio.core.database.RvbDatabase
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.domain.model.ChapterVersionSnapshot
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.VersionStatus
import com.rvbaudio.domain.model.VersionType
import java.util.UUID

sealed interface SaveVersionResult {
    data class Success(val version: ChapterVersionEntity) : SaveVersionResult
    data class Rejected(val reason: String) : SaveVersionResult
    data class StorageError(val reason: String, val cause: Throwable? = null) : SaveVersionResult
}

/**
 * Coordinates safe filesystem snapshot writes with Room metadata updates.
 * Guarantees:
 * - ORIGINAL versions are immutable (cannot be overwritten once READY).
 * - Room metadata is only written as READY after the snapshot file exists and is verified.
 * - chapters.activeVersionId only ever points to an existing READY version of that chapter.
 */
class ChapterVersionStore(
    private val database: RvbDatabase,
    private val fileStorageManager: FileStorageManager,
) {
    private val chapterDao = database.chapterDao()
    private val versionDao = database.chapterVersionDao()

    suspend fun saveNewVersion(
        novelId: String,
        chapterId: String,
        versionType: String,
        blocks: List<TextBlock>,
        createdFromVersionId: String? = null,
        setAsActive: Boolean = true,
        modelUsed: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): SaveVersionResult {
        val chapter = chapterDao.getById(chapterId)
            ?: return SaveVersionResult.Rejected("Chapter not found: $chapterId")
        if (chapter.novelId != novelId) {
            return SaveVersionResult.Rejected("Chapter $chapterId does not belong to novel $novelId")
        }

        if (versionType == VersionType.ORIGINAL) {
            val existingOriginal = versionDao.getCurrentReadyByType(chapterId, VersionType.ORIGINAL)
            if (existingOriginal != null) {
                return SaveVersionResult.Rejected("ORIGINAL version is immutable and already exists for chapter $chapterId")
            }
            if (createdFromVersionId != null) {
                return SaveVersionResult.Rejected("ORIGINAL version must have createdFromVersionId = null")
            }
        } else if (createdFromVersionId != null) {
            val sourceVersion = versionDao.getById(createdFromVersionId)
            if (sourceVersion == null || sourceVersion.chapterId != chapterId) {
                return SaveVersionResult.Rejected("Invalid createdFromVersionId: $createdFromVersionId")
            }
        }

        val nextRevision = (versionDao.getMaxRevision(chapterId, versionType) ?: 0) + 1
        val versionId = UUID.randomUUID().toString()
        val snapshot = ChapterVersionSnapshot(
            versionId = versionId,
            chapterId = chapterId,
            versionType = versionType,
            revision = nextRevision,
            createdFromVersionId = createdFromVersionId,
            blocks = blocks,
        )

        // Steps 1-3: Safe write on filesystem (.tmp -> verify -> atomic rename)
        val writeResult = fileStorageManager.writeChapterSnapshot(
            novelId = novelId,
            chapterId = chapterId,
            snapshot = snapshot,
        )
        if (writeResult is StorageWriteResult.Failure) {
            return SaveVersionResult.StorageError(writeResult.reason, writeResult.cause)
        }
        val successWrite = writeResult as StorageWriteResult.Success

        // Step 4: Commit READY metadata in Room transaction only after file is verified
        val entity = ChapterVersionEntity(
            id = versionId,
            chapterId = chapterId,
            versionType = versionType,
            revision = nextRevision,
            createdFromVersionId = createdFromVersionId,
            status = VersionStatus.READY,
            isCurrent = true,
            filePath = successWrite.relativePath,
            contentHash = successWrite.contentHash,
            blockCount = successWrite.blockCount,
            wordCount = successWrite.wordCount,
            modelUsed = modelUsed,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        )

        return try {
            database.withTransaction {
                versionDao.clearCurrentForType(chapterId, versionType, nowMillis)
                versionDao.insert(entity)
                if (setAsActive) {
                    chapterDao.updateActiveVersionId(chapterId, versionId, nowMillis)
                }
            }
            SaveVersionResult.Success(entity)
        } catch (t: Throwable) {
            // Best-effort cleanup of orphan file if Room transaction failed
            fileStorageManager.deleteFile(successWrite.relativePath)
            SaveVersionResult.StorageError(
                reason = t.message ?: "Room transaction failed after writing file",
                cause = t,
            )
        }
    }

    /**
     * Updates chapters.activeVersionId only if the target version exists, belongs to the chapter,
     * and has status == READY.
     */
    suspend fun setActiveVersion(
        chapterId: String,
        versionId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val target = versionDao.getById(versionId) ?: return false
        if (target.chapterId != chapterId || target.status != VersionStatus.READY) {
            return false
        }
        database.withTransaction {
            versionDao.clearCurrentForType(chapterId, target.versionType, nowMillis)
            versionDao.updateStatusAndCurrent(
                versionId = target.id,
                status = VersionStatus.READY,
                isCurrent = true,
                updatedAt = nowMillis,
            )
            chapterDao.updateActiveVersionId(chapterId, target.id, nowMillis)
        }
        return true
    }

    suspend fun loadVersionSnapshot(versionId: String): StorageReadResult {
        val entity = versionDao.getById(versionId)
            ?: return StorageReadResult.MissingFile("version:$versionId")
        return fileStorageManager.readChapterSnapshot(
            relativePath = entity.filePath,
            expectedContentHash = entity.contentHash,
        )
    }
}
