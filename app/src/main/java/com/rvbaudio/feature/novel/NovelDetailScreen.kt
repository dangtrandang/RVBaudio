package com.rvbaudio.feature.novel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.model.TaskStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.feature.library.NovelCoverThumbnail
import com.rvbaudio.feature.library.NovelEditorDialog
import com.rvbaudio.feature.library.readingStatusLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelDetailScreen(
    viewModel: NovelDetailViewModel,
    onBack: () -> Unit,
    onOpenChapter: (chapterId: String) -> Unit,
    onOpenMemory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showImportDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.novel?.let { it.titleTranslated ?: it.titleOriginal } ?: "Chi tiết truyện",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    if (state.novel != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Sửa thông tin")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        val novel = state.novel
        if (novel == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Không tìm thấy truyện.", style = MaterialTheme.typography.bodyMedium)
            }
            return@Scaffold
        }

        val targetChapterId = state.progress?.lastChapterId ?: state.chapters.firstOrNull()?.id

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    NovelCoverThumbnail(
                        coverFile = viewModel.resolveCoverFile(novel.coverPath),
                        title = novel.titleOriginal,
                        modifier = Modifier.size(92.dp, 128.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = novel.titleTranslated ?: novel.titleOriginal,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        novel.author?.let {
                            Text(
                                text = "Tác giả: $it",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${readingStatusLabel(novel.readingStatus)} • ${state.chapters.size} chương",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            novel.descriptionOriginal?.let { desc ->
                item {
                    Text(
                        text = novel.descriptionTranslated ?: desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        enabled = targetChapterId != null,
                        onClick = { targetChapterId?.let(onOpenChapter) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (state.progress?.lastChapterId != null) "Đọc tiếp" else "Bắt đầu đọc")
                    }
                    OutlinedButton(
                        enabled = !state.isImporting,
                        onClick = { showImportDialog = true },
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Nhập TXT")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = !state.isImporting,
                        onClick = viewModel::translateNovelMetadata,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Dịch mô tả")
                    }
                    OutlinedButton(
                        onClick = viewModel::translateAllDownloadedChapters,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Dịch tất cả")
                    }
                    OutlinedButton(
                        onClick = onOpenMemory,
                    ) {
                        Text("Memory")
                    }
                }
            }

            if (novel.sourceUrl != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            enabled = !state.isImporting,
                            onClick = viewModel::refreshTocFromWeb,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Cập nhật chương")
                        }
                        OutlinedButton(
                            onClick = viewModel::downloadAllPendingChapters,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Tải tất cả")
                        }
                    }
                }
            }

            state.activeTask?.let { task ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Tải chương: ${task.completedItems}/${task.totalItems} (${task.status})",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            val fraction = if (task.totalItems > 0) {
                                task.completedItems.toFloat() / task.totalItems.toFloat()
                            } else {
                                0f
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (task.status == TaskStatus.PAUSED) {
                                    TextButton(onClick = viewModel::resumeActiveTask) { Text("Tiếp tục") }
                                } else {
                                    TextButton(onClick = viewModel::pauseActiveTask) { Text("Tạm dừng") }
                                }
                                TextButton(onClick = viewModel::cancelActiveTask) { Text("Hủy") }
                            }
                        }
                    }
                }
            }

            if (state.isImporting) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        state.importProgressText?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                Text(
                    text = "Danh sách chương (${state.chapters.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (state.chapters.isEmpty()) {
                item {
                    Text(
                        text = "Chưa có chương nào. Bấm \"Nhập TXT\" để thêm chương.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.chapters, key = { it.id }) { chapter ->
                    val isCurrent = chapter.id == state.progress?.lastChapterId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChapter(chapter.id) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter.titleTranslated ?: chapter.titleOriginal,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append("Chương #${chapter.chapterOrder}")
                                    if (isCurrent) append(" • Đang đọc")
                                    if (chapter.downloadStatus != DownloadStatus.DOWNLOADED) {
                                        append(" • ${chapter.downloadStatus}")
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (chapter.downloadStatus != DownloadStatus.DOWNLOADED && !chapter.sourceUrl.isNullOrBlank()) {
                            TextButton(onClick = { viewModel.downloadSingleChapter(chapter.id) }) {
                                Text("Tải")
                            }
                        }
                        IconButton(onClick = { viewModel.deleteChapter(chapter.id) }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Xóa chương",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    if (showImportDialog) {
        TxtImportDialog(
            nextChapterNumber = state.chapters.size + 1,
            onPreview = viewModel::previewTxt,
            onDismiss = { showImportDialog = false },
            onConfirmImport = { raw, split, title ->
                showImportDialog = false
                viewModel.importTxt(raw, split, title)
            },
        )
    }

    if (showEditDialog && state.novel != null) {
        NovelEditorDialog(
            initialNovel = state.novel,
            onDismiss = { showEditDialog = false },
            onSave = { title, author, desc, status, coverBytes ->
                viewModel.updateNovel(title, author, desc, status, coverBytes)
                showEditDialog = false
            },
        )
    }
}
