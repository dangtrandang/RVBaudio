package com.rvbaudio.core.tts

import android.content.Context
import com.rvbaudio.core.database.entity.TtsEngineType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TtsConfig(
    val engineType: String = TtsEngineType.LOCAL_ANDROID,
    val localLanguageTag: String = "vi-VN",
    val speechRate: Float = 1.0f,
    val apiBaseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val apiModel: String = "tts-1",
    val apiVoice: String = "alloy",
    val maxCacheMb: Int = 512,
)

class TtsConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<TtsConfig> = _config.asStateFlow()

    private fun load(): TtsConfig = TtsConfig(
        engineType = prefs.getString(KEY_ENGINE, TtsEngineType.LOCAL_ANDROID) ?: TtsEngineType.LOCAL_ANDROID,
        localLanguageTag = prefs.getString(KEY_LANG, "vi-VN") ?: "vi-VN",
        speechRate = prefs.getFloat(KEY_RATE, 1.0f).coerceIn(0.6f, 2.0f),
        apiBaseUrl = prefs.getString(KEY_API_URL, "https://api.openai.com/v1").orEmpty(),
        apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
        apiModel = prefs.getString(KEY_API_MODEL, "tts-1").orEmpty(),
        apiVoice = prefs.getString(KEY_API_VOICE, "alloy").orEmpty(),
        maxCacheMb = prefs.getInt(KEY_MAX_CACHE_MB, 512).coerceIn(64, 4096),
    )

    fun save(config: TtsConfig) {
        val normalized = config.copy(
            speechRate = config.speechRate.coerceIn(0.6f, 2.0f),
            apiBaseUrl = config.apiBaseUrl.trim().trimEnd('/'),
            apiKey = config.apiKey.trim(),
            apiModel = config.apiModel.trim(),
            apiVoice = config.apiVoice.trim(),
            maxCacheMb = config.maxCacheMb.coerceIn(64, 4096),
        )
        _config.value = normalized
        prefs.edit()
            .putString(KEY_ENGINE, normalized.engineType)
            .putString(KEY_LANG, normalized.localLanguageTag)
            .putFloat(KEY_RATE, normalized.speechRate)
            .putString(KEY_API_URL, normalized.apiBaseUrl)
            .putString(KEY_API_KEY, normalized.apiKey)
            .putString(KEY_API_MODEL, normalized.apiModel)
            .putString(KEY_API_VOICE, normalized.apiVoice)
            .putInt(KEY_MAX_CACHE_MB, normalized.maxCacheMb)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "rvb_tts_config"
        const val KEY_ENGINE = "engine"
        const val KEY_LANG = "lang"
        const val KEY_RATE = "rate"
        const val KEY_API_URL = "api_url"
        const val KEY_API_KEY = "api_key"
        const val KEY_API_MODEL = "api_model"
        const val KEY_API_VOICE = "api_voice"
        const val KEY_MAX_CACHE_MB = "max_cache_mb"
    }
}
