package com.rvbaudio.domain.service

import com.rvbaudio.core.database.dao.AudioSegmentDao
import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.tts.AudioSynthesisManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pins / exports all synthesized audio segments of a chapter into permanent offline storage
 * (filesDir/audio/{novelId}/{chapterId}/) and marks them isPinned = true so LRU never evicts them.
 */
class AudiobookExporter(
    private val filesDir: File,
    private val speechScriptManager: SpeechScriptManager,
    private val speechDao: SpeechDao,
    private val audioSynthesisManager: AudioSynthesisManager,
    private val audioSegmentDao: AudioSegmentDao,
) {
    suspend fun exportChapterOffline(novelId: String, chapterId: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val script = speechScriptManager.ensureScriptReady(chapterId)
                    ?: error("Không có nội dung chương để xuất audiobook.")
                val segments = speechDao.getSegmentsByScript(script.id)
                if (segments.isEmpty()) error("Kịch bản đọc rỗng.")

                val targetDir = File(filesDir, "audio/$novelId/$chapterId").apply { mkdirs() }
                segments.forEachIndexed { idx, seg ->
                    val audio = audioSynthesisManager.getOrSynthesize(novelId, seg)
                    val src = File(audio.filePath ?: error("Thiếu file audio cho đoạn #$idx"))
                    val ext = src.extension.ifEmpty { "wav" }
                    val dst = File(targetDir, "${"%04d".format(idx)}_${audio.id}.$ext")
                    if (src.absolutePath != dst.absolutePath) {
                        src.copyTo(dst, overwrite = true)
                    }
                    audioSegmentDao.updatePinnedPath(audio.id, pinned = true, filePath = dst.absolutePath)
                }
                targetDir
            }
        }
}
