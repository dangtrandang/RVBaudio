package com.rvbaudio.feature.webimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvbaudio.core.database.entity.SiteProfileEntity
import com.rvbaudio.data.repository.SiteProfileRepository
import com.rvbaudio.domain.model.ChapterRules
import com.rvbaudio.domain.model.FetchStrategy
import com.rvbaudio.domain.model.MetadataRules
import com.rvbaudio.domain.model.SiteProfileRules
import com.rvbaudio.domain.model.SiteProfileSourceType
import com.rvbaudio.domain.model.TocRules
import com.rvbaudio.domain.service.ImportCoordinator
import com.rvbaudio.domain.service.ImportNovelResult
import com.rvbaudio.domain.service.LlmSiteAnalyzer
import com.rvbaudio.domain.service.SiteAnalysisResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WebImportUiState(
    val urlInput: String = "",
    val forceWebView: Boolean = false,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val importedNovelId: String? = null,
    val siteProfiles: List<SiteProfileEntity> = emptyList(),
)

class WebImportViewModel(
    private val importCoordinator: ImportCoordinator,
    private val siteProfileRepository: SiteProfileRepository,
    private val llmSiteAnalyzer: LlmSiteAnalyzer,
) : ViewModel() {

    private val urlFlow = MutableStateFlow("")
    private val forceWebViewFlow = MutableStateFlow(false)
    private val importingFlow = MutableStateFlow(false)
    private val statusFlow = MutableStateFlow<String?>(null)
    private val importedNovelIdFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<WebImportUiState> = combine(
        combine(urlFlow, forceWebViewFlow, importingFlow) { u, w, i -> Triple(u, w, i) },
        combine(statusFlow, importedNovelIdFlow) { s, id -> s to id },
        siteProfileRepository.observeAll(),
    ) { (url, forceWv, importing), (status, novelId), profiles ->
        WebImportUiState(
            urlInput = url,
            forceWebView = forceWv,
            isImporting = importing,
            statusMessage = status,
            importedNovelId = novelId,
            siteProfiles = profiles,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WebImportUiState(),
    )

    fun onUrlChange(value: String) {
        urlFlow.value = value
    }

    fun onForceWebViewChange(value: Boolean) {
        forceWebViewFlow.value = value
    }

    fun importUrl() {
        val url = urlFlow.value.trim()
        if (url.isEmpty() || importingFlow.value) return
        viewModelScope.launch {
            importingFlow.value = true
            statusFlow.value = "Đang tải và phân tích trang..."
            when (val res = importCoordinator.importFromUrl(url, forceWebViewFlow.value)) {
                is ImportNovelResult.Success -> {
                    statusFlow.value = "Đã nhập \"${res.novelTitle}\" (+${res.addedChapterCount} chương)."
                    importedNovelIdFlow.value = res.novelId
                }
                is ImportNovelResult.Failure -> {
                    statusFlow.value = "Lỗi: ${res.reason}"
                }
            }
            importingFlow.value = false
        }
    }

    fun consumeImportedNovelId() {
        importedNovelIdFlow.value = null
    }

    fun parseRules(entity: SiteProfileEntity): SiteProfileRules? =
        siteProfileRepository.parseRules(entity)

    fun saveSiteProfile(
        domain: String,
        displayName: String,
        useWebViewOnly: Boolean,
        titleSelector: String?,
        authorSelector: String?,
        tocLinkSelector: String?,
        tocRegex: String?,
        contentSelector: String?,
    ) {
        if (domain.isBlank()) return
        viewModelScope.launch {
            val rules = SiteProfileRules(
                domain = domain.trim(),
                fetchStrategy = if (useWebViewOnly) FetchStrategy.WEBVIEW_ONLY else FetchStrategy.HTTP_FIRST,
                metadataRules = MetadataRules(
                    titleSelector = titleSelector?.trim()?.takeIf { it.isNotEmpty() },
                    authorSelector = authorSelector?.trim()?.takeIf { it.isNotEmpty() },
                ),
                tocRules = TocRules(
                    chapterLinkSelector = tocLinkSelector?.trim()?.takeIf { it.isNotEmpty() },
                    chapterUrlRegex = tocRegex?.trim()?.takeIf { it.isNotEmpty() },
                ),
                chapterRules = ChapterRules(
                    contentSelector = contentSelector?.trim()?.takeIf { it.isNotEmpty() },
                ),
            )
            siteProfileRepository.saveProfile(domain, displayName, rules)
            statusFlow.value = "Đã lưu Site Profile cho $domain."
        }
    }

    fun analyzeUrlWithAi() {
        val url = urlFlow.value.trim()
        if (url.isEmpty() || importingFlow.value) return
        viewModelScope.launch {
            importingFlow.value = true
            statusFlow.value = "Đang tải trang và phân tích cấu trúc bằng AI..."
            try {
                val snapshot = importCoordinator.fetchSnapshot(url, forceWebViewFlow.value)
                when (val res = llmSiteAnalyzer.analyzeAndValidate(snapshot)) {
                    is SiteAnalysisResult.Validated -> {
                        val existing = siteProfileRepository.getByDomain(res.rules.domain)
                        if (existing != null && existing.healthStatus == "HEALTHY") {
                            statusFlow.value = "AI đã xác thực (${res.previewTitle}, ${res.previewTocCount} chương) nhưng không tự ghi đè profile HEALTHY hiện có."
                        } else {
                            siteProfileRepository.saveProfile(
                                domain = res.rules.domain,
                                displayName = res.rules.domain,
                                rules = res.rules,
                                sourceType = SiteProfileSourceType.LLM_VERIFIED,
                            )
                            statusFlow.value = "Đã xác thực & lưu Site Profile AI cho ${res.rules.domain} (${res.previewTocCount} chương)."
                        }
                    }
                    is SiteAnalysisResult.Failure -> {
                        statusFlow.value = "Phân tích AI thất bại: ${res.reason}"
                    }
                }
            } catch (t: Throwable) {
                statusFlow.value = "Lỗi tải trang: ${t.message}"
            }
            importingFlow.value = false
        }
    }

    fun deleteSiteProfile(id: String) {
        viewModelScope.launch {
            siteProfileRepository.deleteProfile(id)
        }
    }

    class Factory(
        private val importCoordinator: ImportCoordinator,
        private val siteProfileRepository: SiteProfileRepository,
        private val llmSiteAnalyzer: LlmSiteAnalyzer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WebImportViewModel(importCoordinator, siteProfileRepository, llmSiteAnalyzer) as T
        }
    }
}
