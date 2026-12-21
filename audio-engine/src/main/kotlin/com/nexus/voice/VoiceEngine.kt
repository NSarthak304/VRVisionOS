package com.nexus.voice

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

/**
 * Turn coordinator. It knows nothing about any LLM: the reply is just a [Flow] of text
 * produced by [respond]. Call all public methods from the thread that owns [scope].
 */
class VoiceEngine(
    private val scope: CoroutineScope,
    private val stt: SttProvider,
    private val tts: TtsProvider,
    /** Emits once when the user talks over playback. Null disables voice barge-in. */
    private val bargeIn: (() -> Flow<Unit>)?,
    private val respond: (String) -> Flow<String>
) {
    private val _state = MutableStateFlow(VoiceState.IDLE)
    val state: StateFlow<VoiceState> = _state
    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript
    private val _reply = MutableStateFlow("")
    val reply: StateFlow<String> = _reply
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private var job: Job? = null

    private enum class Turn { REPLIED, INTERRUPTED, ENDED }

    /**
     * Starts one turn; in [continuous] mode it listens again after each reply, until the user says
     * goodbye or stays silent. Talking over a reply always opens a new turn, so the words that
     * interrupted it are answered.
     */
    fun start(language: Language?, continuous: Boolean = false): Job {
        val previous = job
        previous?.cancel()
        tts.stop()
        return scope.launch {
            previous?.join() // the microphone must be released before reopening it
            var followUp = false
            do {
                val result = turn(language, followUp, continuous)
                followUp = true
            } while (result == Turn.INTERRUPTED || continuous && result == Turn.REPLIED)
        }.also { job = it }
    }

    /** Stops speech, model streaming and recognition. */
    fun cancel() {
        job?.cancel()
        tts.stop()
        _state.value = VoiceState.IDLE
    }

    /** In a follow-up, one more try after silence, then the conversation ends quietly. */
    private suspend fun listen(language: Language?, followUp: Boolean): String {
        var silences = 0
        while (true) {
            try {
                var heard = ""
                stt.listen(language).collect {
                    when (it) {
                        is SttEvent.Partial -> _transcript.value = it.text
                        is SttEvent.Final -> { heard = it.text; _transcript.value = it.text }
                    }
                }
                return heard
            } catch (e: VoiceException) {
                if (!followUp || e.kind != ErrorKind.NO_SPEECH) throw e
                if (++silences >= 2) return ""
            }
        }
    }

    private suspend fun turn(language: Language?, followUp: Boolean, conversation: Boolean): Turn {
        _error.value = null
        // In a follow-up the last words stay up until new ones arrive.
        if (!followUp) { _reply.value = ""; _transcript.value = "" }
        try {
            _state.value = VoiceState.LISTENING
            val heard = listen(language, followUp)
            if (heard.isBlank() || (followUp || conversation) && isEndPhrase(heard)) {
                _state.value = VoiceState.IDLE
                return Turn.ENDED
            }
            _reply.value = ""
            _state.value = VoiceState.PROCESSING
            return if (speakReply(respond(heard), language)) {
                _state.value = VoiceState.INTERRUPTED
                Turn.INTERRUPTED
            } else {
                _state.value = VoiceState.IDLE
                Turn.REPLIED
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = e.message ?: e.javaClass.simpleName
            _state.value = if ((e as? VoiceException)?.kind == ErrorKind.NETWORK) VoiceState.OFFLINE else VoiceState.ERROR
            return Turn.ENDED
        }
    }

    /** Returns true when the user interrupted. */
    private suspend fun speakReply(text: Flow<String>, language: Language?): Boolean = coroutineScope {
        var interrupted = false
        var monitor: Job? = null
        val speaking = launch {
            val sentences = Channel<String>(capacity = 8)
            launch {
                val chunker = SentenceChunker()
                text.collect { delta ->
                    _reply.value += delta
                    chunker.push(delta).forEach { sentences.send(it) }
                }
                chunker.flush()?.let { sentences.send(it) }
                sentences.close()
            }
            for (sentence in sentences) {
                tts.speak(sentence, language) { _state.value = VoiceState.SPEAKING }
            }
        }
        if (bargeIn != null) {
            monitor = launch {
                state.first { it == VoiceState.SPEAKING }
                try {
                    bargeIn.invoke().first()
                    interrupted = true
                    speaking.cancel()
                    tts.stop()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Barge-in is optional; playback continues and tap-to-stop still works.
                    _error.value = "Voice interruption unavailable: ${e.message}"
                }
            }
        }
        speaking.join()
        monitor?.cancelAndJoin()
        interrupted
    }
}

private val END_PHRASES = setOf(
    "stop", "stop talking", "bye", "bye bye", "goodbye", "good bye", "thats all", "that is all", "end conversation", "stop listening",
    "बस", "बस करो", "बस इतना ही", "रुको", "चुप", "अलविदा", "बाय", "धन्यवाद बस", "सुनना बंद करो", "बातचीत बंद करो"
)

/** A whole sentence that ends a conversation, in English or Hindi. */
fun isEndPhrase(sentence: String): Boolean =
    sentence.lowercase().filter { it.isLetter() || it == ' ' || isMark(it) }.trim().replace(Regex(" +"), " ") in END_PHRASES

/** Hindi vowel signs are marks, not letters, and are part of the word. */
private fun isMark(c: Char) = Character.getType(c).let {
    it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt()
}
