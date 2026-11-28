package com.rvbaudio.feature.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.domain.model.ReadingStatus
import java.io.File

fun readingStatusLabel(status: String): String = when (status) {
    ReadingStatus.READING -> "Đang đọc"
    ReadingStatus.PLAN_TO_READ -> "Dự định đọc"
    ReadingStatus.COMPLETED -> "Hoàn thành"
    ReadingStatus.ON_HOLD -> "Tạm dừng"
    ReadingStatus.DROPPED -> "Bỏ dở"
    else -> status
}

val allReadingStatuses = listOf(
    ReadingStatus.READING,
    ReadingStatus.PLAN_TO_READ,
    ReadingStatus.COMPLETED,
    ReadingStatus.ON_HOLD,
    ReadingStatus.DROPPED,
)

@Composable
fun NovelCoverThumbnail(
    coverFile: File?,
    title: String,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(coverFile?.path, coverFile?.lastModified()) {
        coverFile?.takeIf { it.isFile }?.let {
            runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title.trim().take(2).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelEditorDialog(
    initialNovel: NovelEntity? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, author: String?, description: String?, status: String, coverBytes: ByteArray?) -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initialNovel?.titleOriginal.orEmpty()) }
    var author by remember { mutableStateOf(initialNovel?.author.orEmpty()) }
    var description by remember { mutableStateOf(initialNovel?.descriptionOriginal.orEmpty()) }
    var status by remember { mutableStateOf(initialNovel?.readingStatus ?: ReadingStatus.READING) }
    var statusExpanded by remember { mutableStateOf(false) }
    var coverBytes by remember { mutableStateOf<ByteArray?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                if (bytes.isNotEmpty()) coverBytes = bytes
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = if (initialNovel == null) "Thêm truyện mới" else "Sửa thông tin truyện")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên truyện *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Tác giả") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(
                    expanded = statusExpanded,
                    onExpandedChange = { statusExpanded = it },
                ) {
                    OutlinedTextField(
                        value = readingStatusLabel(status),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Trạng thái") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = statusExpanded,
                        onDismissRequest = { statusExpanded = false },
                    ) {
                        allReadingStatuses.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(readingStatusLabel(option)) },
                                onClick = {
                                    status = option
                                    statusExpanded = false
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Mô tả") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                        Text(if (coverBytes != null) "Đã chọn ảnh bìa" else "Chọn ảnh bìa")
                    }
                    if (coverBytes != null) {
                        val preview = remember(coverBytes) {
                            runCatching {
                                BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes!!.size)
                            }.getOrNull()
                        }
                        if (preview != null) {
                            Image(
                                bitmap = preview.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp, 54.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        title.trim(),
                        author.trim().takeIf { it.isNotEmpty() },
                        description.trim().takeIf { it.isNotEmpty() },
                        status,
                        coverBytes,
                    )
                },
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}
