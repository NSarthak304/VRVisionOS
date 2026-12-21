package com.nexus.ai

import kotlinx.serialization.json.*

/** Claude Messages API wire format (streaming). */
object AnthropicProtocol {
    const val ENDPOINT = "https://api.anthropic.com/v1/messages"
    const val VERSION = "2023-06-01"
    /** Lets the server retry a declined request on a suitable model instead of failing. */
    const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
    private val FALLBACK_MODELS = setOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-fable-5-2")

    fun usesFallback(model: String) = model in FALLBACK_MODELS

    /**
     * One request body. Thinking is left at the model's default; effort is kept low because
     * answers are spoken or shown in a small window and should come back quickly.
     */
    fun request(
        model: String, userText: String, system: String = OpenAiProtocol.ASSISTANT_PROMPT,
        history: List<ChatTurn> = emptyList(), maxTokens: Int = 4096, effort: String = "low",
        jpegBase64: String? = null
    ): String = buildJsonObject {
        put("model", model)
        put("max_tokens", maxTokens)
        put("stream", true)
        put("system", system)
        putJsonObject("output_config") { put("effort", effort) }
        if (usesFallback(model)) put("fallbacks", "default")
        putJsonArray("messages") {
            for (turn in history.filter { it.assistant.isNotBlank() }) {
                addJsonObject { put("role", "user"); put("content", turn.user) }
                addJsonObject { put("role", "assistant"); put("content", turn.assistant) }
            }
            addJsonObject {
                put("role", "user")
                if (jpegBase64 == null) put("content", userText)
                else putJsonArray("content") {
                    addJsonObject {
                        put("type", "image")
                        putJsonObject("source") {
                            put("type", "base64"); put("media_type", "image/jpeg"); put("data", jpegBase64)
                        }
                    }
                    addJsonObject { put("type", "text"); put("text", userText) }
                }
            }
        }
    }.toString()

    private fun event(line: String): JsonObject? {
        if (!line.startsWith("data:")) return null
        return runCatching { Json.parseToJsonElement(line.removePrefix("data:").trim()) }.getOrNull() as? JsonObject
    }

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** Answer text carried by one server-sent-events line, or null. Thinking is never shown. */
    fun delta(line: String): String? {
        val root = event(line) ?: return null
        if (root.str("type") != "content_block_delta") return null
        val delta = root["delta"] as? JsonObject ?: return null
        if (delta.str("type") != "text_delta") return null
        return delta.str("text")?.ifEmpty { null }
    }

    /** The stop reason announced by a message_delta line, or null. */
    fun stopReason(line: String): String? {
        val root = event(line) ?: return null
        if (root.str("type") != "message_delta") return null
        return (root["delta"] as? JsonObject)?.str("stop_reason")
    }

    fun isDone(line: String) = event(line)?.str("type") == "message_stop"

    /** The message of an error event sent mid-stream, or null. */
    fun error(line: String): String? {
        val root = event(line) ?: return null
        if (root.str("type") != "error") return null
        return (root["error"] as? JsonObject)?.str("message") ?: "unknown error"
    }
}
