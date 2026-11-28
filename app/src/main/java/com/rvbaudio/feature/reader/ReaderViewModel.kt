package com.rvbaudio.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.storage.ReaderFontFamily
import com.rvbaudio.core.storage.ReaderPreferences
import com.rvbaudio.core.storage.ReaderSettings
import com.rvbaudio.core.storage.ReaderThemeMode
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.data.repository.ChapterContentResult
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.domain.model.ReadingStatus
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.VersionType
import com.rvbaudio.domain.service.ReadingPositionResolver
import com.rvbaudio.domain.service.ResolvedReadingPosition
import com.rvbaudio.domain.service.TranslateChapterResult
import com.rvbaudio.domain.service.TranslationManager
import com.rvbaudio.domain.service.VersionEditService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderUiState(
    val isLoading: Boolean = true,
    val isTranslating: Boolean = false,
    val novelTitle: String = "",
    val chapters: List<ChapterEntity> = emptyList(),
    val currentChapter: ChapterEntity? = null,
    val currentVersionId: String? = null,
    val currentVersionType: String = VersionType.ORIGINAL,
    val hasTranslation: Boolean = false,
    val blocks: List<TextBlock> = emptyList(),
    val initialPosition: ResolvedReadingPosition = ResolvedReadingPosition(0, 0),
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val hasPreviousChapter: Boolean = false,
    val hasNextChapter: Boolean = false,
)

class ReaderViewModel(
    private val novelId: String,
    initialChapterId: String,
    private val novelRepository: NovelRepository,
    private val chapterRepository: ChapterRepository,
    private val chapterVersionDao: ChapterVersionDao,
    private val readerPreferences: ReaderPreferences,
    private val positionResolver: ReadingPositionResolver,
    private val translationManager: TranslationManager,
    private val versionEditService: VersionEditService,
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

    fun loadChapter(chapterId: String, preferredVersionIdOverride: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val chapters = _uiState.value.chapters.ifEmpty { chapterRepository.getChapters(novelId) }
            val currentIndex = chapters.indexOfFirst { it.id == chapterId }
            val savedProgress = chapterRepository.getReadingProgress(novelId)

            val preferredVersionId = preferredVersionIdOverride ?: if (savedProgress?.lastChapterId == chapterId) {
                savedProgress.lastVersionId
            } else {
                null
            }

            val hasTrans = chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.TRANSLATION) != null ||
                chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.EDITED) != null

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
                            currentVersionType = result.version.versionType,
                            hasTranslation = hasTrans,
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
    fun clearStatusMessage() = _uiState.update { it.copy(statusMessage = null) }

    fun translateCurrentChapter() {
        val chapterId = _uiState.value.currentChapter?.id ?: return
        if (_uiState.value.isTranslating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslating = true, statusMessage = "Đang dịch chương...") }
            when (val res = translationManager.translateChapter(novelId, chapterId)) {
                is TranslateChapterResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isTranslating = false,
                            statusMessage = "Đã dịch xong (rev ${res.revision}).",
                        )
                    }
                    loadChapter(chapterId, preferredVersionIdOverride = res.versionId)
                }
                is TranslateChapterResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isTranslating = false,
                            statusMessage = "Dịch thất bại: ${res.reason}",
                        )
                    }
                }
            }
        }
    }

    fun toggleOriginalAndTranslation() {
        val state = _uiState.value
        val chapterId = state.currentChapter?.id ?: return
        viewModelScope.launch {
            val targetVersion = if (state.currentVersionType == VersionType.ORIGINAL) {
                chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.EDITED)
                    ?: chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.TRANSLATION)
            } else {
                chapterVersionDao.getCurrentReadyByType(chapterId, VersionType.ORIGINAL)
            }
            if (targetVersion != null) {
                loadChapter(chapterId, preferredVersionIdOverride = targetVersion.id)
            } else {
                _uiState.update { it.copy(statusMessage = "Chưa có phiên bản đối chiếu.") }
            }
        }
    }

    fun applyBlockEdit(transform: (List<TextBlock>) -> List<TextBlock>) {
        val state = _uiState.value
        val chapterId = state.currentChapter?.id ?: return
        val fromVersionId = state.currentVersionId ?: return
        val updatedBlocks = transform(state.blocks)
        if (updatedBlocks.isEmpty()) return

        viewModelScope.launch {
            when (
                val res = versionEditService.saveEditedSnapshot(
                    novelId = novelId,
                    chapterId = chapterId,
                    fromVersionId = fromVersionId,
                    updatedBlocks = updatedBlocks,
                )
            ) {
                is SaveVersionResult.Success -> {
                    _uiState.update { it.copy(statusMessage = "Đã lưu bản chỉnh sửa (EDITED).") }
                    loadChapter(chapterId, preferredVersionIdOverride = res.version.id)
                }
                is SaveVersionResult.Rejected -> {
                    _uiState.update { it.copy(statusMessage = res.reason) }
                }
                is SaveVersionResult.StorageError -> {
                    _uiState.update { it.copy(statusMessage = "Lỗi lưu file: ${res.reason}") }
                }
            }
        }
    }

    fun editBlockText(blockId: String, newText: String) =
        applyBlockEdit { versionEditService.editBlock(it, blockId, newText) }

    fun splitBlockText(blockId: String, first: String, second: String) =
        applyBlockEdit { versionEditService.splitBlock(it, blockId, first, second) }

    fun mergeBlockWithNext(blockId: String) =
        applyBlockEdit { versionEditService.mergeWithNext(it, blockId) }

    fun deleteBlockItem(blockId: String) =
        applyBlockEdit { versionEditService.deleteBlock(it, blockId) }

    class Factory(
        private val novelId: String,
        private val initialChapterId: String,
        private val novelRepository: NovelRepository,
        private val chapterRepository: ChapterRepository,
        private val chapterVersionDao: ChapterVersionDao,
        private val readerPreferences: ReaderPreferences,
        private val positionResolver: ReadingPositionResolver,
        private val translationManager: TranslationManager,
        private val versionEditService: VersionEditService,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(
                novelId = novelId,
                initialChapterId = initialChapterId,
                novelRepository = novelRepository,
                chapterRepository = chapterRepository,
                chapterVersionDao = chapterVersionDao,
                readerPreferences = readerPreferences,
                positionResolver = positionResolver,
                translationManager = translationManager,
                versionEditService = versionEditService,
            ) as T
        }
    }
}
