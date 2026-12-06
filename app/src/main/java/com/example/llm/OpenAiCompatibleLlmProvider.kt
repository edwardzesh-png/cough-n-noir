package com.example.llm

import com.example.core.LlmProviderKind
import com.example.settings.SettingsRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class OpenAiCompatibleLlmProvider(
    private val kind: LlmProviderKind,
    private val settingsRepository: SettingsRepository,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) : LlmProvider {

    override val id: String = kind.id
    override val displayName: String = kind.displayName
    override val isCloud: Boolean = kind.isCloud
    override val isPaidOrKeyed: Boolean = kind.isPaidOrKeyed

    override fun generateStream(request: LlmRequest): Flow<LlmStreamEvent> = flow {
        val (text, model) = generate(request)
        emit(LlmStreamEvent.Delta(text))
        emit(LlmStreamEvent.Completed(text, model, id))
    }.flowOn(Dispatchers.IO)

    override suspend fun generate(request: LlmRequest): Pair<String, String> = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.getProviderConfig(kind.id)
        val apiKey = settingsRepository.secretVault.getSecret("api_key_${kind.id}")
        if (kind.isPaidOrKeyed && apiKey.isBlank()) {
            throw IllegalStateException("API key is required for $displayName. Set it in Settings -> AI Providers.")
        }

        if (kind == LlmProviderKind.ANTHROPIC) {
            return@withContext callAnthropic(cfg.baseUrl, cfg.modelName, apiKey, request)
        }

        val endpoint = cfg.baseUrl.trimEnd('/') + "/chat/completions"
        val messages = JSONArray().apply {
            if (request.systemPrompt.isNotBlank()) {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", request.systemPrompt)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", request.userPrompt)
            })
        }
        val payload = JSONObject().apply {
            put("model", cfg.modelName)
            put("messages", messages)
            put("temperature", cfg.temperature.toDouble())
            put("max_tokens", cfg.maxTokens)
        }

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))

        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }
        if (kind == LlmProviderKind.OPENROUTER) {
            reqBuilder.addHeader("X-Title", "AutoPen Android")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("$displayName HTTP ${resp.code}: ${raw.take(260)}")
            }
            val json = JSONObject(raw)
            val choices = json.optJSONArray("choices")
            val content = choices
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                .orEmpty()
                .trim()
            if (content.isBlank()) {
                throw IOException("$displayName returned an empty completion.")
            }
            val actualModel = json.optString("model", cfg.modelName)
            content to actualModel
        }
    }

    private fun callAnthropic(
        baseUrl: String,
        modelName: String,
        apiKey: String,
        request: LlmRequest
    ): Pair<String, String> {
        val endpoint = baseUrl.trimEnd('/') + "/messages"
        val payload = JSONObject().apply {
            put("model", modelName)
            put("max_tokens", request.maxTokens)
            put("temperature", request.temperature.toDouble())
            if (request.systemPrompt.isNotBlank()) {
                put("system", request.systemPrompt)
            }
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", request.userPrompt)
                })
            })
        }
        val req = Request.Builder()
            .url(endpoint)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Anthropic HTTP ${resp.code}: ${raw.take(260)}")
            }
            val json = JSONObject(raw)
            val contentArr = json.optJSONArray("content")
            val text = (0 until (contentArr?.length() ?: 0))
                .mapNotNull { contentArr?.optJSONObject(it)?.optString("text") }
                .joinToString("\n")
                .trim()
            if (text.isBlank()) throw IOException("Anthropic returned an empty message.")
            return text to json.optString("model", modelName)
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = settingsRepository.getProviderConfig(kind.id)
            val apiKey = settingsRepository.secretVault.getSecret("api_key_${kind.id}")
            if (kind.isPaidOrKeyed && apiKey.isBlank()) {
                throw IllegalStateException("API key is empty")
            }
            if (kind == LlmProviderKind.ANTHROPIC) {
                val (_, model) = generate(LlmRequest("Respond with OK", "OK", 0f, 16))
                return@runCatching "Connected to Anthropic ($model)"
            }
            val url = if (kind == LlmProviderKind.OLLAMA) {
                cfg.baseUrl.trimEnd('/').removeSuffix("/v1") + "/api/tags"
            } else {
                cfg.baseUrl.trimEnd('/') + "/models"
            }
            val builder = Request.Builder().url(url).get()
            if (apiKey.isNotBlank()) builder.addHeader("Authorization", "Bearer $apiKey")
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                "Connected to $displayName (${cfg.modelName})"
            }
        }
    }
}
