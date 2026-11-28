package com.rvbaudio.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface AiResult<out T> {
    data class Success<T>(val data: T, val modelUsed: String) : AiResult<T>
    data class Error(val message: String, val statusCode: Int? = null) : AiResult<Nothing>
}

/**
 * Single AI Gateway using the app-wide default AI configuration.
 * Handles provider adaptation (OpenAI-compatible, Gemini, Anthropic), timeouts, and retries.
 */
class AiGateway(
    private val configStore: AiConfigStore,
    private val baseClient: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun complete(
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean = false,
        overrideConfig: AiConfig? = null,
    ): AiResult<String> = withContext(Dispatchers.IO) {
        val cfg = overrideConfig ?: configStore.config.value
        if (!cfg.isConfigured) {
            return@withContext AiResult.Error("Chưa cấu hình AI (Base URL, API Key hoặc Model đang trống).")
        }

        val client = baseClient.newBuilder()
            .connectTimeout(cfg.timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(cfg.timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .writeTimeout(cfg.timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        var lastError: AiResult.Error = AiResult.Error("Không thể kết nối AI.")
        repeat(3) { attempt ->
            val result = try {
                when (cfg.provider) {
                    AiProviderType.OPENAI_COMPATIBLE -> callOpenAiCompatible(client, cfg, systemPrompt, userPrompt, expectJson)
                    AiProviderType.GEMINI -> callGemini(client, cfg, systemPrompt, userPrompt, expectJson)
                    AiProviderType.ANTHROPIC -> callAnthropic(client, cfg, systemPrompt, userPrompt)
                }
            } catch (t: Throwable) {
                AiResult.Error(t.message ?: "Lỗi mạng khi gọi AI")
            }

            if (result is AiResult.Success) {
                val cleaned = if (expectJson) stripCodeFences(result.data) else result.data.trim()
                return@withContext AiResult.Success(cleaned, result.modelUsed)
            }

            lastError = result as AiResult.Error
            val retryable = lastError.statusCode == null || lastError.statusCode == 429 || (lastError.statusCode >= 500)
            if (!retryable || attempt == 2) return@withContext lastError
            delay(800L * (attempt + 1))
        }
        lastError
    }

    suspend fun testConnection(config: AiConfig? = null): AiResult<String> {
        return complete(
            systemPrompt = "You are a connectivity test.",
            userPrompt = "Reply with OK.",
            expectJson = false,
            overrideConfig = config,
        )
    }

    suspend fun fetchModels(config: AiConfig? = null): AiResult<List<String>> = withContext(Dispatchers.IO) {
        val cfg = config ?: configStore.config.value
        if (cfg.baseUrl.isBlank() || cfg.apiKey.isBlank()) {
            return@withContext AiResult.Error("Cần nhập Base URL và API Key để tải danh sách model.")
        }
        val client = baseClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        try {
            val request = when (cfg.provider) {
                AiProviderType.OPENAI_COMPATIBLE -> Request.Builder()
                    .url("${cfg.baseUrl.trimEnd('/')}/models")
                    .header("Authorization", "Bearer ${cfg.apiKey}")
                    .get()
                    .build()
                AiProviderType.GEMINI -> Request.Builder()
                    .url("${cfg.baseUrl.trimEnd('/')}/models?key=${cfg.apiKey}")
                    .get()
                    .build()
                AiProviderType.ANTHROPIC -> Request.Builder()
                    .url("${cfg.baseUrl.trimEnd('/')}/models")
                    .header("x-api-key", cfg.apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .get()
                    .build()
            }

            client.newCall(request).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext AiResult.Error("HTTP ${res.code}: ${body.take(200)}", res.code)
                }
                val root = json.parseToJsonElement(body).jsonObject
                val models = when (cfg.provider) {
                    AiProviderType.GEMINI -> root["models"]?.jsonArray.orEmpty().mapNotNull {
                        it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/")
                    }
                    else -> root["data"]?.jsonArray.orEmpty().mapNotNull {
                        it.jsonObject["id"]?.jsonPrimitive?.contentOrNull
                    }
                }.sorted()
                AiResult.Success(models, cfg.model)
            }
        } catch (t: Throwable) {
            AiResult.Error(t.message ?: "Không tải được danh sách model.")
        }
    }

    private fun callOpenAiCompatible(
        client: OkHttpClient,
        cfg: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
    ): AiResult<String> {
        val bodyObj = buildJsonObject {
            put("model", cfg.model)
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", systemPrompt)
                        },
                    )
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", userPrompt)
                        },
                    )
                },
            )
            if (expectJson) {
                put("response_format", buildJsonObject { put("type", "json_object") })
            }
        }
        val request = Request.Builder()
            .url("${cfg.baseUrl.trimEnd('/')}/chat/completions")
            .header("Authorization", "Bearer ${cfg.apiKey}")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) return AiResult.Error("HTTP ${res.code}: ${raw.take(240)}", res.code)
            val root = json.parseToJsonElement(raw).jsonObject
            val content = root["choices"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Phản hồi OpenAI không có nội dung")
            return AiResult.Success(content, cfg.model)
        }
    }

    private fun callGemini(
        client: OkHttpClient,
        cfg: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
    ): AiResult<String> {
        val bodyObj = buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", systemPrompt) }) })
                },
            )
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray { add(buildJsonObject { put("text", userPrompt) }) })
                        },
                    )
                },
            )
            if (expectJson) {
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("responseMimeType", "application/json")
                    },
                )
            }
        }
        val endpoint = "${cfg.baseUrl.trimEnd('/')}/models/${cfg.model}:generateContent?key=${cfg.apiKey}"
        val request = Request.Builder()
            .url(endpoint)
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) return AiResult.Error("HTTP ${res.code}: ${raw.take(240)}", res.code)
            val root = json.parseToJsonElement(raw).jsonObject
            val text = root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Phản hồi Gemini không có nội dung")
            return AiResult.Success(text, cfg.model)
        }
    }

    private fun callAnthropic(
        client: OkHttpClient,
        cfg: AiConfig,
        systemPrompt: String,
        userPrompt: String,
    ): AiResult<String> {
        val bodyObj = buildJsonObject {
            put("model", cfg.model)
            put("max_tokens", 8192)
            put("system", systemPrompt)
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", userPrompt)
                        },
                    )
                },
            )
        }
        val request = Request.Builder()
            .url("${cfg.baseUrl.trimEnd('/')}/messages")
            .header("x-api-key", cfg.apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) return AiResult.Error("HTTP ${res.code}: ${raw.take(240)}", res.code)
            val root = json.parseToJsonElement(raw).jsonObject
            val text = root["content"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Phản hồi Anthropic không có nội dung")
            return AiResult.Success(text, cfg.model)
        }
    }

    companion object {
        fun stripCodeFences(raw: String): String {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("```")) return trimmed
            val firstNewline = trimmed.indexOf('\n')
            val lastFence = trimmed.lastIndexOf("```")
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim()
            }
            return trimmed
        }
    }
}
