package com.nexus.visionos

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.nexus.ai.AiProvider
import com.nexus.visionos.phone.darkBars
import com.nexus.visionos.phone.toggle
import com.nexus.voice.GeminiVoiceConfig

class SettingsActivity : ComponentActivity() {
    private lateinit var settings: Settings
    private lateinit var secrets: SecretStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Blocks screenshots and recent-app previews of the key entry screen.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        darkBars()
        settings = Settings(this)
        secrets = SecretStore(this)

        setContentView(column {
            label(getString(R.string.voice_section), 20f)
            label(getString(R.string.voice_disclosure))
            check(R.string.use_gemini_voice, settings.cloudVoice) { settings.cloudVoice = it }
            check(R.string.barge_setting, settings.bargeIn) { settings.bargeIn = it }

            val voice = label()
            fun showVoice() { voice.text = getString(R.string.current_voice, settings.geminiVoice) }
            showVoice()
            button(getString(R.string.choose_voice)) {
                val voices = GeminiVoiceConfig.VOICES
                pick(voices) { settings.geminiVoice = voices[it]; showVoice() }
            }

            val language = label()
            val names = listOf(getString(R.string.lang_auto), "English", "हिन्दी")
            val codes = listOf("auto", "en", "hi")
            fun showLanguage() { language.text = getString(R.string.language, names[codes.indexOf(settings.language).coerceAtLeast(0)]) }
            showLanguage()
            button(getString(R.string.choose_language)) { pick(names) { settings.language = codes[it]; showLanguage() } }

            label(getString(R.string.llm_section), 20f)
            label(getString(R.string.ai_provider_note))
            val provider = label()
            fun showProvider() {
                val p = settings.provider
                provider.text = getString(R.string.ai_provider_now, p.label, AiProvider.modelLabel(settings.modelFor(p)).ifEmpty { "—" })
            }
            showProvider()
            button(getString(R.string.ai_choose_provider)) {
                val all = AiProvider.entries
                pick(all.map { it.label }) { settings.aiProvider = all[it].id; showProvider() }
            }
            button(getString(R.string.ai_choose_model)) {
                val p = settings.provider
                pick(p.models.map { "${AiProvider.modelLabel(it)}\n$it" }) { settings.setModel(p, p.models[it]); showProvider() }
            }
            label(getString(R.string.ai_gemini), 17f)
            keyEditor(SecretStore.GEMINI, R.string.ai_gemini_key)
            label(getString(R.string.ai_claude), 17f)
            label(getString(R.string.ai_claude_note))
            keyEditor(SecretStore.CLAUDE, R.string.ai_claude_key)

            button(getString(R.string.save), primary = true) { finish() }
        })
    }

    /** The stored key is never shown again; it can only be replaced or deleted. */
    private fun LinearLayout.keyEditor(name: String, title: Int) {
        val state = label()
        val input = EditText(context).also {
            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            it.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            it.isSaveEnabled = false
            styledInput(it)
            addView(it)
        }
        fun show() { state.text = getString(title) + ": " + getString(if (secrets.has(name)) R.string.key_saved else R.string.key_missing) }
        show()
        button(getString(R.string.save_key)) {
            val value = input.text.toString().trim()
            if (value.isNotEmpty()) {
                runCatching { secrets.put(name, value) }.onFailure { toast(getString(R.string.keystore_failed)) }
                input.setText("")
                show()
            }
        }
        button(getString(R.string.delete_key)) { secrets.delete(name); show() }
    }

    private fun LinearLayout.check(title: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        toggle(getString(title), null, value, onChange)
    }

    private fun pick(items: List<String>, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this).setItems(items.toTypedArray()) { _, i -> onPick(i) }.show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
