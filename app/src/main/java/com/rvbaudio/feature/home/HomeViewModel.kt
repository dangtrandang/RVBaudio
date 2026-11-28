package com.rvbaudio.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.data.repository.NovelWithProgress
import com.rvbaudio.domain.model.ReadingStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class HomeUiState(
    val continueReading: List<NovelWithProgress> = emptyList(),
    val recentNovels: List<NovelWithProgress> = emptyList(),
)

class HomeViewModel(
    private val novelRepository: NovelRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = novelRepository.observeNovelsWithProgress()
        .map { items ->
            val continueList = items
                .filter { it.progress?.lastChapterId != null || it.novel.readingStatus == ReadingStatus.READING }
                .sortedByDescending { maxOf(it.progress?.updatedAt ?: 0L, it.novel.updatedAt) }
            val recentList = items.sortedByDescending { it.novel.createdAt }
            HomeUiState(
                continueReading = continueList,
                recentNovels = recentList,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(),
        )

    fun resolveCoverFile(coverPath: String?): File? = novelRepository.resolveCoverFile(coverPath)

    fun createNovel(
        title: String,
        author: String?,
        description: String?,
        status: String,
        coverBytes: ByteArray?,
    ) {
        viewModelScope.launch {
            novelRepository.createNovel(
                title = title,
                author = author,
                description = description,
                readingStatus = status,
                coverBytes = coverBytes,
            )
        }
    }

    class Factory(private val novelRepository: NovelRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(novelRepository) as T
        }
    }
}
