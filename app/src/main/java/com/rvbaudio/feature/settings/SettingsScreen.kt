package com.rvbaudio.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(
    onOpenAiSettings: () -> Unit = {},
    onOpenTtsSettings: () -> Unit = {},
    onOpenStorageBackup: () -> Unit = {},
    onOpenWebImport: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Cài đặt",
            style = MaterialTheme.typography.headlineSmall,
        )

        Card(
            onClick = onOpenAiSettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Cấu hình AI mặc định", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Provider, Base URL, API Key và Model dùng chung toàn app",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            onClick = onOpenTtsSettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "TTS & Audiobook", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Chọn Local Android TTS hoặc API TTS, tốc độ đọc và giọng đọc",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            onClick = onOpenStorageBackup,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Sao lưu & Dung lượng", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Xuất/nhập gói ZIP + JSON, dọn Audio Cache & tệp tạm",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            onClick = onOpenWebImport,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Nhập truyện Web & Site Profiles", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Quản lý quy tắc trích xuất website theo domain",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            onClick = onOpenBrowser,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Trình duyệt tích hợp", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Duyệt web, đăng nhập hoặc vượt Cloudflare để thêm truyện",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
