package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class TtsEngineState {
    INITIALIZING,
    READY,
    UNAVAILABLE
}

/**
 * Wraps Android on-device TextToSpeech to synthesize spoken text directly to a temporary
 * WAV file in app-private cache, decode & resample it to 16 kHz mono 16-bit LE PCM, and
 * immediately delete the temporary file.
 */
class TtsSynthesizer(private val context: Context) {

    private val _engineState = MutableStateFlow(TtsEngineState.INITIALIZING)
    val engineState: StateFlow<TtsEngineState> = _engineState.asStateFlow()

    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Result<Unit>>>()
    private val initSignal = CompletableDeferred<Boolean>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) {
                    val langResult = engine.setLanguage(Locale.getDefault())
                    if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                        langResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        engine.setLanguage(Locale.US)
                    }
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId != null) {
                                pendingUtterances.remove(utteranceId)?.complete(Result.success(Unit))
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (utteranceId != null) {
                                pendingUtterances.remove(utteranceId)?.complete(
                                    Result.failure(IllegalStateException("TTS synthesis failed"))
                                )
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (utteranceId != null) {
                                pendingUtterances.remove(utteranceId)?.complete(
                                    Result.failure(IllegalStateException("TTS synthesis error (code $errorCode)"))
                                )
                            }
                        }
                    })
                }
                _engineState.value = TtsEngineState.READY
                initSignal.complete(true)
            } else {
                _engineState.value = TtsEngineState.UNAVAILABLE
                initSignal.complete(false)
            }
        }
    }

    /**
     * Synthesizes [text] with Android TextToSpeech and returns 16 kHz mono 16-bit LE PCM.
     */
    suspend fun synthesizeTo16kPcm(
        text: String,
        speechRate: Float = 1.0f
    ): Result<PreparedPcmAudio> = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter text to speak"))
        }

        val ready = try {
            withTimeout(5_000L) { initSignal.await() }
        } catch (_: Exception) {
            false
        }
        val engine = tts
        if (!ready || engine == null) {
            return@withContext Result.failure(
                IllegalStateException("Android Text-to-Speech engine is unavailable on this device")
            )
        }

        val utteranceId = "sg_tts_${UUID.randomUUID()}"
        val outFile = File(context.cacheDir, "$utteranceId.wav")
        val completion = CompletableDeferred<Result<Unit>>()
        pendingUtterances[utteranceId] = completion

        try {
            engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            engine.setPitch(1.0f)
            val params = Bundle()
            val queued = engine.synthesizeToFile(trimmed, params, outFile, utteranceId)
            if (queued != TextToSpeech.SUCCESS) {
                pendingUtterances.remove(utteranceId)
                return@withContext Result.failure(
                    IllegalStateException("TTS engine rejected synthesis request")
                )
            }

            val synthResult = withTimeout(20_000L) { completion.await() }
            if (synthResult.isFailure) {
                return@withContext Result.failure(
                    synthResult.exceptionOrNull() ?: IllegalStateException("TTS synthesis error")
                )
            }

            if (!outFile.exists() || outFile.length() < 44L) {
                return@withContext Result.failure(
                    IllegalStateException("TTS engine produced empty audio file")
                )
            }

            val wavBytes = outFile.readBytes()
            val prepared = PcmAudioConverter.wavTo16kMonoPcm(
                wavBytes = wavBytes,
                label = "TTS \"${trimmed.take(22)}${if (trimmed.length > 22) "…" else ""}\""
            )
            Result.success(prepared)
        } catch (t: Throwable) {
            pendingUtterances.remove(utteranceId)
            Result.failure(t)
        } finally {
            runCatching { outFile.delete() }
        }
    }

    fun release() {
        pendingUtterances.values.forEach {
            it.complete(Result.failure(IllegalStateException("TTS synthesizer released")))
        }
        pendingUtterances.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
