package com.rvbaudio.feature.speech

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import com.rvbaudio.core.database.entity.SpeechSegmentStatus
import com.rvbaudio.core.database.entity.SpeechSegmentType
import com.rvbaudio.domain.service.SpeakingStyle
import com.rvbaudio.domain.service.SpeechScriptManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechScriptScreen(
    chapterId: String,
    speechDao: SpeechDao,
    speechScriptManager: SpeechScriptManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val script by speechDao.observeLatestScriptForChapter(chapterId).collectAsStateWithLifecycle(null)
    val segments by remember(script?.id) {
        script?.id?.let { speechDao.observeSegmentsByScript(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())

    var isGenerating by remember { mutableStateOf(false) }
    var editingSegment by remember { mutableStateOf<SpeechSegmentEntity?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(chapterId) {
        if (speechDao.getLatestScriptForChapter(chapterId) == null) {
            isGenerating = true
            speechScriptManager.generateScript(chapterId, useAiEnhancement = false)
            isGenerating = false
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Speech Script (${segments.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    enabled = !isGenerating,
                    onClick = {
                        scope.launch {
                            isGenerating = true
                            speechScriptManager.generateScript(chapterId, useAiEnhancement = false)
                            isGenerating = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Tạo nhanh")
                }
                Button(
                    enabled = !isGenerating,
                    onClick = {
                        scope.launch {
                            isGenerating = true
                            speechScriptManager.generateScript(chapterId, useAiEnhancement = true)
                            isGenerating = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Phân tích AI")
                }
            }
            if (isGenerating) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(segments, key = { it.id }) { seg ->
                    val isDialogue = seg.segmentType == SpeechSegmentType.DIALOGUE
                    val isStale = seg.status == SpeechSegmentStatus.STALE
                    Card(
                        onClick = { editingSegment = seg },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "#${seg.segmentOrder + 1} • ${if (isDialogue) "Hội thoại" else "Lời dẫn"} • ${seg.emotion}" +
                                    if (isStale) " • [STALE]" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isStale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = seg.spokenText,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }

    editingSegment?.let { seg ->
        val initialStyle = remember(seg.id) { speechScriptManager.parseStyle(seg.speakingStyleJson) }
        var text by remember(seg.id) { mutableStateOf(seg.spokenText) }
        var segType by remember(seg.id) { mutableStateOf(seg.segmentType) }
        var emotion by remember(seg.id) { mutableStateOf(seg.emotion) }
        var rate by remember(seg.id) { mutableFloatStateOf(initialStyle.rate) }

        AlertDialog(
            onDismissRequest = { editingSegment = null },
            title = { Text("Sửa đoạn #${seg.segmentOrder + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = segType == SpeechSegmentType.NARRATION,
                            onClick = { segType = SpeechSegmentType.NARRATION },
                            label = { Text("Lời dẫn") },
                        )
                        FilterChip(
                            selected = segType == SpeechSegmentType.DIALOGUE,
                            onClick = { segType = SpeechSegmentType.DIALOGUE },
                            label = { Text("Hội thoại") },
                        )
                    }
                    OutlinedTextField(
                        value = emotion,
                        onValueChange = { emotion = it },
                        label = { Text("Cảm xúc") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Tốc độ đọc: ${"%.2f".format(rate)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.7f..1.6f)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Lời đọc") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = seg
                        editingSegment = null
                        scope.launch {
                            speechScriptManager.updateSegment(
                                segment = target,
                                newSpokenText = text,
                                newType = segType,
                                newEmotion = emotion.trim().ifEmpty { "NEUTRAL" },
                                newStyle = initialStyle.copy(rate = rate),
                            )
                        }
                    },
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSegment = null }) { Text("Hủy") }
            },
        )
    }
}
