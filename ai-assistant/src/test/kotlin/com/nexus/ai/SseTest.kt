package com.nexus.ai

import org.junit.Assert.*
import org.junit.Test

class SseTest {
    @Test fun parsesDeltas() {
        assertEquals("أهلا", OpenAiProtocol.delta("""data: {"choices":[{"delta":{"content":"أهلا"}}]}"""))
        assertNull(OpenAiProtocol.delta("""data: {"choices":[{"delta":{"role":"assistant","content":null}}]}"""))
        assertNull(OpenAiProtocol.delta("data: [DONE]"))
        assertNull(OpenAiProtocol.delta(": keep-alive"))
        assertNull(OpenAiProtocol.delta("data: {broken"))
        assertTrue(OpenAiProtocol.isDone("data: [DONE]"))
    }

    @Test fun requiresHttps() {
        assertEquals("https://a.test/v1/chat/completions", OpenAiProtocol.endpoint("https://a.test/v1/"))
        assertThrows(IllegalArgumentException::class.java) { OpenAiProtocol.endpoint("http://a.test/v1") }
    }

    @Test fun conversationHistoryIsSentInOrderAndForgotten() {
        var time = 0L
        val memory = ConversationMemory(maxTurns = 2, forgetAfterMs = 100, now = { time })
        memory.add("a", "1"); memory.add("b", "2"); memory.add("c", "3"); memory.add("d", "")
        assertEquals(listOf("b", "c"), memory.history().map { it.user })
        val body = OpenAiProtocol.request("m", "next", "sys", memory.history())
        assertTrue(body.indexOf("\"b\"") < body.indexOf("\"c\"") && body.indexOf("\"c\"") < body.indexOf("\"next\""))
        time = 101
        assertTrue(memory.history().isEmpty())
    }

    @Test fun parsesClaudeStream() {
        assertEquals("Hi", AnthropicProtocol.delta("""data: {"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"Hi"}}"""))
        assertNull(AnthropicProtocol.delta("""data: {"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"hmm"}}"""))
        assertNull(AnthropicProtocol.delta("event: content_block_delta"))
        assertNull(AnthropicProtocol.delta("data: {broken"))
        assertEquals("refusal", AnthropicProtocol.stopReason("""data: {"type":"message_delta","delta":{"stop_reason":"refusal"}}"""))
        assertTrue(AnthropicProtocol.isDone("""data: {"type":"message_stop"}"""))
        assertEquals("Overloaded", AnthropicProtocol.error("""data: {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}"""))
    }

    @Test fun claudeRequestShape() {
        val body = kotlinx.serialization.json.Json.parseToJsonElement(
            AnthropicProtocol.request("claude-opus-5-5", "next", "sys", listOf(ChatTurn("a", "1"), ChatTurn("b", "")))
        ) as kotlinx.serialization.json.JsonObject
        assertEquals("\"sys\"", body["system"].toString())
        assertEquals("\"default\"", body["fallbacks"].toString())
        assertNull(body["thinking"])
        val messages = body["messages"] as kotlinx.serialization.json.JsonArray
        assertEquals(3, messages.size) // the empty cut-off answer is left out
        assertFalse(AnthropicProtocol.request("claude-haiku-5-5", "x").contains("fallbacks"))
    }

    @Test fun providersAndSpokenModels() {
        assertEquals(AiProvider.CLAUDE, AiProvider.of("claude"))
        assertEquals(AiProvider.GEMINI, AiProvider.of("custom"))
        assertEquals("claude-sonnet-5-5", AiProvider.CLAUDE.nextModel("claude-opus-5-5"))
        assertEquals("claude-opus-5-5", AiProvider.CLAUDE.nextModel("claude-fable-5-2"))
        assertEquals("Sonnet 5.5", AiProvider.modelLabel("claude-sonnet-5-5"))
        assertEquals("Gemini 3.8 Flash", AiProvider.modelLabel("gemini-3.8-flash"))
        assertEquals(AiProvider.CLAUDE to "claude-haiku-5-5", AiProvider.match("switch to Claude Haiku"))
        assertEquals(AiProvider.GEMINI to "gemini-3.5-flash-lite", AiProvider.match("use gemini flash lite"))
        assertEquals(AiProvider.GEMINI to "gemini-3.8-flash", AiProvider.match("use Gemini"))
        assertNull(AiProvider.match("open photos"))
    }

    @Test fun imagesGoBeforeTheQuestion() {
        val claude = AnthropicProtocol.request("claude-opus-5-5", "what is this?", jpegBase64 = "QUJD")
        assertTrue(claude.contains("\"media_type\":\"image/jpeg\"") && claude.indexOf("QUJD") < claude.indexOf("what is this?"))
        val gemini = OpenAiProtocol.request("gemini-3.8-flash", "what is this?", jpegBase64 = "QUJD")
        assertTrue(gemini.contains("data:image/jpeg;base64,QUJD") && gemini.indexOf("QUJD") < gemini.indexOf("what is this?"))
        assertFalse(OpenAiProtocol.request("m", "plain").contains("image_url"))
    }
}
