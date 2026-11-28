package com.rvbaudio.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.storage.ReaderFontFamily
import com.rvbaudio.core.storage.ReaderPreferences
import com.rvbaudio.core.storage.ReaderSettings
import com.rvbaudio.core.storage.ReaderThemeMode
import com.rvbaudio.data.repository.ChapterContentResult
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.domain.model.ReadingStatus
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.service.ReadingPositionResolver
import com.rvbaudio.domain.service.ResolvedReadingPosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderUiState(
    val isLoading: Boolean = true,
    val novelTitle: String = "",
    val chapters: List<ChapterEntity> = emptyList(),
    val currentChapter: ChapterEntity? = null,
    val currentVersionId: String? = null,
    val blocks: List<TextBlock> = emptyList(),
    val initialPosition: ResolvedReadingPosition = ResolvedReadingPosition(0, 0),
    val errorMessage: String? = null,
    val hasPreviousChapter: Boolean = false,
    val hasNextChapter: Boolean = false,
)

class ReaderViewModel(
    private val novelId: String,
    initialChapterId: String,
    private val novelRepository: NovelRepository,
    private val chapterRepository: ChapterRepository,
    private val readerPreferences: ReaderPreferences,
    private val positionResolver: ReadingPositionResolver,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    val readerSettings: StateFlow<ReaderSettings> = readerPreferences.settings

    init {
        viewModelScope.launch {
            val novel = novelRepository.getNovelById(novelId)
            val chapters = chapterRepository.getChapters(novelId)
            _uiState.update {
                it.copy(
                    novelTitle = novel?.let { n -> n.titleTranslated ?: n.titleOriginal }.orEmpty(),
                    chapters = chapters,
                )
            }
            if (novel != null && novel.readingStatus == ReadingStatus.PLAN_TO_READ) {
                novelRepository.updateReadingStatus(novelId, ReadingStatus.READING)
            }
            loadChapter(initialChapterId)
        }
    }

    fun loadChapter(chapterId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val chapters = _uiState.value.chapters.ifEmpty { chapterRepository.getChapters(novelId) }
            val currentIndex = chapters.indexOfFirst { it.id == chapterId }
            val savedProgress = chapterRepository.getReadingProgress(novelId)

            val preferredVersionId = if (savedProgress?.lastChapterId == chapterId) {
                savedProgress.lastVersionId
            } else {
                null
            }

            when (val result = chapterRepository.loadChapterContent(chapterId, preferredVersionId)) {
                is ChapterContentResult.Ready -> {
                    val resolved = positionResolver.resolve(
                        savedChapterId = savedProgress?.lastChapterId,
                        savedVersionId = savedProgress?.lastVersionId,
                        savedBlockId = savedProgress?.lastBlockId,
                        savedBlockOrdinal = savedProgress?.lastBlockOrdinal ?: 0,
                        savedScrollOffsetPx = savedProgress?.scrollOffsetPx ?: 0,
                        targetChapterId = result.chapter.id,
                        targetVersionId = result.version.id,
                        targetBlocks = result.blocks,
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            chapters = chapters,
                            currentChapter = result.chapter,
                            currentVersionId = result.version.id,
                            blocks = result.blocks,
                            initialPosition = resolved,
                            errorMessage = null,
                            hasPreviousChapter = currentIndex > 0,
                            hasNextChapter = currentIndex >= 0 && currentIndex < chapters.lastIndex,
                        )
                    }
                    // Immediately record chapter visit
                    val firstBlock = result.blocks.getOrNull(resolved.blockIndex)
                    persistProgress(
                        chapterId = result.chapter.id,
                        versionId = result.version.id,
                        blockId = firstBlock?.blockId,
                        blockOrdinal = firstBlock?.ordinal ?: 0,
                        scrollOffsetPx = resolved.scrollOffsetPx,
                    )
                }
                is ChapterContentResult.MissingContent -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            chapters = chapters,
                            currentChapter = result.chapter,
                            blocks = emptyList(),
                            errorMessage = result.reason,
                            hasPreviousChapter = currentIndex > 0,
                            hasNextChapter = currentIndex >= 0 && currentIndex < chapters.lastIndex,
                        )
                    }
                }
                is ChapterContentResult.CorruptedContent -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            chapters = chapters,
                            currentChapter = result.chapter,
                            blocks = emptyList(),
                            errorMessage = result.reason,
                            hasPreviousChapter = currentIndex > 0,
                            hasNextChapter = currentIndex >= 0 && currentIndex < chapters.lastIndex,
                        )
                    }
                }
                ChapterContentResult.ChapterNotFound -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            blocks = emptyList(),
                            errorMessage = "Không tìm thấy chương này.",
                        )
                    }
                }
            }
        }
    }

    fun openPreviousChapter() {
        val state = _uiState.value
        val currentIdx = state.chapters.indexOfFirst { it.id == state.currentChapter?.id }
        if (currentIdx > 0) {
            loadChapter(state.chapters[currentIdx - 1].id)
        }
    }

    fun openNextChapter() {
        val state = _uiState.value
        val currentIdx = state.chapters.indexOfFirst { it.id == state.currentChapter?.id }
        if (currentIdx >= 0 && currentIdx < state.chapters.lastIndex) {
            loadChapter(state.chapters[currentIdx + 1].id)
        }
    }

    fun onScrollPositionChanged(firstVisibleIndex: Int, scrollOffsetPx: Int) {
        val state = _uiState.value
        val chapterId = state.currentChapter?.id ?: return
        val versionId = state.currentVersionId ?: return
        val block = state.blocks.getOrNull(firstVisibleIndex) ?: return
        viewModelScope.launch {
            persistProgress(
                chapterId = chapterId,
                versionId = versionId,
                blockId = block.blockId,
                blockOrdinal = block.ordinal,
                scrollOffsetPx = scrollOffsetPx.coerceAtLeast(0),
            )
        }
    }

    private suspend fun persistProgress(
        chapterId: String,
        versionId: String,
        blockId: String?,
        blockOrdinal: Int,
        scrollOffsetPx: Int,
    ) {
        val existing = chapterRepository.getReadingProgress(novelId)
        chapterRepository.saveReadingProgress(
            ReadingProgressEntity(
                novelId = novelId,
                lastChapterId = chapterId,
                lastVersionId = versionId,
                lastBlockId = blockId,
                lastBlockOrdinal = blockOrdinal,
                scrollOffsetPx = scrollOffsetPx,
                audioChapterId = existing?.audioChapterId,
                audioSegmentId = existing?.audioSegmentId,
                audioPositionMs = existing?.audioPositionMs ?: 0L,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun updateFontSize(sp: Float) = readerPreferences.update { it.copy(fontSizeSp = sp) }
    fun updateLineHeight(mult: Float) = readerPreferences.update { it.copy(lineHeightMultiplier = mult) }
    fun updateThemeMode(mode: ReaderThemeMode) = readerPreferences.update { it.copy(themeMode = mode) }
    fun updateFontFamily(family: ReaderFontFamily) = readerPreferences.update { it.copy(fontFamily = family) }

    class Factory(
        private val novelId: String,
        private val initialChapterId: String,
        private val novelRepository: NovelRepository,
        private val chapterRepository: ChapterRepository,
        private val readerPreferences: ReaderPreferences,
        private val positionResolver: ReadingPositionResolver,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                novelId = novelId,
                initialChapterId = initialChapterId,
                novelRepository = novelRepository,
                chapterRepository = chapterRepository,
                readerPreferences = readerPreferences,
                positionResolver = positionResolver,
            ) as T
        }
    }
}
