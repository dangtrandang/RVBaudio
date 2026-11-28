package com.rvbaudio.core.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import com.rvbaudio.core.storage.AudioCacheManager
import com.rvbaudio.core.tts.AudioSynthesisManager
import com.rvbaudio.core.tts.TtsConfigStore
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.domain.service.SpeechScriptManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import androidx.core.content.ContextCompat
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class PlaybackUiState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val novelId: String? = null,
    val chapterId: String? = null,
    val chapterTitle: String = "",
    val activeBlockId: String? = null,
    val currentSegmentIndex: Int = 0,
    val totalSegments: Int = 0,
    val errorMessage: String? = null,
)

class PlaybackManager(
    private val appContext: Context,
    private val chapterDao: ChapterDao,
    private val chapterRepository: ChapterRepository,
    private val speechDao: SpeechDao,
    private val speechScriptManager: SpeechScriptManager,
    private val audioSynthesisManager: AudioSynthesisManager,
    private val audioCacheManager: AudioCacheManager,
    private val ttsConfigStore: TtsConfigStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var playJob: Job? = null

    private var currentSegments: List<SpeechSegmentEntity> = emptyList()
    private var currentIndex: Int = 0
    private var activeNovelId: String? = null
    private var activeChapterId: String? = null
    private val protectedAudioIds = mutableSetOf<String>()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private suspend fun ensureController(): MediaController {
        controller?.let { return it }
        val token = SessionToken(appContext, ComponentName(appContext, AudiobookService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        val mc = suspendCancellableCoroutine<MediaController> { cont ->
            future.addListener(
                {
                    try {
                        if (cont.isActive) cont.resume(future.get())
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
            cont.invokeOnCancellation { future.cancel(true) }
        }
        mc.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _state.update { it.copy(isPlaying = isPlaying) }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED && _state.value.isActive) {
                        playNextSegmentOrChapter()
                    }
                }
            },
        )
        controller = mc
        return mc
    }

    fun playChapter(novelId: String, chapterId: String, startFromBlockId: String? = null) {
        playJob?.cancel()
        playJob = scope.launch {
            _state.update {
                it.copy(
                    isActive = true,
                    isPreparing = true,
                    novelId = novelId,
                    chapterId = chapterId,
                    errorMessage = null,
                )
            }
            val chapter = chapterDao.getById(chapterId)
            val script = speechScriptManager.ensureScriptReady(chapterId)
            if (chapter == null || script == null) {
                _state.update {
                    it.copy(isPreparing = false, isActive = false, errorMessage = "Chưa có nội dung để đọc.")
                }
                return@launch
            }
            val segments = withContext(Dispatchers.IO) { speechDao.getSegmentsByScript(script.id) }
            if (segments.isEmpty()) {
                _state.update {
                    it.copy(isPreparing = false, isActive = false, errorMessage = "Kịch bản đọc rỗng.")
                }
                return@launch
            }

            activeNovelId = novelId
            activeChapterId = chapterId
            currentSegments = segments
            currentIndex = if (startFromBlockId != null) {
                segments.indexOfFirst { it.sourceBlockId == startFromBlockId }.takeIf { it >= 0 } ?: 0
            } else {
                0
            }

            _state.update {
                it.copy(
                    chapterTitle = chapter.titleTranslated ?: chapter.titleOriginal,
                    totalSegments = segments.size,
                )
            }
            playCurrentSegment()
        }
    }

    private fun playCurrentSegment() {
        val novelId = activeNovelId ?: return
        val chapterId = activeChapterId ?: return
        val segment = currentSegments.getOrNull(currentIndex) ?: return

        scope.launch {
            _state.update {
                it.copy(
                    isPreparing = true,
                    activeBlockId = segment.sourceBlockId,
                    currentSegmentIndex = currentIndex,
                    errorMessage = null,
                )
            }
            try {
                val audio = audioSynthesisManager.getOrSynthesize(novelId, segment)
                val filePath = audio.filePath ?: throw IllegalStateException("Audio file path missing")
                protectedAudioIds.add(audio.id)

                val mc = ensureController()
                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.fromFile(File(filePath)))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(_state.value.chapterTitle)
                            .setSubtitle("Đoạn ${currentIndex + 1}/${currentSegments.size}")
                            .build(),
                    )
                    .build()
                mc.setMediaItem(mediaItem)
                mc.prepare()
                mc.play()

                _state.update { it.copy(isPreparing = false, isPlaying = true) }
                saveAudioProgress(novelId, chapterId, audio.id)

                // Prefetch next 2 segments in background
                launch(Dispatchers.IO) {
                    for (offset in 1..2) {
                        val nextSeg = currentSegments.getOrNull(currentIndex + offset) ?: break
                        runCatching {
                            val prefetched = audioSynthesisManager.getOrSynthesize(novelId, nextSeg)
                            protectedAudioIds.add(prefetched.id)
                        }
                    }
                    val maxBytes = ttsConfigStore.config.value.maxCacheMb.toLong() * 1024L * 1024L
                    audioCacheManager.cleanupStaleAndEvictLru(maxBytes, protectedAudioIds.toSet())
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(isPreparing = false, isPlaying = false, errorMessage = t.message ?: "Lỗi phát audio")
                }
            }
        }
    }

    private fun playNextSegmentOrChapter() {
        if (currentIndex + 1 < currentSegments.size) {
            currentIndex++
            playCurrentSegment()
        } else {
            // Auto-advance to next chapter
            val novelId = activeNovelId ?: return
            val chapterId = activeChapterId ?: return
            scope.launch {
                val chapters = chapterRepository.getChapters(novelId)
                val idx = chapters.indexOfFirst { it.id == chapterId }
                if (idx >= 0 && idx + 1 < chapters.size) {
                    playChapter(novelId, chapters[idx + 1].id)
                } else {
                    _state.update { it.copy(isPlaying = false) }
                }
            }
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun skipNextSegment() {
        playNextSegmentOrChapter()
    }

    fun skipPreviousSegment() {
        if (currentIndex > 0) {
            currentIndex--
            playCurrentSegment()
        }
    }

    fun stop() {
        playJob?.cancel()
        controller?.stop()
        protectedAudioIds.clear()
        _state.value = PlaybackUiState()
    }

    private fun saveAudioProgress(novelId: String, chapterId: String, audioSegmentId: String) {
        scope.launch(Dispatchers.IO) {
            val existing = chapterRepository.getReadingProgress(novelId)
            chapterRepository.saveReadingProgress(
                ReadingProgressEntity(
                    novelId = novelId,
                    lastChapterId = existing?.lastChapterId ?: chapterId,
                    lastVersionId = existing?.lastVersionId,
                    lastBlockId = existing?.lastBlockId,
                    lastBlockOrdinal = existing?.lastBlockOrdinal ?: 0,
                    scrollOffsetPx = existing?.scrollOffsetPx ?: 0,
                    audioChapterId = chapterId,
                    audioSegmentId = audioSegmentId,
                    audioPositionMs = 0L,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }
}
