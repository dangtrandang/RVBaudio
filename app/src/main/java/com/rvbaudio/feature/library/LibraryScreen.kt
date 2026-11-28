package com.rvbaudio.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.data.repository.NovelWithProgress

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenNovel: (String) -> Unit,
    onOpenWebImport: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingNovel by remember { mutableStateOf<NovelEntity?>(null) }
    var deletingNovel by remember { mutableStateOf<NovelEntity?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = "Thêm truyện")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Thư viện",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onOpenWebImport) {
                        Text("Nhập Web")
                    }
                    Box {
                        TextButton(onClick = { sortMenuExpanded = true }) {
                            Text(state.sort.label)
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                        ) {
                            LibrarySort.entries.forEach { sortOption ->
                                DropdownMenuItem(
                                    text = { Text(sortOption.label) },
                                    onClick = {
                                        viewModel.onSortChange(sortOption)
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text("Tìm tên truyện hoặc tác giả...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.selectedStatus == null,
                    onClick = { viewModel.onStatusFilterChange(null) },
                    label = { Text("Tất cả") },
                )
                allReadingStatuses.forEach { status ->
                    FilterChip(
                        selected = state.selectedStatus == status,
                        onClick = {
                            viewModel.onStatusFilterChange(
                                if (state.selectedStatus == status) null else status,
                            )
                        },
                        label = { Text(readingStatusLabel(status)) },
                    )
                }
            }

            if (state.items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.query.isBlank() && state.selectedStatus == null) {
                            "Chưa có truyện nào. Bấm + để thêm truyện."
                        } else {
                            "Không tìm thấy truyện phù hợp."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 84.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.items, key = { it.novel.id }) { item ->
                        NovelLibraryCard(
                            item = item,
                            coverFile = viewModel.resolveCoverFile(item.novel.coverPath),
                            onClick = { onOpenNovel(item.novel.id) },
                            onEdit = { editingNovel = item.novel },
                            onDelete = { deletingNovel = item.novel },
                        )
                    }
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

    editingNovel?.let { target ->
        NovelEditorDialog(
            initialNovel = target,
            onDismiss = { editingNovel = null },
            onSave = { title, author, description, status, coverBytes ->
                viewModel.updateNovel(target.id, title, author, description, status, coverBytes)
                editingNovel = null
            },
        )
    }

    deletingNovel?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingNovel = null },
            title = { Text("Xóa truyện?") },
            text = { Text("Bạn có chắc muốn xóa \"${target.titleOriginal}\" khỏi thư viện?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteNovel(target.id)
                        deletingNovel = null
                    },
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingNovel = null }) {
                    Text("Hủy")
                }
            },
        )
    }
}

@Composable
private fun NovelLibraryCard(
    item: NovelWithProgress,
    coverFile: java.io.File?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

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
                modifier = Modifier.size(56.dp, 76.dp),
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
                item.novel.author?.let { author ->
                    Text(
                        text = author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${readingStatusLabel(item.novel.readingStatus)} • ${item.chapterCount} chương",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Tùy chọn")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Sửa thông tin") },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Xóa") },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
