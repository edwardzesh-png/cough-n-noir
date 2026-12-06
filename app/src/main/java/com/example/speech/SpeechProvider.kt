package com.example.speech

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class TranscriptSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("startMs", startMs)
        put("endMs", endMs)
        put("text", text)
    }

    companion object {
        fun listToJson(segments: List<TranscriptSegment>): String {
            val arr = JSONArray()
            segments.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String): List<TranscriptSegment> {
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { idx ->
                    val obj = arr.getJSONObject(idx)
                    TranscriptSegment(
                        startMs = obj.optLong("startMs", 0L),
                        endMs = obj.optLong("endMs", 0L),
                        text = obj.optString("text", "")
                    )
                }.filter { it.text.isNotBlank() }
            }.getOrElse { emptyList() }
        }
    }
}

data class SttRequest(
    val audioFile: File,
    val languageCode: String,
    val dictionaryTerms: List<String>,
    val segmentOffsetMs: Long = 0L
)

data class SttResult(
    val text: String,
    val detectedLanguage: String,
    val segments: List<TranscriptSegment>,
    val providerId: String
)

interface SpeechProvider {
    val id: String
    val displayName: String
    suspend fun transcribeFile(request: SttRequest): SttResult
    suspend fun testConnection(): Result<String>
}
