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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rvbaudio.core.ai.AiConfig
import com.rvbaudio.core.ai.AiConfigStore
import com.rvbaudio.core.ai.AiGateway
import com.rvbaudio.core.ai.AiProviderType
import com.rvbaudio.core.ai.AiResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(
    configStore: AiConfigStore,
    aiGateway: AiGateway,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val saved by configStore.config.collectAsStateWithLifecycle()
    var provider by remember(saved) { mutableStateOf(saved.provider) }
    var baseUrl by remember(saved) { mutableStateOf(saved.baseUrl) }
    var apiKey by remember(saved) { mutableStateOf(saved.apiKey) }
    var model by remember(saved) { mutableStateOf(saved.model) }
    var availableModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    fun currentDraft() = AiConfig(
        provider = provider,
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        timeoutSeconds = saved.timeoutSeconds,
    )

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Cấu hình AI mặc định") },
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
            Text(
                text = "Một cấu hình AI dùng chung cho toàn bộ tính năng (Dịch truyện, Phân tích nguồn, Novel Memory, Speech Script).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiProviderType.entries.forEach { option ->
                    FilterChip(
                        selected = provider == option,
                        onClick = {
                            provider = option
                            baseUrl = option.defaultBaseUrl
                            model = option.defaultModel
                        },
                        label = { Text(option.label) },
                    )
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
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

            if (availableModels.isEmpty()) {
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                ExposedDropdownMenuBox(
                    expanded = modelDropdownExpanded,
                    onExpandedChange = { modelDropdownExpanded = it },
                ) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelDropdownExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = modelDropdownExpanded,
                        onDismissRequest = { modelDropdownExpanded = false },
                    ) {
                        availableModels.take(40).forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m) },
                                onClick = {
                                    model = m
                                    modelDropdownExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = {
                        scope.launch {
                            isBusy = true
                            statusText = "Đang tải danh sách model..."
                            when (val res = aiGateway.fetchModels(currentDraft())) {
                                is AiResult.Success -> {
                                    availableModels = res.data
                                    statusText = "Đã tải ${res.data.size} model."
                                }
                                is AiResult.Error -> {
                                    statusText = "Lỗi tải model: ${res.message}"
                                }
                            }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Tải model")
                }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = {
                        scope.launch {
                            isBusy = true
                            statusText = "Đang kiểm tra kết nối..."
                            when (val res = aiGateway.testConnection(currentDraft())) {
                                is AiResult.Success -> {
                                    statusText = "Kết nối thành công (${res.modelUsed}): ${res.data.take(60)}"
                                }
                                is AiResult.Error -> {
                                    statusText = "Test thất bại: ${res.message}"
                                }
                            }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Test API")
                }
            }

            Button(
                enabled = !isBusy,
                onClick = {
                    configStore.save(currentDraft())
                    statusText = "Đã lưu cấu hình AI mặc định."
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Lưu cấu hình")
            }

            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            statusText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
