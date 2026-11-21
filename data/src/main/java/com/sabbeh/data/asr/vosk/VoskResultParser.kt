package com.sabbeh.data.asr.vosk

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Vosk returns JSON strings such as `{"partial":"…"}` and
 * `{"text":"…","result":[{"conf":0.9,"word":"…"}]}`. Parsing is defensive: a
 * malformed or empty result becomes an empty/null value instead of crashing a
 * live capture session.
 */
object VoskResultParser {
    data class Segment(val text: String, val confidence: Float?)

    fun partial(json: String): String = runCatching {
        Json.parseToJsonElement(json).jsonObject["partial"]?.jsonPrimitive?.content.orEmpty()
    }.getOrDefault("")

    fun final(json: String): Segment? = runCatching {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return null
        val text = root["text"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (text.isEmpty()) return null
        Segment(text = text, confidence = averageConfidence(root))
    }.getOrNull()

    private fun averageConfidence(root: JsonObject): Float? {
        val words = root["result"]?.jsonArray ?: return null
        val confidences = words.mapNotNull { word ->
            word.jsonObject["conf"]?.jsonPrimitive?.doubleOrNull?.toFloat()
        }
        return confidences.takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()
            ?.coerceIn(0f, 1f)
    }
}
