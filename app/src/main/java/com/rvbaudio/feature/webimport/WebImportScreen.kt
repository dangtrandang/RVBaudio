package com.rvbaudio.feature.webimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.core.database.entity.SiteProfileEntity
import com.rvbaudio.domain.model.FetchStrategy
import com.rvbaudio.domain.model.SiteProfileRules

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebImportScreen(
    viewModel: WebImportViewModel,
    onBack: () -> Unit,
    onOpenBrowser: (initialUrl: String) -> Unit,
    onNovelImported: (novelId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showProfileDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<Pair<SiteProfileEntity, SiteProfileRules?>?>(null) }

    LaunchedEffect(state.importedNovelId) {
        state.importedNovelId?.let { id ->
            viewModel.consumeImportedNovelId()
            onNovelImported(id)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Nhập truyện từ Web") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.urlInput,
                    onValueChange = viewModel::onUrlChange,
                    label = { Text("URL trang truyện hoặc chương") },
                    placeholder = { Text("https://example-novel.com/truyen/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.forceWebView,
                        onCheckedChange = viewModel::onForceWebViewChange,
                    )
                    Text(
                        text = "Dùng WebView (cho trang cần JavaScript)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        enabled = !state.isImporting && state.urlInput.isNotBlank(),
                        onClick = viewModel::importUrl,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Nhập từ URL")
                    }
                    OutlinedButton(
                        enabled = !state.isImporting && state.urlInput.isNotBlank(),
                        onClick = viewModel::analyzeUrlWithAi,
                    ) {
                        Text("AI phân tích")
                    }
                    OutlinedButton(
                        onClick = { onOpenBrowser(state.urlInput.trim()) },
                    ) {
                        Text("Trình duyệt")
                    }
                }
            }

            if (state.isImporting) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            state.statusMessage?.let { msg ->
                item {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Site Profiles (${state.siteProfiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(onClick = {
                        editingProfile = null
                        showProfileDialog = true
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Text("Thêm Profile")
                    }
                }
            }

            if (state.siteProfiles.isEmpty()) {
                item {
                    Text(
                        text = "Chưa có Site Profile nào. Khi không có profile, hệ thống dùng bộ trích xuất Readability mặc định.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.siteProfiles, key = { it.id }) { profile ->
                    Card(
                        onClick = {
                            editingProfile = profile to viewModel.parseRules(profile)
                            showProfileDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${profile.domain} • ${profile.healthStatus} (v${profile.version})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.deleteSiteProfile(profile.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Xóa profile")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        val initialEntity = editingProfile?.first
        val initialRules = editingProfile?.second
        SiteProfileEditorDialog(
            initialDomain = initialEntity?.domain.orEmpty(),
            initialName = initialEntity?.displayName.orEmpty(),
            initialRules = initialRules,
            onDismiss = { showProfileDialog = false },
            onSave = { domain, name, webViewOnly, titleSel, authorSel, tocSel, tocRegex, contentSel ->
                viewModel.saveSiteProfile(
                    domain = domain,
                    displayName = name,
                    useWebViewOnly = webViewOnly,
                    titleSelector = titleSel,
                    authorSelector = authorSel,
                    tocLinkSelector = tocSel,
                    tocRegex = tocRegex,
                    contentSelector = contentSel,
                )
                showProfileDialog = false
            },
        )
    }
}

@Composable
private fun SiteProfileEditorDialog(
    initialDomain: String,
    initialName: String,
    initialRules: SiteProfileRules?,
    onDismiss: () -> Unit,
    onSave: (
        domain: String,
        displayName: String,
        useWebViewOnly: Boolean,
        titleSelector: String?,
        authorSelector: String?,
        tocLinkSelector: String?,
        tocRegex: String?,
        contentSelector: String?,
    ) -> Unit,
) {
    var domain by remember { mutableStateOf(initialDomain) }
    var displayName by remember { mutableStateOf(initialName) }
    var webViewOnly by remember { mutableStateOf(initialRules?.fetchStrategy == FetchStrategy.WEBVIEW_ONLY) }
    var titleSel by remember { mutableStateOf(initialRules?.metadataRules?.titleSelector.orEmpty()) }
    var authorSel by remember { mutableStateOf(initialRules?.metadataRules?.authorSelector.orEmpty()) }
    var tocSel by remember { mutableStateOf(initialRules?.tocRules?.chapterLinkSelector.orEmpty()) }
    var tocRegex by remember { mutableStateOf(initialRules?.tocRules?.chapterUrlRegex.orEmpty()) }
    var contentSel by remember { mutableStateOf(initialRules?.chapterRules?.contentSelector.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialDomain.isEmpty()) "Thêm Site Profile" else "Sửa Site Profile") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Domain * (VD: example.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Tên hiển thị") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = webViewOnly, onCheckedChange = { webViewOnly = it })
                    Text("Luôn dùng WebView", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = titleSel,
                    onValueChange = { titleSel = it },
                    label = { Text("Title CSS selector") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = authorSel,
                    onValueChange = { authorSel = it },
                    label = { Text("Author CSS selector") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tocSel,
                    onValueChange = { tocSel = it },
                    label = { Text("TOC link CSS selector") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tocRegex,
                    onValueChange = { tocRegex = it },
                    label = { Text("TOC URL regex (tùy chọn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = contentSel,
                    onValueChange = { contentSel = it },
                    label = { Text("Chapter content CSS selector") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = domain.isNotBlank(),
                onClick = {
                    onSave(domain, displayName, webViewOnly, titleSel, authorSel, tocSel, tocRegex, contentSel)
                },
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}
