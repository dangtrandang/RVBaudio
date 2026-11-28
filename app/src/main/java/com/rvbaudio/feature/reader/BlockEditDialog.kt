package com.rvbaudio.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rvbaudio.domain.model.TextBlock

@Composable
fun BlockEditDialog(
    block: TextBlock,
    canMergeNext: Boolean,
    onDismiss: () -> Unit,
    onSaveEdit: (String) -> Unit,
    onSplit: (first: String, second: String) -> Unit,
    onMergeNext: () -> Unit,
    onDelete: () -> Unit,
) {
    var text by remember(block.blockId) { mutableStateOf(block.text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chỉnh sửa đoạn #${block.ordinal + 1}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val parts = text.split("\n\n", limit = 2)
                            if (parts.size == 2) {
                                onSplit(parts[0], parts[1])
                            } else {
                                val mid = text.length / 2
                                val splitAt = text.indexOf(' ', mid).takeIf { it > 0 } ?: mid
                                if (splitAt in 1 until text.length) {
                                    onSplit(text.substring(0, splitAt), text.substring(splitAt))
                                }
                            }
                        },
                    ) {
                        Text("Tách đoạn")
                    }
                    if (canMergeNext) {
                        TextButton(onClick = onMergeNext) { Text("Gộp tiếp") }
                    }
                    TextButton(onClick = onDelete) { Text("Xóa") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSaveEdit(text) }) {
                Text("Lưu (EDITED)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}
