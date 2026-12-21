package com.nexus.visionos

import android.content.Context
import com.nexus.voice.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Wires the voice engine to Android. Speech in and out uses Gemini when a Gemini key is saved,
 * and the phone's own speech services otherwise or when Gemini fails.
 */
class VoiceStack(context: Context, scope: CoroutineScope, onFallback: (String, VoiceException) -> Unit) {
    val settings = Settings(context)
    val secrets = SecretStore(context)
    val usage = UsageMeter()
    val sttHealth = CloudHealth()
    val ttsHealth = CloudHealth()
    private val client = newHttpClient()
    private val transport = OkHttpTransport(client)
    private val mic = MicSource()
    private val systemTts = SystemTts(context)
    val engine: VoiceEngine
    val stt: SttProvider
    val llm: LlmClient
    /** Speech output, Gemini voice first, for answers spoken outside a conversation. */
    val tts: TtsProvider
    /** Returns a spoken answer for sentences the app handles itself, or null to ask the AI model. */
    var interceptor: ((String) -> String?)? = null

    init {
        val geminiKey = { secrets.get(SecretStore.GEMINI) }
        val cloudEnabled = { settings.cloudVoice && secrets.has(SecretStore.GEMINI) }
        stt = FallbackStt(
            GeminiStt(transport, settings::geminiVoiceConfig, geminiKey, mic, usage), SystemStt(context.applicationContext),
            sttHealth, cloudEnabled
        ) { onFallback("STT", it) }
        tts = FallbackTts(
            GeminiTts(transport, settings::geminiVoiceConfig, geminiKey, TrackSink(), usage), systemTts,
            ttsHealth, cloudEnabled
        ) { onFallback("TTS", it) }
        llm = LlmClient(client, settings, secrets) { context.getString(R.string.ai_not_set_up) }
        val interrupt: (() -> Flow<Unit>)? =
            if (MicSource.supportsBargeIn) ({ if (settings.bargeIn) mic.bargeIn() else emptyFlow() }) else null
        engine = VoiceEngine(scope, stt, tts, interrupt) { heard ->
            interceptor?.invoke(heard)?.let { flowOf(it) } ?: llm.converse(heard)
        }
    }

    fun shutdown() {
        engine.cancel()
        systemTts.shutdown()
    }
}
