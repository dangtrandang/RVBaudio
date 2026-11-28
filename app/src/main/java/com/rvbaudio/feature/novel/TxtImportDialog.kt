package com.rvbaudio.feature.novel

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rvbaudio.domain.service.ParsedChapter

@Composable
fun TxtImportDialog(
    nextChapterNumber: Int,
    onPreview: (rawText: String, splitMultiple: Boolean, fallbackTitle: String) -> List<ParsedChapter>,
    onDismiss: () -> Unit,
    onConfirmImport: (rawText: String, splitMultiple: Boolean, fallbackTitle: String) -> Unit,
) {
    val context = LocalContext.current
    var rawText by remember { mutableStateOf("") }
    var splitMultiple by remember { mutableStateOf(true) }
    var fallbackTitle by remember { mutableStateOf("Chương $nextChapterNumber") }
    var pickedFileName by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }
            }.getOrNull()?.let { content ->
                rawText = content
                pickedFileName = uri.lastPathSegment
            }
        }
    }

    val previewChapters = remember(rawText, splitMultiple, fallbackTitle) {
        if (rawText.isBlank()) emptyList() else onPreview(rawText, splitMultiple, fallbackTitle)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nhập chương TXT") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("text/plain", "text/*")) }) {
                        Text("Chọn tệp .txt")
                    }
                    pickedFileName?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = splitMultiple,
                        onCheckedChange = { splitMultiple = it },
                    )
                    Text(
                        text = "Tự tách nhiều chương theo tiêu đề",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                OutlinedTextField(
                    value = fallbackTitle,
                    onValueChange = { fallbackTitle = it },
                    label = { Text("Tiêu đề mặc định (nếu 1 chương)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Hoặc dán nội dung truyện tại đây") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (previewChapters.isNotEmpty()) {
                    Text(
                        text = "Xem trước: tách được ${previewChapters.size} chương " +
                            "(VD: ${previewChapters.take(3).joinToString(" • ") { it.title }})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = previewChapters.isNotEmpty(),
                onClick = { onConfirmImport(rawText, splitMultiple, fallbackTitle) },
            ) {
                Text("Nhập (${previewChapters.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}
