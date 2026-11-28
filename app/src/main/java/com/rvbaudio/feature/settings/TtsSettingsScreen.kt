package com.rvbaudio.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.core.database.entity.TtsEngineType
import com.rvbaudio.core.tts.TtsConfig
import com.rvbaudio.core.tts.TtsConfigStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TtsSettingsScreen(
    ttsConfigStore: TtsConfigStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val saved by ttsConfigStore.config.collectAsStateWithLifecycle()
    var engineType by remember(saved) { mutableStateOf(saved.engineType) }
    var langTag by remember(saved) { mutableStateOf(saved.localLanguageTag) }
    var rate by remember(saved) { mutableFloatStateOf(saved.speechRate) }
    var apiBaseUrl by remember(saved) { mutableStateOf(saved.apiBaseUrl) }
    var apiKey by remember(saved) { mutableStateOf(saved.apiKey) }
    var apiModel by remember(saved) { mutableStateOf(saved.apiModel) }
    var apiVoice by remember(saved) { mutableStateOf(saved.apiVoice) }
    var savedNotice by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Cài đặt TTS & Audiobook") },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = engineType == TtsEngineType.LOCAL_ANDROID,
                    onClick = { engineType = TtsEngineType.LOCAL_ANDROID },
                    label = { Text("Local Android TTS") },
                )
                FilterChip(
                    selected = engineType == TtsEngineType.API,
                    onClick = { engineType = TtsEngineType.API },
                    label = { Text("API TTS (OpenAI)") },
                )
            }

            Text("Tốc độ đọc: ${"%.2f".format(rate)}x", style = MaterialTheme.typography.bodyMedium)
            Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..2.0f)

            if (engineType == TtsEngineType.LOCAL_ANDROID) {
                OutlinedTextField(
                    value = langTag,
                    onValueChange = { langTag = it },
                    label = { Text("Mã ngôn ngữ Local TTS (VD: vi-VN, en-US)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = apiBaseUrl,
                    onValueChange = { apiBaseUrl = it },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiModel,
                    onValueChange = { apiModel = it },
                    label = { Text("TTS Model (VD: tts-1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiVoice,
                    onValueChange = { apiVoice = it },
                    label = { Text("Voice (VD: alloy, nova)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Button(
                onClick = {
                    ttsConfigStore.save(
                        TtsConfig(
                            engineType = engineType,
                            localLanguageTag = langTag,
                            speechRate = rate,
                            apiBaseUrl = apiBaseUrl,
                            apiKey = apiKey,
                            apiModel = apiModel,
                            apiVoice = apiVoice,
                            maxCacheMb = saved.maxCacheMb,
                        ),
                    )
                    savedNotice = true
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Lưu cấu hình TTS")
            }

            if (savedNotice) {
                Text(
                    text = "Đã lưu cấu hình TTS.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
