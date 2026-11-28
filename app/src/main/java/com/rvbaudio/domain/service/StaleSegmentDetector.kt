package com.rvbaudio.domain.service

import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.database.entity.SpeechScriptStatus
import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import com.rvbaudio.core.database.entity.SpeechSegmentStatus
import com.rvbaudio.domain.model.TextBlock

/**
 * Detects only the SpeechSegments affected when a ChapterVersion's TextBlocks are edited,
 * split, merged, or deleted. Unaffected blocks keep their ACTIVE status and rendered audio.
 */
class StaleSegmentDetector(
    private val speechDao: SpeechDao? = null,
) {
    fun findStaleSegmentIds(
        existingSegments: List<SpeechSegmentEntity>,
        updatedBlocks: List<TextBlock>,
    ): List<String> {
        val blockHashById = updatedBlocks.associate { it.blockId to it.textHash }
        return existingSegments
            .filter { seg ->
                val currentHash = blockHashById[seg.sourceBlockId]
                currentHash == null || currentHash != seg.sourceBlockHash
            }
            .map { it.id }
    }

    suspend fun markStaleForChapter(
        chapterId: String,
        updatedBlocks: List<TextBlock>,
    ): Int {
        val dao = speechDao ?: return 0
        val latestScript = dao.getLatestScriptForChapter(chapterId) ?: return 0
        val segments = dao.getSegmentsByScript(latestScript.id)
        val staleIds = findStaleSegmentIds(segments, updatedBlocks)
        if (staleIds.isNotEmpty()) {
            val now = System.currentTimeMillis()
            dao.updateSegmentsStatus(staleIds, SpeechSegmentStatus.STALE, now)
            dao.updateScriptStatus(latestScript.id, SpeechScriptStatus.PARTIAL_STALE, now)
        }
        return staleIds.size
    }
}
