package com.rvbaudio.feature.novel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.domain.service.ParsedChapter
import com.rvbaudio.domain.service.TxtImporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class NovelDetailUiState(
    val novel: NovelEntity? = null,
    val chapters: List<ChapterEntity> = emptyList(),
    val progress: ReadingProgressEntity? = null,
    val isImporting: Boolean = false,
    val importProgressText: String? = null,
    val statusMessage: String? = null,
)

class NovelDetailViewModel(
    private val novelId: String,
    private val novelRepository: NovelRepository,
    private val chapterRepository: ChapterRepository,
    private val txtImporter: TxtImporter,
) : ViewModel() {

    private val novelFlow = MutableStateFlow<NovelEntity?>(null)
    private val importingFlow = MutableStateFlow(false)
    private val importProgressFlow = MutableStateFlow<String?>(null)
    private val messageFlow = MutableStateFlow<String?>(null)

    init {
        refreshNovel()
    }

    val uiState: StateFlow<NovelDetailUiState> = combine(
        novelFlow,
        chapterRepository.observeChapters(novelId),
        chapterRepository.observeReadingProgress(novelId),
        importingFlow,
        combine(importProgressFlow, messageFlow) { p, m -> p to m },
    ) { novel, chapters, progress, importing, (importProg, msg) ->
        NovelDetailUiState(
            novel = novel,
            chapters = chapters,
            progress = progress,
            isImporting = importing,
            importProgressText = importProg,
            statusMessage = msg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NovelDetailUiState(),
    )

    fun refreshNovel() {
        viewModelScope.launch {
            novelFlow.value = novelRepository.getNovelById(novelId)
        }
    }

    fun resolveCoverFile(coverPath: String?): File? = novelRepository.resolveCoverFile(coverPath)

    fun previewTxt(rawText: String, splitMultiple: Boolean, fallbackTitle: String): List<ParsedChapter> =
        txtImporter.parse(rawText, splitMultiple, fallbackTitle)

    fun importTxt(rawText: String, splitMultiple: Boolean, fallbackTitle: String) {
        if (importingFlow.value) return
        viewModelScope.launch {
            importingFlow.value = true
            messageFlow.value = null
            val parsed = txtImporter.parse(rawText, splitMultiple, fallbackTitle)
            if (parsed.isEmpty()) {
                importingFlow.value = false
                importProgressFlow.value = null
                messageFlow.value = "Không có nội dung văn bản hợp lệ để nhập."
                return@launch
            }
            val report = chapterRepository.importChapters(
                novelId = novelId,
                parsedChapters = parsed,
                onProgress = { done, total ->
                    importProgressFlow.value = "Đang nhập $done / $total chương..."
                },
            )
            importingFlow.value = false
            importProgressFlow.value = null
            messageFlow.value = if (report.failedCount == 0) {
                "Đã nhập thành công ${report.importedCount} chương."
            } else {
                "Đã nhập ${report.importedCount} chương, lỗi ${report.failedCount}: ${report.lastError.orEmpty()}"
            }
            refreshNovel()
        }
    }

    fun updateNovel(
        title: String,
        author: String?,
        description: String?,
        status: String,
        coverBytes: ByteArray?,
    ) {
        viewModelScope.launch {
            novelRepository.updateNovel(novelId, title, author, description, status, coverBytes)
            refreshNovel()
        }
    }

    fun deleteChapter(chapterId: String) {
        viewModelScope.launch {
            chapterRepository.deleteChapter(chapterId)
        }
    }

    fun clearMessage() {
        messageFlow.value = null
    }

    class Factory(
        private val novelId: String,
        private val novelRepository: NovelRepository,
        private val chapterRepository: ChapterRepository,
        private val txtImporter: TxtImporter,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NovelDetailViewModel(novelId, novelRepository, chapterRepository, txtImporter) as T
        }
    }
}
