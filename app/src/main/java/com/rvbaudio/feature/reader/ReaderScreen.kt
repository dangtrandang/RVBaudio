package com.rvbaudio.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.core.storage.ReaderFontFamily
import com.rvbaudio.core.storage.ReaderThemeMode
import com.rvbaudio.domain.model.TextBlock
import com.rvbaudio.domain.model.VersionType
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class, ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    activeAudioBlockId: String? = null,
    onPlayAudiobook: (novelId: String, chapterId: String) -> Unit = { _, _ -> },
    onOpenSpeechScript: (chapterId: String) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.readerSettings.collectAsStateWithLifecycle()

    var showControls by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showChapterPicker by remember { mutableStateOf(false) }
    var editingBlock by remember { mutableStateOf<TextBlock?>(null) }

    val listState = rememberLazyListState()

    val (bgColor, textColor) = when (settings.themeMode) {
        ReaderThemeMode.LIGHT -> Color(0xFFFFFFFF) to Color(0xFF1A1C1A)
        ReaderThemeMode.SEPIA -> Color(0xFFF6EFE2) to Color(0xFF33291E)
        ReaderThemeMode.DARK -> Color(0xFF121412) to Color(0xFFD9DDD8)
    }

    val fontFamily = when (settings.fontFamily) {
        ReaderFontFamily.SANS -> FontFamily.SansSerif
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }

    // Restore exact/fallback position whenever a new chapter version finishes loading
    LaunchedEffect(state.currentChapter?.id, state.currentVersionId, state.blocks.size) {
        if (!state.isLoading && state.blocks.isNotEmpty()) {
            // Item 0 in LazyColumn is the chapter title header; blocks start at index 1
            val targetLazyIndex = (state.initialPosition.blockIndex + 1)
                .coerceIn(0, state.blocks.size)
            listState.scrollToItem(
                index = if (state.initialPosition.blockIndex == 0 && state.initialPosition.scrollOffsetPx == 0) 0 else targetLazyIndex,
                scrollOffset = state.initialPosition.scrollOffsetPx,
            )
        }
    }

    // Auto-scroll to highlighted TTS segment block
    LaunchedEffect(activeAudioBlockId, state.blocks) {
        if (!activeAudioBlockId.isNullOrBlank() && state.blocks.isNotEmpty()) {
            val blockIdx = state.blocks.indexOfFirst { it.blockId == activeAudioBlockId }
            if (blockIdx >= 0) {
                listState.animateScrollToItem(blockIdx + 1)
            }
        }
    }

    // Debounced auto-save while scrolling
    LaunchedEffect(listState, state.currentChapter?.id, state.currentVersionId) {
        snapshotFlow {
            val blockIndex = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
            blockIndex to listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .debounce(400)
            .collect { (blockIdx, offsetPx) ->
                if (!state.isLoading && state.blocks.isNotEmpty()) {
                    viewModel.onScrollPositionChanged(blockIdx, offsetPx)
                }
            }
    }

    // Save immediately when leaving Reader
    DisposableEffect(state.currentChapter?.id, state.currentVersionId) {
        onDispose {
            if (state.blocks.isNotEmpty()) {
                val blockIdx = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                viewModel.onScrollPositionChanged(blockIdx, listState.firstVisibleItemScrollOffset)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        color = textColor,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    TextButton(onClick = onBack, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Quay lại")
                    }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                        ) { showControls = !showControls },
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 84.dp,
                        bottom = 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                ) {
                    item(key = "chapter_header") {
                        Text(
                            text = state.currentChapter?.let { it.titleTranslated ?: it.titleOriginal }.orEmpty(),
                            color = textColor,
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = (settings.fontSizeSp + 4f).sp,
                            lineHeight = ((settings.fontSizeSp + 4f) * 1.35f).sp,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    items(state.blocks, key = { it.blockId }) { block ->
                        val isHighlighted = block.blockId == activeAudioBlockId
                        Text(
                            text = block.text,
                            color = textColor,
                            fontFamily = fontFamily,
                            fontSize = settings.fontSizeSp.sp,
                            lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isHighlighted) {
                                        Modifier
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    } else {
                                        Modifier
                                    },
                                )
                                .combinedClickable(
                                    onClick = { showControls = !showControls },
                                    onLongClick = { editingBlock = block },
                                ),
                        )
                    }

                    item(key = "chapter_footer_nav") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(
                                enabled = state.hasPreviousChapter,
                                onClick = viewModel::openPreviousChapter,
                            ) {
                                Text("← Chương trước")
                            }
                            TextButton(
                                enabled = state.hasNextChapter,
                                onClick = viewModel::openNextChapter,
                            ) {
                                Text("Chương sau →")
                            }
                        }
                    }
                }
            }
        }

        // Top overlay bar
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                title = {
                    Column {
                        Text(
                            text = state.currentChapter?.let { it.titleTranslated ?: it.titleOriginal }
                                ?: state.novelTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (state.novelTitle.isNotEmpty()) {
                            Text(
                                text = state.novelTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    if (state.hasTranslation) {
                        TextButton(onClick = viewModel::toggleOriginalAndTranslation) {
                            Text(if (state.currentVersionType == VersionType.ORIGINAL) "Bản dịch" else "Bản gốc")
                        }
                    }
                    TextButton(
                        enabled = !state.isTranslating,
                        onClick = viewModel::translateCurrentChapter,
                    ) {
                        Text(if (state.isTranslating) "Đang dịch..." else if (state.hasTranslation) "Dịch lại" else "Dịch")
                    }
                },
            )
        }

        // Bottom overlay bar
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        enabled = state.hasPreviousChapter,
                        onClick = viewModel::openPreviousChapter,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Chương trước")
                    }
                    IconButton(onClick = { showChapterPicker = true }) {
                        Icon(Icons.AutoMirrored.Outlined.List, contentDescription = "Mục lục")
                    }
                    TextButton(
                        enabled = state.currentChapter != null && state.blocks.isNotEmpty(),
                        onClick = {
                            val ch = state.currentChapter ?: return@TextButton
                            onPlayAudiobook(ch.novelId, ch.id)
                        },
                    ) {
                        Text("Nghe")
                    }
                    TextButton(
                        enabled = state.currentChapter != null && state.blocks.isNotEmpty(),
                        onClick = {
                            val ch = state.currentChapter ?: return@TextButton
                            onOpenSpeechScript(ch.id)
                        },
                    ) {
                        Text("Kịch bản")
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Cài đặt đọc")
                    }
                    IconButton(
                        enabled = state.hasNextChapter,
                        onClick = viewModel::openNextChapter,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Chương sau")
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            settings = settings,
            onDismiss = { showSettingsSheet = false },
            onFontSizeChange = viewModel::updateFontSize,
            onLineHeightChange = viewModel::updateLineHeight,
            onThemeChange = viewModel::updateThemeMode,
            onFontFamilyChange = viewModel::updateFontFamily,
        )
    }

    if (showChapterPicker) {
        ModalBottomSheet(onDismissRequest = { showChapterPicker = false }) {
            Text(
                text = "Danh sách chương (${state.chapters.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(state.chapters, key = { it.id }) { chapter ->
                    val isCurrent = chapter.id == state.currentChapter?.id
                    Text(
                        text = "${chapter.chapterOrder}. ${chapter.titleTranslated ?: chapter.titleOriginal}",
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showChapterPicker = false
                                if (!isCurrent) viewModel.loadChapter(chapter.id)
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    editingBlock?.let { block ->
        val idx = state.blocks.indexOfFirst { it.blockId == block.blockId }
        BlockEditDialog(
            block = block,
            canMergeNext = idx in 0 until state.blocks.lastIndex,
            onDismiss = { editingBlock = null },
            onSaveEdit = { newText ->
                editingBlock = null
                viewModel.editBlockText(block.blockId, newText)
            },
            onSplit = { first, second ->
                editingBlock = null
                viewModel.splitBlockText(block.blockId, first, second)
            },
            onMergeNext = {
                editingBlock = null
                viewModel.mergeBlockWithNext(block.blockId)
            },
            onDelete = {
                editingBlock = null
                viewModel.deleteBlockItem(block.blockId)
            },
        )
    }
}
