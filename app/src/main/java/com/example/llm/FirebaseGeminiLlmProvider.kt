package com.example.llm

import android.util.Log
import com.example.core.LlmProviderKind
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class FirebaseGeminiLlmProvider : LlmProvider {
    override val id: String = LlmProviderKind.FIREBASE_GEMINI.id
    override val displayName: String = LlmProviderKind.FIREBASE_GEMINI.displayName
    override val isCloud: Boolean = true
    override val isPaidOrKeyed: Boolean = false

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String?,
        temperature: Float,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            this.temperature = temperature
            this.maxOutputTokens = maxTokens.coerceAtLeast(1024)
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemPrompt?.takeIf { it.isNotBlank() }?.let { sys ->
            content { text(sys) }
        }
    )

    private val defaultPrimaryModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, null, 0.3f, 4096)
    }

    private val defaultFallbackModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, null, 0.3f, 4096)
    }

    override fun generateStream(request: LlmRequest): Flow<LlmStreamEvent> = flow {
        val primary = buildModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            request.systemPrompt,
            request.temperature,
            request.maxTokens
        )
        val fallback = buildModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            request.systemPrompt,
            request.temperature,
            request.maxTokens
        )

        var usedModel = PRIMARY_MODEL
        val fullText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val acc = StringBuilder()
                primary.generateContentStream(request.userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(LlmStreamEvent.Delta(acc.toString()))
                    }
                }
                acc.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
            usedModel = FALLBACK_MODEL
            streamFallback(fallback, request.userPrompt) { emit(LlmStreamEvent.Delta(it)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model transient failure; failing over", e)
            usedModel = FALLBACK_MODEL
            streamFallback(fallback, request.userPrompt) { emit(LlmStreamEvent.Delta(it)) }
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        emit(LlmStreamEvent.Completed(fullText.trim(), usedModel, id))
    }

    private suspend fun streamFallback(
        fallback: GenerativeModel,
        prompt: String,
        onDelta: suspend (String) -> Unit
    ): String = withTimeout(FALLBACK_TIMEOUT_MS) {
        val acc = StringBuilder()
        fallback.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                acc.append(delta)
                onDelta(acc.toString())
            }
        }
        acc.toString()
    }

    override suspend fun generate(request: LlmRequest): Pair<String, String> {
        var resultText = ""
        var usedModel = PRIMARY_MODEL
        generateStream(request).collect { evt ->
            if (evt is LlmStreamEvent.Completed) {
                resultText = evt.fullText
                usedModel = evt.modelUsed
            }
        }
        return resultText to usedModel
    }

    suspend fun transcribeAudioFile(
        audioFile: File,
        mimeType: String,
        languageHint: String,
        dictionaryTerms: List<String>
    ): String {
        val bytes = audioFile.readBytes()
        require(bytes.size <= 18 * 1024 * 1024) { "Audio segment exceeds 18MB inline limit." }
        val dictLine = if (dictionaryTerms.isNotEmpty()) {
            " Preserve exact terms/names: ${dictionaryTerms.joinToString(", ")}."
        } else ""
        val prompt = content {
            inlineData(bytes, mimeType)
            text(
                "Transcribe this speech accurately with punctuation. " +
                    "Language hint: $languageHint (may contain mixed Russian, English, Polish, Ukrainian).$dictLine " +
                    "Return ONLY the verbatim transcription."
            )
        }
        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                defaultPrimaryModel.generateContent(prompt).text.orEmpty().trim()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            withTimeout(FALLBACK_TIMEOUT_MS) {
                defaultFallbackModel.generateContent(prompt).text.orEmpty().trim()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            withTimeout(FALLBACK_TIMEOUT_MS) {
                defaultFallbackModel.generateContent(prompt).text.orEmpty().trim()
            }
        }
    }

    override suspend fun testConnection(): Result<String> = runCatching {
        val resp = withTimeout(15_000L) {
            defaultFallbackModel.generateContent("Reply with OK.")
        }
        val text = resp.text.orEmpty().trim()
        if (text.isBlank()) throw IllegalStateException("Empty Gemini test response")
        "Firebase AI Logic connected ($PRIMARY_MODEL -> $FALLBACK_MODEL)"
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    companion object {
        private const val TAG = "FirebaseGeminiLlm"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
