package com.rvbaudio.core.storage

import com.rvbaudio.core.database.dao.AudioSegmentDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages audio_cache/ with LRU eviction:
 * 1. Never deletes pinned offline files (isPinned = true) or currently active/prefetched IDs.
 * 2. Prioritizes deleting audio belonging to STALE SpeechSegments first.
 * 3. Evicts oldest unpinned cache entries until total cache size is under maxBytes.
 */
class AudioCacheManager(
    private val cacheRootDir: File,
    private val audioSegmentDao: AudioSegmentDao,
) {
    fun cacheFileFor(novelId: String, chapterId: String, audioSegmentId: String, ext: String): File {
        val dir = File(cacheRootDir, "audio_cache/$novelId/$chapterId")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$audioSegmentId.$ext")
    }

    suspend fun cleanupStaleAndEvictLru(
        maxCacheBytes: Long,
        protectedAudioIds: Set<String> = emptySet(),
    ): Int = withContext(Dispatchers.IO) {
        var deletedCount = 0

        // Step 1: Delete stale audio segments first (unless protected/active)
        val staleSegments = audioSegmentDao.getStaleAudioSegments()
        for (seg in staleSegments) {
            if (seg.id in protectedAudioIds || seg.isPinned) continue
            seg.filePath?.let { File(it).delete() }
            audioSegmentDao.deleteById(seg.id)
            deletedCount++
        }

        // Step 2: LRU eviction if cache exceeds budget
        var totalBytes = audioSegmentDao.getTotalCacheBytes()
        if (totalBytes <= maxCacheBytes) return@withContext deletedCount

        val candidates = audioSegmentDao.getUnpinnedOldestFirst()
        for (seg in candidates) {
            if (totalBytes <= maxCacheBytes) break
            if (seg.id in protectedAudioIds) continue
            seg.filePath?.let { File(it).delete() }
            audioSegmentDao.deleteById(seg.id)
            totalBytes = (totalBytes - seg.fileSizeBytes).coerceAtLeast(0L)
            deletedCount++
        }
        deletedCount
    }

    suspend fun clearAllUnpinnedCache(protectedAudioIds: Set<String> = emptySet()): Int =
        cleanupStaleAndEvictLru(maxCacheBytes = 0L, protectedAudioIds = protectedAudioIds)
}
