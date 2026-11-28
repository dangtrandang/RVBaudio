package com.rvbaudio.feature.novel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.core.ai.AiResult
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.task.TaskQueueManager
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.model.TaskStatus
import com.rvbaudio.domain.model.TranslationStatus
import com.rvbaudio.domain.service.ImportCoordinator
import com.rvbaudio.domain.service.ImportNovelResult
import com.rvbaudio.domain.service.ParsedChapter
import com.rvbaudio.domain.service.TranslationManager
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
    val activeTask: BackgroundTaskEntity? = null,
    val isImporting: Boolean = false,
    val importProgressText: String? = null,
    val statusMessage: String? = null,
)

class NovelDetailViewModel(
    private val novelId: String,
    private val novelRepository: NovelRepository,
    private val chapterRepository: ChapterRepository,
    private val txtImporter: TxtImporter,
    private val importCoordinator: ImportCoordinator,
    private val taskQueueManager: TaskQueueManager,
    private val translationManager: TranslationManager,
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
        taskQueueManager.observeTasksForNovel(novelId),
        combine(importingFlow, importProgressFlow, messageFlow) { imp, prog, msg -> Triple(imp, prog, msg) },
    ) { novel, chapters, progress, tasks, (importing, importProg, msg) ->
        val activeTask = tasks.firstOrNull {
            it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED || it.status == TaskStatus.PAUSED
        }
        NovelDetailUiState(
            novel = novel,
            chapters = chapters,
            progress = progress,
            activeTask = activeTask,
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

    fun refreshTocFromWeb() {
        if (importingFlow.value) return
        viewModelScope.launch {
            importingFlow.value = true
            importProgressFlow.value = "Đang kiểm tra chương mới..."
            when (val res = importCoordinator.refreshNovelToc(novelId)) {
                is ImportNovelResult.Success -> {
                    messageFlow.value = if (res.addedChapterCount > 0) {
                        "Đã cập nhật thêm ${res.addedChapterCount} chương mới."
                    } else {
                        "Chưa có chương mới."
                    }
                }
                is ImportNovelResult.Failure -> {
                    messageFlow.value = "Cập nhật thất bại: ${res.reason}"
                }
            }
            importingFlow.value = false
            importProgressFlow.value = null
        }
    }

    fun downloadAllPendingChapters() {
        viewModelScope.launch {
            val pendingIds = uiState.value.chapters
                .filter { it.downloadStatus != DownloadStatus.DOWNLOADED && !it.sourceUrl.isNullOrBlank() }
                .map { it.id }
            if (pendingIds.isEmpty()) {
                messageFlow.value = "Tất cả chương có nguồn đã được tải."
            } else {
                taskQueueManager.enqueueDownloadChapters(novelId, pendingIds)
                messageFlow.value = "Đã xếp hàng tải ${pendingIds.size} chương."
            }
        }
    }

    fun downloadSingleChapter(chapterId: String) {
        viewModelScope.launch {
            taskQueueManager.enqueueDownloadChapters(novelId, listOf(chapterId))
        }
    }

    fun translateAllDownloadedChapters() {
        viewModelScope.launch {
            val ids = uiState.value.chapters
                .filter {
                    it.downloadStatus == DownloadStatus.DOWNLOADED &&
                        it.translationStatus != TranslationStatus.TRANSLATED
                }
                .map { it.id }
            if (ids.isEmpty()) {
                messageFlow.value = "Không có chương đã tải nào chưa dịch."
            } else {
                taskQueueManager.enqueueTranslateChapters(novelId, ids)
                messageFlow.value = "Đã xếp hàng dịch ${ids.size} chương."
            }
        }
    }

    fun translateNovelMetadata() {
        if (importingFlow.value) return
        viewModelScope.launch {
            importingFlow.value = true
            importProgressFlow.value = "Đang dịch tên & mô tả truyện..."
            when (val res = translationManager.translateNovelMetadata(novelId)) {
                is AiResult.Success -> {
                    messageFlow.value = "Đã dịch tên & mô tả truyện."
                    refreshNovel()
                }
                is AiResult.Error -> {
                    messageFlow.value = "Dịch metadata thất bại: ${res.message}"
                }
            }
            importingFlow.value = false
            importProgressFlow.value = null
        }
    }

    fun pauseActiveTask() {
        val taskId = uiState.value.activeTask?.id ?: return
        viewModelScope.launch { taskQueueManager.pauseTask(taskId) }
    }

    fun resumeActiveTask() {
        val taskId = uiState.value.activeTask?.id ?: return
        viewModelScope.launch { taskQueueManager.resumeTask(taskId) }
    }

    fun cancelActiveTask() {
        val taskId = uiState.value.activeTask?.id ?: return
        viewModelScope.launch { taskQueueManager.cancelTask(taskId) }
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
        private val importCoordinator: ImportCoordinator,
        private val taskQueueManager: TaskQueueManager,
        private val translationManager: TranslationManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NovelDetailViewModel(
                novelId = novelId,
                novelRepository = novelRepository,
                chapterRepository = chapterRepository,
                txtImporter = txtImporter,
                importCoordinator = importCoordinator,
                taskQueueManager = taskQueueManager,
                translationManager = translationManager,
            ) as T
        }
    }
}
