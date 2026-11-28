package com.rvbaudio.feature.home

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.data.repository.NovelWithProgress
import com.rvbaudio.feature.library.NovelCoverThumbnail
import com.rvbaudio.feature.library.NovelEditorDialog
import com.rvbaudio.feature.library.readingStatusLabel

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenNovel: (String) -> Unit,
    onContinueReading: (novelId: String, chapterId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Thêm truyện")
            }
        },
    ) { innerPadding ->
        if (state.recentNovels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "RVBaudio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Chưa có truyện nào trong thư viện.\nBấm nút + để thêm truyện đầu tiên.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.continueReading.isNotEmpty()) {
                    item {
                        Text(
                            text = "Đang đọc",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(state.continueReading, key = { "continue_${it.novel.id}" }) { item ->
                        HomeNovelCard(
                            item = item,
                            coverFile = viewModel.resolveCoverFile(item.novel.coverPath),
                            showContinueButton = item.progress?.lastChapterId != null,
                            onClick = { onOpenNovel(item.novel.id) },
                            onContinue = {
                                item.progress?.lastChapterId?.let { chapterId ->
                                    onContinueReading(item.novel.id, chapterId)
                                }
                            },
                        )
                    }
                }

                item {
                    Text(
                        text = "Đã thêm gần đây",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(state.recentNovels, key = { "recent_${it.novel.id}" }) { item ->
                    HomeNovelCard(
                        item = item,
                        coverFile = viewModel.resolveCoverFile(item.novel.coverPath),
                        showContinueButton = false,
                        onClick = { onOpenNovel(item.novel.id) },
                        onContinue = {},
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        NovelEditorDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, author, description, status, coverBytes ->
                viewModel.createNovel(title, author, description, status, coverBytes)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun HomeNovelCard(
    item: NovelWithProgress,
    coverFile: java.io.File?,
    showContinueButton: Boolean,
    onClick: () -> Unit,
    onContinue: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NovelCoverThumbnail(
                coverFile = coverFile,
                title = item.novel.titleOriginal,
                modifier = Modifier.size(52.dp, 72.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.novel.titleTranslated ?: item.novel.titleOriginal,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${readingStatusLabel(item.novel.readingStatus)} • ${item.chapterCount} chương",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showContinueButton) {
                FilledTonalButton(onClick = onContinue) {
                    Text("Đọc tiếp")
                }
            }
        }
    }
}
