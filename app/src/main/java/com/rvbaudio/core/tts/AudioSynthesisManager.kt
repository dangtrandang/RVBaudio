package com.rvbaudio.core.tts

import com.rvbaudio.core.database.dao.AudioSegmentDao
import com.rvbaudio.core.database.entity.AudioSegmentEntity
import com.rvbaudio.core.database.entity.AudioSegmentStatus
import com.rvbaudio.core.database.entity.SpeechSegmentEntity
import com.rvbaudio.core.database.entity.TtsEngineType
import com.rvbaudio.core.storage.AudioCacheManager
import com.rvbaudio.domain.service.SpeechScriptManager
import com.rvbaudio.domain.service.TextBlockParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class AudioSynthesisManager(
    private val ttsConfigStore: TtsConfigStore,
    private val localTtsEngine: LocalAndroidTtsEngine,
    private val apiTtsEngine: ApiTtsEngine,
    private val audioSegmentDao: AudioSegmentDao,
    private val audioCacheManager: AudioCacheManager,
    private val speechScriptManager: SpeechScriptManager,
    private val textBlockParser: TextBlockParser,
) {
    fun computeRenderConfigHash(
        ttsEngineType: String,
        voiceId: String,
        rate: Float,
        pitch: Float,
        audioFormat: String,
        spokenTextHash: String,
    ): String {
        val key = "$ttsEngineType|$voiceId|${"%.2f".format(rate)}|${"%.2f".format(pitch)}|$audioFormat|$spokenTextHash"
        return textBlockParser.computeSha256Hex(key.toByteArray(Charsets.UTF_8))
    }

    suspend fun getOrSynthesize(
        novelId: String,
        segment: SpeechSegmentEntity,
    ): AudioSegmentEntity = withContext(Dispatchers.IO) {
        val cfg = ttsConfigStore.config.value
        val style = speechScriptManager.parseStyle(segment.speakingStyleJson)
        val effectiveRate = (cfg.speechRate * style.rate).coerceIn(0.6f, 2.0f)
        val effectivePitch = style.pitch.coerceIn(0.7f, 1.5f)
        val isApi = cfg.engineType == TtsEngineType.API && cfg.apiKey.isNotBlank()
        val engineType = if (isApi) TtsEngineType.API else TtsEngineType.LOCAL_ANDROID
        val voiceId = if (isApi) "${cfg.apiModel}:${cfg.apiVoice}" else cfg.localLanguageTag
        val format = if (isApi) "MP3" else "WAV"
        val ext = if (isApi) "mp3" else "wav"

        val renderHash = computeRenderConfigHash(
            ttsEngineType = engineType,
            voiceId = voiceId,
            rate = effectiveRate,
            pitch = effectivePitch,
            audioFormat = format,
            spokenTextHash = segment.spokenTextHash,
        )

        val existing = audioSegmentDao.findByRenderConfig(segment.id, renderHash)
        if (existing != null &&
            existing.status == AudioSegmentStatus.READY &&
            existing.filePath != null &&
            File(existing.filePath).isFile
        ) {
            audioSegmentDao.touch(existing.id, System.currentTimeMillis())
            return@withContext existing
        }

        val now = System.currentTimeMillis()
        val audioId = existing?.id ?: UUID.randomUUID().toString()
        val outputFile = audioCacheManager.cacheFileFor(novelId, segment.chapterId, audioId, ext)

        if (isApi) {
            apiTtsEngine.synthesizeToMp3(cfg, segment.spokenText, effectiveRate, outputFile)
        } else {
            localTtsEngine.synthesizeToWav(
                text = segment.spokenText,
                languageTag = cfg.localLanguageTag,
                rate = effectiveRate,
                pitch = effectivePitch,
                outputFile = outputFile,
            )
        }

        val entity = AudioSegmentEntity(
            id = audioId,
            speechSegmentId = segment.id,
            renderConfigHash = renderHash,
            ttsEngineType = engineType,
            voiceId = voiceId,
            filePath = outputFile.absolutePath,
            audioFormat = format,
            durationMs = 0L,
            fileSizeBytes = outputFile.length(),
            isPinned = false,
            status = AudioSegmentStatus.READY,
            lastAccessedAt = now,
            createdAt = existing?.createdAt ?: now,
        )
        audioSegmentDao.upsert(entity)
        entity
    }
}
