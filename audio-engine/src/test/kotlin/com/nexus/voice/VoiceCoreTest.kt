package com.nexus.voice

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

private class FakeHttp(
    var status: Int = 200, var body: String = "", var chunks: List<ByteArray> = emptyList(),
    var failure: IOException? = null, var gets: MutableList<String> = mutableListOf()
) : HttpTransport {
    var url = ""; var json = ""
    override suspend fun get(url: String, headers: Map<String, String>): HttpReply {
        failure?.let { throw it }
        this.url = url
        return HttpReply(status, if (gets.isEmpty()) body else gets.removeAt(0))
    }
    override suspend fun postStream(url: String, headers: Map<String, String>, json: String, onChunk: suspend (ByteArray, Int) -> Unit): HttpReply {
        failure?.let { throw it }
        this.url = url; this.json = json
        if (status == 200) chunks.forEach { onChunk(it, it.size) }
        return HttpReply(status, body)
    }
}

private class FakeSink : AudioSink {
    val written = mutableListOf<Byte>(); var stops = 0; var drained = false
    override fun start(sampleRate: Int) {}
    override suspend fun write(pcm: ByteArray, length: Int) { assertEquals(0, length % 2); written += pcm.take(length) }
    override suspend fun drain() { drained = true }
    override fun stopNow() { stops++ }
}

private class FakeTts(private val failure: VoiceException? = null, private val startFirst: Boolean = false, private val hang: Boolean = false) : TtsProvider {
    override val name = "fake"
    val spoken = mutableListOf<String>(); var stopped = false
    override suspend fun speak(text: String, language: Language?, onAudioStart: () -> Unit) {
        if (startFirst) onAudioStart()
        failure?.let { throw it }
        spoken += text
        onAudioStart()
        if (hang) awaitCancellation()
    }
    override fun stop() { stopped = true }
}

private class FakeStt(private val events: List<SttEvent> = emptyList(), private val failure: VoiceException? = null) : SttProvider {
    override val name = "fake"; var calls = 0
    override fun listen(language: Language?) = flow {
        calls++
        events.forEach { emit(it) }
        failure?.let { throw it }
    }
}

private val mic = object : AudioSource {
    override val sampleRate = 16000
    override fun frames() = flow { while (true) { emit(ShortArray(1600)); delay(5) } }
}
private val cfg = { GeminiVoiceConfig() }

class VoiceCoreTest {
    private fun kindOf(block: suspend () -> Unit): ErrorKind = runBlocking {
        try { block(); throw AssertionError("expected VoiceException") } catch (e: VoiceException) { e.kind }
    }

    @Test fun mapsGeminiErrors() {
        fun k(s: Int, body: String) = GeminiErrors.fromHttp(s, body).kind
        assertEquals(ErrorKind.AUTH, k(400, """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""))
        assertEquals(ErrorKind.BAD_REQUEST, k(400, """{"error":{"message":"bad audio"}}"""))
        assertEquals(ErrorKind.QUOTA, k(429, """{"error":{"message":"You exceeded your current quota","status":"RESOURCE_EXHAUSTED"}}"""))
        assertEquals(ErrorKind.RATE_LIMIT, k(429, "{}"))
        assertEquals(ErrorKind.PERMISSION, k(403, "{}"))
        assertEquals(ErrorKind.SERVER, k(503, "<html>"))
    }

    private fun wavBase64(rate: Int, vararg samples: Short) =
        java.util.Base64.getEncoder().encodeToString(Wav.encode(listOf(samples), rate))

    @Test fun wavRoundTripsAndRawPcmPassesThrough() {
        val pcm = Wav.decode(Wav.encode(listOf(shortArrayOf(0x0201, -2)), 22050))
        assertEquals(22050, pcm.sampleRate)
        assertEquals(listOf<Byte>(1, 2, -2, -1), pcm.samples.toList())
        assertEquals(24000, Wav.decode(byteArrayOf(5, 6)).sampleRate)
    }

    @Test fun ttsPlaysGeminiAudio() = runBlocking {
        val http = FakeHttp(chunks = listOf(
            """{"steps":[{"type":"model_output","content":[{"type":"audio","data":"${wavBase64(24000, 0x0201, 0x0403)}"}]}]}""".toByteArray()))
        val sink = FakeSink(); val usage = UsageMeter()
        GeminiTts(http, cfg, { "k" }, sink, usage).speak("Hello!", Language.ENGLISH) {}
        assertEquals(listOf<Byte>(1, 2, 3, 4), sink.written)
        assertTrue(sink.drained); assertEquals(6L, usage.ttsCharacters)
        assertTrue(http.url.endsWith("/v1beta/interactions"))
        assertTrue(http.json.contains("\"voice\":\"Kore\"") && http.json.contains("gemini-3.8-flash-tts"))
    }

    @Test fun ttsReadsOlderReplyShapeAndReportsErrors() = runBlocking {
        val raw = java.util.Base64.getEncoder().encodeToString(byteArrayOf(7, 8))
        val http = FakeHttp(chunks = listOf("""{"candidates":[{"content":{"parts":[{"inlineData":{"data":"$raw"}}]}}]}""".toByteArray()))
        val sink = FakeSink()
        GeminiTts(http, cfg, { "k" }, sink, UsageMeter()).speak("hi", null) {}
        assertEquals(listOf<Byte>(7, 8), sink.written)
        assertEquals(ErrorKind.AUTH, kindOf { GeminiTts(FakeHttp(), cfg, { null }, FakeSink(), UsageMeter()).speak("hi", null) {} })
        assertEquals(ErrorKind.NETWORK, kindOf { GeminiTts(FakeHttp(failure = IOException()), cfg, { "k" }, FakeSink(), UsageMeter()).speak("hi", null) {} })
    }

    private fun speechMic(quietFrames: Int, loudFrames: Int) = object : AudioSource {
        override val sampleRate = 16000
        override fun frames() = flow {
            repeat(quietFrames) { emit(tone(20)) }
            repeat(loudFrames) { emit(tone(8000)) }
            while (true) emit(tone(20))
        }
    }

    @Test fun sttSendsOneRecordingAfterSpeechEnds() = runBlocking {
        val http = FakeHttp(chunks = listOf("""{"candidates":[{"content":{"parts":[{"text":" open notes "}]}}]}""".toByteArray()))
        val usage = UsageMeter()
        val events = withTimeout(3000) { GeminiStt(http, cfg, { "k" }, speechMic(10, 40), usage).listen(Language.ENGLISH).toList() }
        assertEquals(listOf(SttEvent.Final("open notes")), events)
        assertTrue(http.url.endsWith("/v1beta/models/gemini-3.8-flash:generateContent"))
        assertTrue(http.json.contains("audio/wav") && http.json.contains("English"))
        assertTrue(usage.sttMillis > 0)
    }

    @Test fun sttSilenceUploadsNothing() {
        val http = FakeHttp()
        val stt = GeminiStt(http, cfg, { "k" }, speechMic(1_000_000, 0), UsageMeter(), idleTimeoutMs = 500)
        assertEquals(ErrorKind.NO_SPEECH, kindOf { withTimeout(3000) { stt.listen(null).toList() } })
        assertEquals("", http.url)
        assertEquals(ErrorKind.AUTH, kindOf { GeminiStt(http, cfg, { "" }, speechMic(0, 40), UsageMeter()).listen(null).toList() })
    }

    private fun tone(amplitude: Int) = ShortArray(320) { (if (it % 2 == 0) amplitude else -amplitude).toShort() }

    @Test fun vadHasAttackAndRelease() {
        val vad = VoiceActivityDetector()
        repeat(20) { assertNull(vad.process(tone(20))) }
        val loud = (1..10).mapNotNull { vad.process(tone(8000)) }
        assertEquals(listOf(VadEvent.SPEECH_START), loud)
        repeat(30) { assertNull(vad.process(tone(20))) } // 600 ms is shorter than release
        assertEquals(listOf(VadEvent.SPEECH_END), (1..10).mapNotNull { vad.process(tone(20)) })
    }

    @Test fun vadIgnoresShortClick() {
        val vad = VoiceActivityDetector(VadConfig.bargeIn())
        repeat(5) { assertNull(vad.process(tone(8000))) }
        repeat(10) { assertNull(vad.process(tone(20))) }
    }

    @Test fun ttsFallsBackOnQuotaAndStaysThere() = runBlocking {
        var now = 0L
        val health = CloudHealth { now }
        val primary = FakeTts(VoiceException(ErrorKind.QUOTA, "q")); val backup = FakeTts()
        val tts = FallbackTts(primary, backup, health, { true })
        tts.speak("one", null) {}; now = 1_000_000_000; tts.speak("two", null) {}
        assertEquals(listOf("one", "two"), backup.spoken); assertFalse(health.available())
        health.reset(); assertTrue(health.available())
    }

    @Test fun ttsDoesNotRepeatPartiallyPlayedSentence() = runBlocking {
        val backup = FakeTts()
        FallbackTts(FakeTts(VoiceException(ErrorKind.NETWORK, "n"), startFirst = true), backup, CloudHealth(), { true }).speak("one", null) {}
        assertTrue(backup.spoken.isEmpty())
    }

    @Test fun networkCooldownExpires() {
        var now = 0L
        val health = CloudHealth { now }
        health.record(VoiceException(ErrorKind.NETWORK, "n"))
        assertFalse(health.available()); now = 5_000; assertTrue(health.available())
    }

    @Test fun sttFallbackAndDisabledCloud() = runBlocking {
        val backup = FakeStt(listOf(SttEvent.Final("b")))
        val primary = FakeStt(failure = VoiceException(ErrorKind.AUTH, "a"))
        assertEquals(listOf(SttEvent.Final("b")), FallbackStt(primary, backup, CloudHealth(), { true }).listen(null).toList())
        val unused = FakeStt()
        FallbackStt(unused, backup, CloudHealth(), { false }).listen(null).toList()
        assertEquals(0, unused.calls)
    }

    @Test fun sttMidSentenceFailureSurfaces() {
        val primary = FakeStt(listOf(SttEvent.Partial("he")), VoiceException(ErrorKind.NETWORK, "n"))
        assertEquals(ErrorKind.NETWORK, kindOf { FallbackStt(primary, FakeStt(), CloudHealth(), { true }).listen(null).toList() })
    }

    @Test fun chunksSentencesAndDecimals() {
        val c = SentenceChunker()
        assertEquals(emptyList<String>(), c.push("The value is 3."))
        assertEquals(listOf("The value is 3.14 today."), c.push("14 today. The weather"))
        assertEquals(listOf("The weather is very nice!"), c.push(" is very nice! Okay"))
        assertEquals("Okay", c.flush()); assertNull(c.flush())
        val long = SentenceChunker(maxChars = 30).push("word ".repeat(20))
        assertTrue(long.isNotEmpty() && long.all { it.length <= 30 })
    }

    @Test fun engineCompletesTurn() = runBlocking {
        val tts = FakeTts()
        val engine = VoiceEngine(this, FakeStt(listOf(SttEvent.Final("hi"))), tts, null) { flowOf("Hello there friend. ", "Bye now") }
        engine.start(Language.ENGLISH)
        coroutineContext[Job]!!.children.toList().joinAll()
        assertEquals(listOf("Hello there friend.", "Bye now"), tts.spoken)
        assertEquals(VoiceState.IDLE, engine.state.value)
    }

    @Test fun engineBargeInStopsSpeechAndModel() = runBlocking {
        val tts = FakeTts(hang = true)
        var modelCancelled = false
        val once = object : SttProvider {
            override val name = "once"
            var calls = 0
            override fun listen(language: Language?) = flow<SttEvent> {
                if (calls++ == 0) emit(SttEvent.Final("hi")) else awaitCancellation()
            }
        }
        val engine = VoiceEngine(this, once, tts, { flow { delay(30); emit(Unit) } }) {
            flow {
                try { emit("This is a long answer. "); awaitCancellation() } finally { modelCancelled = true }
            }
        }
        engine.start(null)
        // After stopping the reply the engine goes back to listening for what interrupted it.
        withTimeout(3000) { while (once.calls < 2) delay(5) }
        assertEquals(VoiceState.LISTENING, engine.state.value)
        assertTrue(tts.stopped && modelCancelled)
        engine.cancel()
    }

    @Test fun engineReportsOffline() = runBlocking {
        val engine = VoiceEngine(this, FakeStt(failure = VoiceException(ErrorKind.NETWORK, "down")), FakeTts(), null) { emptyFlow() }
        engine.start(null)
        withTimeout(3000) { engine.state.first { it == VoiceState.OFFLINE } }
        assertEquals("down", engine.error.value)
    }

    private fun scripted(vararg turns: Any) = object : SttProvider {
        override val name = "script"
        var calls = 0
        override fun listen(language: Language?) = flow<SttEvent> {
            when (val next = turns.getOrNull(calls++) ?: VoiceException(ErrorKind.NO_SPEECH, "quiet")) {
                is VoiceException -> throw next
                else -> emit(SttEvent.Final(next as String))
            }
        }
    }

    @Test fun interruptionIsAnsweredEvenOutsideConversationMode() = runBlocking {
        val asked = mutableListOf<String>()
        var interrupts = 0
        val engine = VoiceEngine(
            this, scripted("first", "second"), FakeTts(),
            { flow { if (interrupts++ == 0) emit(Unit) else awaitCancellation() } }
        ) { heard ->
            asked += heard
            flow { emit("A long enough answer here. "); if (asked.size == 1) awaitCancellation() }
        }
        withTimeout(3000) { engine.start(null).join() }
        assertEquals(listOf("first", "second"), asked)
        assertEquals(VoiceState.IDLE, engine.state.value)
    }

    @Test fun conversationEndsOnGoodbyeOrSilenceWithoutError() = runBlocking {
        for (ending in listOf<Array<Any>>(arrayOf("hi", "Goodbye!"), arrayOf("hi", "That is all."), arrayOf("hi"))) {
            val asked = mutableListOf<String>()
            val engine = VoiceEngine(this, scripted(*ending), FakeTts(), null) { asked += it; flowOf("Sure thing, here it is.") }
            withTimeout(3000) { engine.start(null, continuous = true).join() }
            assertEquals(listOf("hi"), asked)
            assertEquals(VoiceState.IDLE, engine.state.value)
            assertNull(engine.error.value)
        }
    }

    @Test fun oneSilenceKeepsTheConversationOpen() = runBlocking {
        val asked = mutableListOf<String>()
        val engine = VoiceEngine(this, scripted("one", VoiceException(ErrorKind.NO_SPEECH, "q"), "two"), FakeTts(), null) {
            asked += it; flowOf("Sure thing, here it is.")
        }
        withTimeout(3000) { engine.start(null, continuous = true).join() }
        assertEquals(listOf("one", "two"), asked)
    }

    @Test fun endPhrasesAreWholeSentencesOnly() {
        assertTrue(isEndPhrase(" Stop. ")); assertTrue(isEndPhrase("That's all")); assertTrue(isEndPhrase("Bye bye!"))
        assertFalse(isEndPhrase("stop the video")); assertFalse(isEndPhrase("bye to the old window"))
    }

    @Test fun bargeInIgnoresTheReplyItHearsAtTheStartButNotALouderVoice() {
        val vad = VoiceActivityDetector(VadConfig.bargeIn())
        // Echo of the reply at about -35 dB, then the user, much louder.
        assertTrue((1..80).mapNotNull { vad.process(tone(580)) }.isEmpty())
        assertEquals(listOf(VadEvent.SPEECH_START), (1..20).mapNotNull { vad.process(tone(9000)) })
    }
}
