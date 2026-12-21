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
 * The AI model is configured separately from the voice provider. With no model configured
 * this is a clearly labelled echo test, never a fake AI answer.
 */
class LlmClient(
    private val client: OkHttpClient,
    private val settings: Settings,
    private val secrets: SecretStore,
    private val echoPrefix: () -> String
) {
    val configured get() = when (val p = settings.provider) {
        AiProvider.CUSTOM -> settings.llmBaseUrl.isNotBlank() && settings.llmModel.isNotBlank()
        else -> settings.modelFor(p).isNotBlank() && secrets.has(SecretStore.keyFor(p))
    }

    /** "Claude · Sonnet 5.5", for the Control Center and spoken confirmations. */
    val label get() = settings.provider.let { "${it.label} · ${AiProvider.modelLabel(settings.modelFor(it))}" }

    private val memory = ConversationMemory()

    /** Like [reply], but the model also sees the last few turns, including cut-off answers. */
    fun converse(userText: String): Flow<String> {
        if (!configured) return reply(userText)
        val answer = StringBuilder()
        return reply(userText, history = memory.history())
            .onEach { answer.append(it) }
            .onCompletion { memory.add(userText, answer.toString()) }
    }

    fun reply(
        userText: String, system: String = OpenAiProtocol.ASSISTANT_PROMPT, history: List<ChatTurn> = emptyList(),
        jpegBase64: String? = null
    ): Flow<String> {
        if (!configured) return flow { emit("${echoPrefix()} $userText") }
        val provider = settings.provider
        val model = settings.modelFor(provider)
        val key = secrets.get(SecretStore.keyFor(provider))
        return channelFlow {
            val request = if (provider == AiProvider.CLAUDE) {
                Request.Builder().url(AnthropicProtocol.ENDPOINT)
                    .post(AnthropicProtocol.request(model, userText, system, history, jpegBase64 = jpegBase64).toRequestBody(JSON))
                    .header("x-api-key", key ?: throw IOException("Add your Claude API key in Settings"))
                    .header("anthropic-version", AnthropicProtocol.VERSION)
                    .apply { if (AnthropicProtocol.usesFallback(model)) header("anthropic-beta", AnthropicProtocol.FALLBACK_BETA) }
                    .build()
            } else {
                val base = if (provider == AiProvider.GEMINI) AiProvider.GEMINI_BASE else settings.llmBaseUrl
                Request.Builder().url(OpenAiProtocol.endpoint(base))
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
