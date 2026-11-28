package com.rvbaudio.feature.memory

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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.core.ai.AiResult
import com.rvbaudio.core.database.dao.MemoryDao
import com.rvbaudio.core.database.entity.ConfidenceStatus
import com.rvbaudio.domain.service.MemoryManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelMemoryScreen(
    novelId: String,
    memoryDao: MemoryDao,
    memoryManager: MemoryManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val characters by memoryDao.observeCharacters(novelId).collectAsStateWithLifecycle(emptyList())
    val terms by memoryDao.observeTerms(novelId).collectAsStateWithLifecycle(emptyList())
    val events by memoryDao.observeEvents(novelId).collectAsStateWithLifecycle(emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Novel Memory") },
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    enabled = !isAnalyzing,
                    onClick = {
                        scope.launch {
                            isAnalyzing = true
                            statusText = "Đang phân tích tối đa 10 chương đầu..."
                            when (val res = memoryManager.analyzeInitialChapters(novelId, 10)) {
                                is AiResult.Success -> statusText = "Đã phân tích ${res.data} chương vào Novel Memory."
                                is AiResult.Error -> statusText = "Lỗi: ${res.message}"
                            }
                            isAnalyzing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isAnalyzing) "Đang phân tích..." else "Phân tích 10 chương đầu bằng AI")
                }
                if (isAnalyzing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                statusText?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Nhân vật (${characters.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Thuật ngữ (${terms.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Sự kiện (${events.size})") })
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (selectedTab) {
                    0 -> items(characters, key = { it.id }) { c ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = c.canonicalName, style = MaterialTheme.typography.titleMedium)
                                    if (c.pronouns.isNotBlank()) {
                                        Text("Xưng hô: ${c.pronouns}", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (c.description.isNotBlank()) {
                                        Text(c.description, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Text(
                                        text = "Ch.${c.firstSeenChapterOrder} • ${c.confidenceStatus}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (c.confidenceStatus != ConfidenceStatus.CONFIRMED) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            memoryDao.upsertCharacter(
                                                c.copy(
                                                    confidenceStatus = ConfidenceStatus.CONFIRMED,
                                                    updatedAt = System.currentTimeMillis(),
                                                ),
                                            )
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Check, contentDescription = "Xác nhận")
                                    }
                                }
                                IconButton(onClick = {
                                    scope.launch { memoryDao.softDeleteCharacter(c.id, System.currentTimeMillis()) }
                                }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Xóa")
                                }
                            }
                        }
                    }

                    1 -> items(terms, key = { it.id }) { t ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${t.termOriginal} → ${t.termTranslated}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${t.category} • Ch.${t.firstSeenChapterOrder} • ${t.confidenceStatus}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (t.confidenceStatus != ConfidenceStatus.CONFIRMED) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            memoryDao.upsertTerm(
                                                t.copy(
                                                    confidenceStatus = ConfidenceStatus.CONFIRMED,
                                                    updatedAt = System.currentTimeMillis(),
                                                ),
                                            )
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Check, contentDescription = "Xác nhận")
                                    }
                                }
                                IconButton(onClick = {
                                    scope.launch { memoryDao.softDeleteTerm(t.id, System.currentTimeMillis()) }
                                }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Xóa")
                                }
                            }
                        }
                    }

                    else -> items(events, key = { it.id }) { e ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(e.title, style = MaterialTheme.typography.titleMedium)
                                Text(e.summary, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "Ch.${e.firstSeenChapterOrder} • ${e.eventStatus} • ${e.confidenceStatus}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
