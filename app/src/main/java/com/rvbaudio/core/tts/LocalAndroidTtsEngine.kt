package com.rvbaudio.core.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Local Android TextToSpeech engine that renders each SpeechSegment to a WAV file
 * via synthesizeToFile() so Local TTS and API TTS share the unified Media3 Playback Engine.
 */
class LocalAndroidTtsEngine(
    private val appContext: Context,
) {
    private val initMutex = Mutex()
    private val synthMutex = Mutex()
    private var tts: TextToSpeech? = null

    private suspend fun ensureInitialized(): TextToSpeech = initMutex.withLock {
        tts?.let { return it }
        val deferred = CompletableDeferred<TextToSpeech>()
        lateinit var instance: TextToSpeech
        instance = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                deferred.complete(instance)
            } else {
                deferred.completeExceptionally(IllegalStateException("Android TTS init failed (status=$status)"))
            }
        }
        val ready = deferred.await()
        tts = ready
        ready
    }

    suspend fun synthesizeToWav(
        text: String,
        languageTag: String,
        rate: Float,
        pitch: Float,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        val engine = ensureInitialized()
        synthMutex.withLock {
            outputFile.parentFile?.mkdirs()
            val locale = Locale.forLanguageTag(languageTag.ifBlank { "vi-VN" })
            engine.language = locale
            engine.setSpeechRate(rate.coerceIn(0.6f, 2.0f))
            engine.setPitch(pitch.coerceIn(0.7f, 1.5f))

            val utteranceId = UUID.randomUUID().toString()
            suspendCancellableCoroutine { cont ->
                engine.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit

                        override fun onDone(id: String?) {
                            if (id == utteranceId && cont.isActive) {
                                cont.resume(outputFile)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            if (id == utteranceId && cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Local TTS synthesis error"))
                            }
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            if (id == utteranceId && cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Local TTS error code=$errorCode"))
                            }
                        }
                    },
                )

                val result = engine.synthesizeToFile(text, Bundle(), outputFile, utteranceId)
                if (result != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resumeWithException(IllegalStateException("synthesizeToFile rejected (code=$result)"))
                }
            }
        }
    }
}
