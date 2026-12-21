package com.nexus.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.serialization.json.*
import java.io.ByteArrayOutputStream
import java.util.Base64

data class GeminiVoiceConfig(
    val voice: String = "Kore",
    val ttsModel: String = "gemini-3.8-flash-tts",
    val sttModel: String = "gemini-3.8-flash",
    val baseUrl: String = "https://generativelanguage.googleapis.com"
) {
    companion object {
        /** Gemini's prebuilt voices that speak both English and Hindi. */
        val VOICES = listOf("Kore", "Puck", "Zephyr", "Charon", "Fenrir", "Leda", "Aoede", "Orus")
    }
}

/** 16-bit mono PCM, as WAV files hold it. */
class Pcm(val samples: ByteArray, val sampleRate: Int)

object Wav {
    fun encode(pcm: List<ShortArray>, sampleRate: Int): ByteArray {
        val count = pcm.sumOf { it.size }
        val out = ByteArrayOutputStream(44 + count * 2)
        fun int(v: Int) { for (i in 0 until 4) out.write(v shr (8 * i) and 0xFF) }
        fun short(v: Int) { out.write(v and 0xFF); out.write(v shr 8 and 0xFF) }
        out.write("RIFF".toByteArray()); int(36 + count * 2); out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray()); int(16); short(1); short(1); int(sampleRate); int(sampleRate * 2); short(2); short(16)
        out.write("data".toByteArray()); int(count * 2)
        for (frame in pcm) for (s in frame) short(s.toInt())
        return out.toByteArray()
    }

    /** Reads a 16-bit mono WAV; anything without a RIFF header is taken as raw PCM at [defaultRate]. */
    fun decode(bytes: ByteArray, defaultRate: Int = 24000): Pcm {
        fun int(at: Int) = (0 until 4).sumOf { (bytes[at + it].toInt() and 0xFF) shl (8 * it) }
        if (bytes.size < 12 || String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return Pcm(bytes, defaultRate)
        var rate = defaultRate
        var at = 12
        while (at + 8 <= bytes.size) {
            val id = String(bytes, at, 4)
            val size = int(at + 4)
            val body = at + 8
            if (id == "fmt " && body + 8 <= bytes.size) rate = int(body + 4)
            if (id == "data") {
                val end = minOf(bytes.size, body + if (size <= 0) bytes.size else size)
                return Pcm(bytes.copyOfRange(body, end - (end - body) % 2), rate)
            }
            at = body + size + (size and 1)
        }
        return Pcm(ByteArray(0), rate)
    }
}

object GeminiProtocol {
    fun ttsUrl(config: GeminiVoiceConfig) = "${config.baseUrl}/v1beta/interactions"
    fun sttUrl(config: GeminiVoiceConfig) = "${config.baseUrl}/v1beta/models/${enc(config.sttModel)}:generateContent"

    fun ttsRequest(config: GeminiVoiceConfig, text: String): String = buildJsonObject {
        put("model", config.ttsModel)
        putJsonArray("input") {
            addJsonObject {
                put("type", "user_input")
                putJsonArray("content") { addJsonObject { put("type", "text"); put("text", text) } }
            }
        }
        putJsonObject("response_format") { put("type", "audio") }
        putJsonObject("generation_config") {
            putJsonArray("speech_config") { addJsonObject { put("voice", config.voice) } }
        }
    }.toString()

    /** The audio bytes in an Interactions reply, or in an older generateContent reply. */
    fun ttsAudio(body: String): ByteArray? {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val steps = root["steps"] as? JsonArray ?: root["outputs"] as? JsonArray
        steps?.forEach { step ->
            val o = step as? JsonObject ?: return@forEach
            (o["content"] as? JsonArray)?.forEach { part ->
                val p = part as? JsonObject ?: return@forEach
                if (p.str("type") == "audio") p.str("data")?.let { return Base64.getDecoder().decode(it) }
            }
            if (o.str("type") == "audio") o.str("data")?.let { return Base64.getDecoder().decode(it) }
        }
        return candidateParts(root).firstNotNullOfOrNull { part ->
            ((part["inlineData"] ?: part["inline_data"]) as? JsonObject).str("data")
        }?.let { Base64.getDecoder().decode(it) }
    }

    fun sttPrompt(language: Language?): String {
        val hint = when (language) {
            Language.HINDI -> "The speaker talks in Hindi, perhaps mixed with English."
            Language.ENGLISH -> "The speaker talks in English."
            null -> "The speaker talks in English or Hindi."
        }
        return "Transcribe the speech in this recording word for word. $hint " +
            "Write Hindi in Devanagari script and English in Latin script. " +
            "Reply with the transcript only, without quotes or notes. If there is no speech, reply with nothing."
    }

    fun sttRequest(wav: ByteArray, language: Language?): String = buildJsonObject {
        putJsonArray("contents") {
            addJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    addJsonObject { put("text", sttPrompt(language)) }
                    addJsonObject {
                        putJsonObject("inline_data") {
                            put("mime_type", "audio/wav")
                            put("data", Base64.getEncoder().encodeToString(wav))
                        }
                    }
                }
            }
        }
    }.toString()

    fun sttText(body: String): String {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return ""
        return candidateParts(root).mapNotNull { it.str("text") }.joinToString("").trim()
    }

    private fun candidateParts(root: JsonObject): List<JsonObject> {
        val first = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return emptyList()
        val parts = (first["content"] as? JsonObject)?.get("parts") as? JsonArray ?: return emptyList()
        return parts.mapNotNull { it as? JsonObject }
    }
}

private fun keyHeaders(key: () -> String?): Map<String, String> {
    val k = key()?.takeIf { it.isNotBlank() } ?: throw VoiceException(ErrorKind.AUTH, "No Gemini API key configured")
    return mapOf("x-goog-api-key" to k)
}

/** POSTs and returns the whole body, throwing [VoiceException] on an error reply. */
private suspend fun postAll(http: HttpTransport, url: String, key: () -> String?, json: String): String {
    val body = ByteArrayOutputStream()
    val reply = network { http.postStream(url, keyHeaders(key), json) { bytes, n -> body.write(bytes, 0, n) } }
    if (reply.status !in 200..299) throw GeminiErrors.fromHttp(reply.status, reply.body)
    return body.toString(Charsets.UTF_8.name())
}

/** Gemini speech: one sentence at a time, played as it arrives. [key] is read per request and never kept. */
class GeminiTts(
    private val http: HttpTransport,
    private val config: () -> GeminiVoiceConfig,
    private val key: () -> String?,
    private val sink: AudioSink,
    private val usage: UsageMeter
) : TtsProvider {
    override val name = "Gemini"

    override suspend fun speak(text: String, language: Language?, onAudioStart: () -> Unit) {
        val c = config()
        val body = postAll(http, GeminiProtocol.ttsUrl(c), key, GeminiProtocol.ttsRequest(c, text))
        val audio = GeminiProtocol.ttsAudio(body) ?: throw VoiceException(ErrorKind.UNKNOWN, "Gemini sent no audio")
        val pcm = Wav.decode(audio)
        if (pcm.samples.isEmpty()) throw VoiceException(ErrorKind.UNKNOWN, "Gemini sent empty audio")
        usage.addTts(text.length)
        var completed = false
        sink.start(pcm.sampleRate)
        try {
            onAudioStart()
            var at = 0
            while (at < pcm.samples.size) {
                val n = minOf(CHUNK, pcm.samples.size - at)
                sink.write(pcm.samples.copyOfRange(at, at + n), n)
                at += n
            }
            sink.drain()
            completed = true
        } finally {
            if (!completed) sink.stopNow()
        }
    }

    override fun stop() = sink.stopNow()

    private companion object { const val CHUNK = 9600 }
}

/**
 * Gemini transcription: listens on the phone until the person stops talking, then sends that one
 * recording to Gemini. Nothing is uploaded while nobody speaks.
 */
class GeminiStt(
    private val http: HttpTransport,
    private val config: () -> GeminiVoiceConfig,
    private val key: () -> String?,
    private val microphone: AudioSource,
    private val usage: UsageMeter,
    private val idleTimeoutMs: Long = 10_000,
    private val maxUtteranceMs: Long = 20_000,
    private val vadConfig: VadConfig = VadConfig()
) : SttProvider {
    override val name = "Gemini"

    override fun listen(language: Language?): Flow<SttEvent> = flow {
        keyHeaders(key) // no key: fail now, so the fallback listens instead
        val rate = microphone.sampleRate
        val vad = VoiceActivityDetector(vadConfig.copy(sampleRate = rate))
        val before = ArrayDeque<ShortArray>()
        val speech = ArrayList<ShortArray>()
        var beforeMs = 0L
        var waitedMs = 0L
        var spokenMs = 0L
        var started = false
        var done = false
        microphone.frames().takeWhile { !done }.collect { frame ->
            val ms = frame.size * 1000L / rate
            val event = vad.process(frame)
            if (!started) {
                before.addLast(frame); beforeMs += ms
                while (beforeMs > PRE_ROLL_MS && before.size > 1) beforeMs -= before.removeFirst().size * 1000L / rate
                waitedMs += ms
                if (event == VadEvent.SPEECH_START) {
                    started = true
                    speech.addAll(before); spokenMs = beforeMs
                } else if (waitedMs >= idleTimeoutMs) throw VoiceException(ErrorKind.NO_SPEECH, "No speech heard")
            } else {
                speech.add(frame); spokenMs += ms
                if (event == VadEvent.SPEECH_END || spokenMs >= maxUtteranceMs) done = true
            }
        }
        if (!started) throw VoiceException(ErrorKind.NO_SPEECH, "No speech heard")
        val c = config()
        val body = postAll(http, GeminiProtocol.sttUrl(c), key, GeminiProtocol.sttRequest(Wav.encode(speech, rate), language))
        usage.addStt(spokenMs)
        val text = GeminiProtocol.sttText(body)
        if (text.isBlank()) throw VoiceException(ErrorKind.NO_SPEECH, "No words recognised")
        emit(SttEvent.Final(text))
    }

    private companion object { const val PRE_ROLL_MS = 300L }
}
