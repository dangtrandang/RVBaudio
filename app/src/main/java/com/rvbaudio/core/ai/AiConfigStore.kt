package com.rvbaudio.core.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AiProviderType(val label: String, val defaultBaseUrl: String, val defaultModel: String) {
    OPENAI_COMPATIBLE("OpenAI Compatible", "https://api.openai.com/v1", "gpt-4o-mini"),
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.0-flash"),
    ANTHROPIC("Anthropic Claude", "https://api.anthropic.com/v1", "claude-3-5-sonnet-latest"),
}

data class AiConfig(
    val provider: AiProviderType = AiProviderType.OPENAI_COMPATIBLE,
    val baseUrl: String = AiProviderType.OPENAI_COMPATIBLE.defaultBaseUrl,
    val apiKey: String = "",
    val model: String = AiProviderType.OPENAI_COMPATIBLE.defaultModel,
    val timeoutSeconds: Int = 60,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}

/**
 * Stores the single default AI configuration shared across the entire app.
 * Stored separately from Room so default DB backups never leak the API key.
 */
class AiConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<AiConfig> = _config.asStateFlow()

    private fun load(): AiConfig {
        val providerName = prefs.getString(KEY_PROVIDER, AiProviderType.OPENAI_COMPATIBLE.name)
        val provider = AiProviderType.entries.firstOrNull { it.name == providerName }
            ?: AiProviderType.OPENAI_COMPATIBLE
        return AiConfig(
            provider = provider,
            baseUrl = prefs.getString(KEY_BASE_URL, provider.defaultBaseUrl).orEmpty(),
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
            model = prefs.getString(KEY_MODEL, provider.defaultModel).orEmpty(),
            timeoutSeconds = prefs.getInt(KEY_TIMEOUT, 60).coerceIn(15, 300),
        )
    }

    fun save(config: AiConfig) {
        val normalized = config.copy(
            baseUrl = config.baseUrl.trim().trimEnd('/'),
            apiKey = config.apiKey.trim(),
            model = config.model.trim(),
            timeoutSeconds = config.timeoutSeconds.coerceIn(15, 300),
        )
        _config.value = normalized
        prefs.edit()
            .putString(KEY_PROVIDER, normalized.provider.name)
            .putString(KEY_BASE_URL, normalized.baseUrl)
            .putString(KEY_API_KEY, normalized.apiKey)
            .putString(KEY_MODEL, normalized.model)
            .putInt(KEY_TIMEOUT, normalized.timeoutSeconds)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "rvb_ai_config"
        const val KEY_PROVIDER = "provider"
        const val KEY_BASE_URL = "base_url"
        const val KEY_API_KEY = "api_key"
        const val KEY_MODEL = "model"
        const val KEY_TIMEOUT = "timeout_seconds"
    }
}
