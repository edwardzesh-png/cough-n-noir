package com.example.speech

import android.util.Base64
import com.example.core.SttProviderKind
import com.example.settings.SettingsRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class CloudWhisperSpeechProvider(
    private val kind: SttProviderKind,
    private val settingsRepository: SettingsRepository,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) : SpeechProvider {

    override val id: String = kind.id
    override val displayName: String = when (kind) {
        SttProviderKind.OPENAI_WHISPER -> "OpenAI Whisper"
        SttProviderKind.GROQ_STT -> "Groq Whisper"
        SttProviderKind.GOOGLE_CLOUD_STT -> "Google Cloud STT"
        SttProviderKind.CUSTOM_STT -> "Custom STT Endpoint"
        else -> kind.name
    }

    override suspend fun transcribeFile(request: SttRequest): SttResult = withContext(Dispatchers.IO) {
        val apiKey = settingsRepository.secretVault.getSecret("api_key_${kind.id}")
        if (apiKey.isBlank()) {
            throw IllegalStateException("API key is missing for $displayName. Add it in Settings -> AI Providers.")
        }
        val cfg = settingsRepository.getProviderConfig(kind.id)
        if (kind == SttProviderKind.GOOGLE_CLOUD_STT) {
            return@withContext transcribeGoogleCloud(request, cfg.baseUrl, apiKey)
        }
        val endpoint = cfg.baseUrl.trimEnd('/') + "/audio/transcriptions"
        val promptHint = if (request.dictionaryTerms.isNotEmpty()) {
            request.dictionaryTerms.joinToString(", ")
        } else ""

        val bodyBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                request.audioFile.name,
                request.audioFile.asRequestBody("audio/wav".toMediaType())
            )
            .addFormDataPart("model", cfg.modelName.ifBlank { "whisper-1" })
            .addFormDataPart("response_format", "verbose_json")

        if (request.languageCode != "auto") {
            val iso2 = request.languageCode.substringBefore("-")
            bodyBuilder.addFormDataPart("language", iso2)
        }
        if (promptHint.isNotBlank()) {
            bodyBuilder.addFormDataPart("prompt", promptHint)
        }

        val httpReq = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyBuilder.build())
            .build()

        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("STT HTTP ${resp.code}: ${raw.take(240)}")
            }
            val json = JSONObject(raw)
            val text = json.optString("text", "").trim()
            val detectedLang = json.optString("language", request.languageCode)
            val segs = mutableListOf<TranscriptSegment>()
            val segArray = json.optJSONArray("segments")
            if (segArray != null) {
                for (i in 0 until segArray.length()) {
                    val item = segArray.getJSONObject(i)
                    val sMs = request.segmentOffsetMs + (item.optDouble("start", 0.0) * 1000.0).toLong()
                    val eMs = request.segmentOffsetMs + (item.optDouble("end", 0.0) * 1000.0).toLong()
                    val sText = item.optString("text", "").trim()
                    if (sText.isNotBlank()) {
                        segs.add(TranscriptSegment(sMs, eMs.coerceAtLeast(sMs + 200L), sText))
                    }
                }
            }
            if (segs.isEmpty() && text.isNotBlank()) {
                segs.add(TranscriptSegment(request.segmentOffsetMs, request.segmentOffsetMs + 1000L, text))
            }
            SttResult(
                text = text,
                detectedLanguage = detectedLang,
                segments = segs,
                providerId = id
            )
        }
    }

    private fun transcribeGoogleCloud(request: SttRequest, baseUrl: String, apiKey: String): SttResult {
        val audioB64 = Base64.encodeToString(request.audioFile.readBytes(), Base64.NO_WRAP)
        val lang = if (request.languageCode == "auto") "ru-RU" else request.languageCode
        val altLangs = listOf("be-BY", "uk-UA", "en-US", "pl-PL", "ru-RU").filter { it != lang }
        val payload = JSONObject().apply {
            put("config", JSONObject().apply {
                put("encoding", "LINEAR16")
                put("sampleRateHertz", 16000)
                put("languageCode", lang)
                put("alternativeLanguageCodes", JSONArray(altLangs))
                put("enableAutomaticPunctuation", true)
                put("enableWordTimeOffsets", true)
            })
            put("audio", JSONObject().apply {
                put("content", audioB64)
            })
        }
        val endpoint = baseUrl.trimEnd('/') + "/speech:recognize?key=$apiKey"
        val httpReq = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(httpReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Google Cloud STT HTTP ${resp.code}: ${raw.take(240)}")
            }
            val json = JSONObject(raw)
            val results = json.optJSONArray("results") ?: JSONArray()
            val fullText = StringBuilder()
            val segments = mutableListOf<TranscriptSegment>()
            for (i in 0 until results.length()) {
                val alts = results.getJSONObject(i).optJSONArray("alternatives") ?: continue
                if (alts.length() > 0) {
                    val best = alts.getJSONObject(0)
                    val transcript = best.optString("transcript", "").trim()
                    if (transcript.isNotBlank()) {
                        if (fullText.isNotEmpty()) fullText.append(" ")
                        fullText.append(transcript)
                        segments.add(
                            TranscriptSegment(
                                startMs = request.segmentOffsetMs + i * 3000L,
                                endMs = request.segmentOffsetMs + (i + 1) * 3000L,
                                text = transcript
                            )
                        )
                    }
                }
            }
            return SttResult(
                text = fullText.toString(),
                detectedLanguage = lang,
                segments = segments,
                providerId = id
            )
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = settingsRepository.secretVault.getSecret("api_key_${kind.id}")
            if (apiKey.isBlank()) throw IllegalStateException("API key not configured")
            val cfg = settingsRepository.getProviderConfig(kind.id)
            if (kind == SttProviderKind.GOOGLE_CLOUD_STT) {
                return@runCatching "Key configured for Google Cloud STT"
            }
            val req = Request.Builder()
                .url(cfg.baseUrl.trimEnd('/') + "/models")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                "Connected to $displayName (${cfg.modelName})"
            }
        }
    }
}
