package com.nexus.visionos

import android.content.Context
import com.nexus.ai.AiProvider
import com.nexus.voice.GeminiVoiceConfig
import com.nexus.voice.Language

/** Non-secret preferences. Voice settings and AI model settings are independent. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private fun text(key: String, default: String = "") = prefs.getString(key, default) ?: default
    private fun save(key: String, value: String) = prefs.edit().putString(key, value).apply()

    init {
        // Settings of removed features: ElevenLabs voice and the custom AI address.
        prefs.edit().remove("voiceId").remove("voiceName").remove("ttsModel").remove("sttModel")
            .remove("llmBaseUrl").remove("llmModel").apply()
        if (text("language") !in setOf("auto", "en")) save("language", "auto")
    }

    /** One of [GeminiVoiceConfig.VOICES]. */
    var geminiVoice get() = text("geminiVoice", "Kore"); set(v) = save("geminiVoice", v)
    /** "auto" (the phone's) or "en". */
    var language get() = text("language", "auto"); set(v) = save("language", v)
    /** Gemini speech and transcription when a Gemini key is saved; otherwise the phone's own. */
    var cloudVoice get() = prefs.getBoolean("cloud", true); set(v) = prefs.edit().putBoolean("cloud", v).apply()
    var bargeIn get() = prefs.getBoolean("bargeIn", true); set(v) = prefs.edit().putBoolean("bargeIn", v).apply()
    /** Which AI service answers in text: "gemini" or "claude". */
    var aiProvider get() = text("aiProvider", "gemini"); set(v) = save("aiProvider", v)
    var geminiModel get() = text("geminiModel", AiProvider.GEMINI.defaultModel); set(v) = save("geminiModel", v)
    var claudeModel get() = text("claudeModel", AiProvider.CLAUDE.defaultModel); set(v) = save("claudeModel", v)

    val provider get() = AiProvider.of(aiProvider)

    fun modelFor(provider: AiProvider) = when (provider) {
        AiProvider.GEMINI -> geminiModel
        AiProvider.CLAUDE -> claudeModel
    }

    fun setModel(provider: AiProvider, model: String) = when (provider) {
        AiProvider.GEMINI -> geminiModel = model
        AiProvider.CLAUDE -> claudeModel = model
    }

    val selectedLanguage: Language?
        get() = Language.entries.firstOrNull { it.code == language }

    fun geminiVoiceConfig() = GeminiVoiceConfig(voice = geminiVoice)
}
