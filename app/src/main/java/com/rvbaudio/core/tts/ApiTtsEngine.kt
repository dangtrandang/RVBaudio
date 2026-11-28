package com.rvbaudio.core.tts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OpenAI-compatible TTS API adapter (/audio/speech -> MP3 file).
 */
class ApiTtsEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun synthesizeToMp3(
        config: TtsConfig,
        text: String,
        rate: Float,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        if (config.apiBaseUrl.isBlank() || config.apiKey.isBlank()) {
            throw IllegalStateException("Chưa cấu hình API TTS (Base URL hoặc API Key trống).")
        }
        outputFile.parentFile?.mkdirs()

        val body = buildJsonObject {
            put("model", config.apiModel.ifBlank { "tts-1" })
            put("input", text)
            put("voice", config.apiVoice.ifBlank { "alloy" })
            put("speed", rate.coerceIn(0.5f, 2.0f).toDouble())
            put("response_format", "mp3")
        }

        val request = Request.Builder()
            .url("${config.apiBaseUrl.trimEnd('/')}/audio/speech")
            .header("Authorization", "Bearer ${config.apiKey}")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        try {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IOException("TTS API HTTP ${res.code}: ${res.body?.string().orEmpty().take(200)}")
                }
                val bytes = res.body?.bytes() ?: throw IOException("TTS API returned empty audio")
                FileOutputStream(tempFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    fos.fd.sync()
                }
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tempFile.renameTo(outputFile)) {
                tempFile.copyTo(outputFile, overwrite = true)
                tempFile.delete()
            }
            outputFile
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            throw t
        }
    }
}
