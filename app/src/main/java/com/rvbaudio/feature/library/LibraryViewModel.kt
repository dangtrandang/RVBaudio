package com.rvbaudio.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.data.repository.NovelWithProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class LibrarySort(val label: String) {
    RECENTLY_UPDATED("Mới cập nhật"),
    RECENTLY_ADDED("Mới thêm"),
    TITLE_ASC("Tên A–Z"),
}

data class LibraryUiState(
    val query: String = "",
    val selectedStatus: String? = null,
    val sort: LibrarySort = LibrarySort.RECENTLY_UPDATED,
    val items: List<NovelWithProgress> = emptyList(),
)

class LibraryViewModel(
    private val novelRepository: NovelRepository,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val statusFlow = MutableStateFlow<String?>(null)
    private val sortFlow = MutableStateFlow(LibrarySort.RECENTLY_UPDATED)

    val uiState: StateFlow<LibraryUiState> = combine(
        novelRepository.observeNovelsWithProgress(),
        queryFlow,
        statusFlow,
        sortFlow,
    ) { allItems, query, statusFilter, sort ->
        val trimmedQuery = query.trim()
        val filtered = allItems.filter { item ->
            val matchesStatus = statusFilter == null || item.novel.readingStatus == statusFilter
            val matchesQuery = trimmedQuery.isEmpty() ||
                item.novel.titleOriginal.contains(trimmedQuery, ignoreCase = true) ||
                (item.novel.titleTranslated?.contains(trimmedQuery, ignoreCase = true) == true) ||
                (item.novel.author?.contains(trimmedQuery, ignoreCase = true) == true)
            matchesStatus && matchesQuery
        }
        val sorted = when (sort) {
            LibrarySort.RECENTLY_UPDATED -> filtered.sortedByDescending {
                maxOf(it.novel.updatedAt, it.progress?.updatedAt ?: 0L)
            }
            LibrarySort.RECENTLY_ADDED -> filtered.sortedByDescending { it.novel.createdAt }
            LibrarySort.TITLE_ASC -> filtered.sortedBy { it.novel.titleOriginal.lowercase() }
        }
        LibraryUiState(
            query = query,
            selectedStatus = statusFilter,
            sort = sort,
            items = sorted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun onQueryChange(value: String) {
        queryFlow.value = value
    }

    fun onStatusFilterChange(status: String?) {
        statusFlow.value = status
    }

    fun onSortChange(sort: LibrarySort) {
        sortFlow.value = sort
    }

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

    fun updateNovel(
        novelId: String,
        title: String,
        author: String?,
        description: String?,
        status: String,
        coverBytes: ByteArray?,
    ) {
        viewModelScope.launch {
            novelRepository.updateNovel(
                novelId = novelId,
                title = title,
                author = author,
                description = description,
                readingStatus = status,
                coverBytes = coverBytes,
            )
        }
    }

    fun deleteNovel(novelId: String) {
        viewModelScope.launch {
            novelRepository.deleteNovel(novelId)
        }
    }

    class Factory(private val novelRepository: NovelRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(novelRepository) as T
        }
    }
}
