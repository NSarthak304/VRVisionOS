package com.nexus.visionos

import com.nexus.ai.AiProvider
import com.nexus.ai.AnthropicProtocol
import com.nexus.ai.ChatTurn
import com.nexus.ai.ConversationMemory
import com.nexus.ai.OpenAiProtocol
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Answers come from the provider chosen in Settings, with one rule: Claude answers in text only,
 * and only in the Work space. Spoken conversations, and everything outside Work, use Gemini.
 * With no key saved, the reply says how to set one up; it never pretends to be an AI answer.
 */
class LlmClient(
    private val client: OkHttpClient,
    private val settings: Settings,
    private val secrets: SecretStore,
    private val notSetUp: () -> String
) {
    /** Whether the Work space is the one in use. The phone screens have no spaces and count as Work. */
    var inWork: () -> Boolean = { true }

    /** The provider that answers a text request ([spoken] false) or a spoken one. */
    fun providerFor(spoken: Boolean = false, operator: Boolean = false): AiProvider {
        val chosen = settings.provider
        // Claude stays text-only: Gemini speaks. As the operator, Claude takes commands in every space,
        // spoken ones too, because Gemini has already turned the speech into text.
        if (chosen == AiProvider.CLAUDE && operator) return chosen
        return if (chosen == AiProvider.CLAUDE && (spoken || !inWork())) AiProvider.GEMINI else chosen
    }

    fun ready(spoken: Boolean = false, operator: Boolean = false) = providerFor(spoken, operator).let {
        settings.modelFor(it).isNotBlank() && secrets.has(SecretStore.keyFor(it))
    }

    /** Text answers can be set up. */
    val configured get() = ready(false)

    /** True when text answers come from Claude, which are shown and never spoken. */
    val textOnly get() = providerFor(false) == AiProvider.CLAUDE

    /** "Claude · Sonnet 5.5", for the Control Center and spoken confirmations. */
    val label get() = providerFor(false).let { "${it.label} · ${AiProvider.modelLabel(settings.modelFor(it))}" }

    private val memory = ConversationMemory()

    /** Like [reply], but the model also sees the last few turns, including cut-off answers. */
    fun converse(userText: String): Flow<String> {
        if (!ready(spoken = true)) return reply(userText, spoken = true)
        val answer = StringBuilder()
        return reply(userText, history = memory.history(), spoken = true)
            .onEach { answer.append(it) }
            .onCompletion { memory.add(userText, answer.toString()) }
    }

    fun reply(
        userText: String, system: String = OpenAiProtocol.ASSISTANT_PROMPT, history: List<ChatTurn> = emptyList(),
        jpegBase64: String? = null, spoken: Boolean = false, operator: Boolean = false, effort: String = "low"
    ): Flow<String> {
        if (!ready(spoken, operator)) return flow { emit(notSetUp()) }
        val provider = providerFor(spoken, operator)
        val model = settings.modelFor(provider)
        val key = secrets.get(SecretStore.keyFor(provider))
        return channelFlow {
            val request = if (provider == AiProvider.CLAUDE) {
                Request.Builder().url(AnthropicProtocol.ENDPOINT)
                    .post(AnthropicProtocol.request(model, userText, system, history, effort = effort, jpegBase64 = jpegBase64).toRequestBody(JSON))
                    .header("x-api-key", key ?: throw IOException("Add your Claude API key in Settings"))
                    .header("anthropic-version", AnthropicProtocol.VERSION)
                    .apply { if (AnthropicProtocol.usesFallback(model)) header("anthropic-beta", AnthropicProtocol.FALLBACK_BETA) }
                    .build()
            } else {
                Request.Builder().url(OpenAiProtocol.endpoint(AiProvider.GEMINI_BASE))
                    .post(OpenAiProtocol.request(model, userText, system, history, jpegBase64).toRequestBody(JSON))
                    .apply { key?.let { header("Authorization", "Bearer $it") } }
                    .build()
            }
            client.execute(request) { response ->
                if (!response.isSuccessful) throw IOException(failure(provider, response.code))
                val source = response.body?.source() ?: throw IOException("Empty AI response")
                var received = false
                var refused = false
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    currentCoroutineContext().ensureActive()
                    if (provider == AiProvider.CLAUDE) {
                        AnthropicProtocol.error(line)?.let { throw IOException("Claude: $it") }
                        if (AnthropicProtocol.stopReason(line) == "refusal") refused = true
                        if (AnthropicProtocol.isDone(line)) break
                        AnthropicProtocol.delta(line)?.let { received = true; send(it) }
                    } else {
                        if (OpenAiProtocol.isDone(line)) break
                        OpenAiProtocol.delta(line)?.let { received = true; send(it) }
                    }
                }
                if (refused && !received) throw IOException("${provider.label} declined to answer that")
                if (!received) throw IOException("The AI provider sent no streamed text")
            }
        }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)
    }

    private fun failure(provider: AiProvider, code: Int) = when (code) {
        401, 403 -> "${provider.label} rejected the API key (HTTP $code)"
        404 -> "${provider.label} does not know the model ${settings.modelFor(provider)}"
        429 -> "${provider.label} is rate limiting this key, try again shortly"
        else -> "AI provider returned HTTP $code"
    }

    private companion object { val JSON = "application/json".toMediaType() }
}
