package com.nexus.voice

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import java.io.IOException
import java.net.URLEncoder

object GeminiErrors {
    /** Maps Google's `{"error":{code,message,status}}` shape. */
    fun fromHttp(status: Int, body: String): VoiceException {
        val error = runCatching { Json.parseToJsonElement(body).jsonObject["error"] as? JsonObject }.getOrNull()
        val code = error.str("status").orEmpty()
        val message = error.str("message")
        val text = (message.orEmpty() + " " + body.take(400)).lowercase()
        val kind = when {
            status == 400 && ("api key" in text || "api_key_invalid" in text) -> ErrorKind.AUTH
            status == 401 -> ErrorKind.AUTH
            status == 403 -> ErrorKind.PERMISSION
            status == 429 && "quota" in text -> ErrorKind.QUOTA
            status == 429 || code == "RESOURCE_EXHAUSTED" -> ErrorKind.RATE_LIMIT
            status == 404 -> ErrorKind.NOT_FOUND
            status == 400 || status == 422 -> ErrorKind.BAD_REQUEST
            status >= 500 -> ErrorKind.SERVER
            else -> ErrorKind.UNKNOWN
        }
        return VoiceException(kind, "Gemini HTTP $status${message?.let { ": " + it.take(200) } ?: ""}")
    }
}

internal fun JsonObject?.str(key: String): String? = (this?.get(key) as? JsonPrimitive)?.contentOrNull

internal fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

internal inline fun <T> network(block: () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    throw VoiceException(ErrorKind.NETWORK, "Network error: ${e.javaClass.simpleName}", e)
}

/** Local session counters, estimates only. */
class UsageMeter {
    @Volatile var ttsCharacters = 0L
        private set
    @Volatile var sttMillis = 0L
        private set
    @Synchronized fun addTts(chars: Int) { ttsCharacters += chars }
    @Synchronized fun addStt(millis: Long) { sttMillis += millis }
}
