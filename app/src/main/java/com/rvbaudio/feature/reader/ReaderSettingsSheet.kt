package com.rvbaudio.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rvbaudio.core.storage.ReaderFontFamily
import com.rvbaudio.core.storage.ReaderSettings
import com.rvbaudio.core.storage.ReaderThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    settings: ReaderSettings,
    onDismiss: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onLineHeightChange: (Float) -> Unit,
    onThemeChange: (ReaderThemeMode) -> Unit,
    onFontFamilyChange: (ReaderFontFamily) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = "Tùy chỉnh hiển thị", style = MaterialTheme.typography.titleMedium)

            Column {
                Text(
                    text = "Cỡ chữ: ${settings.fontSizeSp.roundToInt()} sp",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.fontSizeSp,
                    onValueChange = onFontSizeChange,
                    valueRange = 14f..28f,
                )
            }

            Column {
                Text(
                    text = "Giãn dòng: ${"%.2f".format(settings.lineHeightMultiplier)}x",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.lineHeightMultiplier,
                    onValueChange = onLineHeightChange,
                    valueRange = 1.3f..2.2f,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "Màu nền", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "Kiểu chữ", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderFontFamily.entries.forEach { family ->
                        FilterChip(
                            selected = settings.fontFamily == family,
                            onClick = { onFontFamilyChange(family) },
                            label = { Text(family.label) },
                        )
                    }
                }
            }
        }
    }
}
