package com.rvbaudio.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rvbaudio.core.database.dao.AudioSegmentDao
import com.rvbaudio.core.storage.AudioCacheManager
import com.rvbaudio.core.storage.FileStorageManager
import com.rvbaudio.domain.service.BackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageAndBackupScreen(
    backupManager: BackupManager,
    audioCacheManager: AudioCacheManager,
    audioSegmentDao: AudioSegmentDao,
    fileStorageManager: FileStorageManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var novelsBytes by remember { mutableLongStateOf(0L) }
    var audioCacheBytes by remember { mutableLongStateOf(0L) }
    var statusText by remember { mutableStateOf<String?>(null) }

    fun refreshStats() {
        scope.launch {
            val stats = withContext(Dispatchers.IO) {
                val novelsDir = File(context.filesDir, "novels")
                val nBytes = if (novelsDir.exists()) novelsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
                val cBytes = audioSegmentDao.getTotalCacheBytes()
                nBytes to cBytes
            }
            novelsBytes = stats.first
            audioCacheBytes = stats.second
        }
    }

    LaunchedEffect(Unit) { refreshStats() }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusText = "Đang xuất gói sao lưu ZIP..."
                val res = context.contentResolver.openOutputStream(uri)?.use { out ->
                    backupManager.exportToZip(out)
                }
                statusText = when {
                    res == null -> "Không mở được tệp đích."
                    res.isSuccess -> "Đã sao lưu ${res.getOrNull()} truyện thành công (không kèm API Key)."
                    else -> "Sao lưu lỗi: ${res.exceptionOrNull()?.message}"
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusText = "Đang phục hồi từ gói sao lưu..."
                val res = context.contentResolver.openInputStream(uri)?.use { input ->
                    backupManager.restoreFromZip(input)
                }
                statusText = when {
                    res == null -> "Không đọc được tệp sao lưu."
                    res.isSuccess -> "Đã phục hồi ${res.getOrNull()} truyện thành công."
                    else -> "Phục hồi lỗi: ${res.exceptionOrNull()?.message}"
                }
                refreshStats()
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Sao lưu & Dung lượng") },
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
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Thống kê lưu trữ nội bộ", style = MaterialTheme.typography.titleMedium)
                    Text("Dữ liệu truyện & ảnh bìa: ${formatBytes(novelsBytes)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Audio Cache (có thể xóa): ${formatBytes(audioCacheBytes)}", style = MaterialTheme.typography.bodyMedium)
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val removedCache = audioCacheManager.clearAllUnpinnedCache()
                        val removedTmp = withContext(Dispatchers.IO) { fileStorageManager.cleanupOrphanTempFiles() }
                        statusText = "Đã dọn $removedCache tệp audio cache và $removedTmp tệp .tmp mồ côi."
                        refreshStats()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Dọn Audio Cache & tệp tạm")
            }

            Button(
                onClick = { exportLauncher.launch("rvbaudio_backup_${System.currentTimeMillis()}.zip") },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Xuất sao lưu (ZIP + JSON)")
            }

            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Phục hồi từ tệp ZIP")
            }

            statusText?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${"%.1f".format(kb)} KB"
    val mb = kb / 1024.0
    return "${"%.2f".format(mb)} MB"
}
