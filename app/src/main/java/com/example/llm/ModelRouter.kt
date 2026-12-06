package com.example.llm

import com.example.core.LlmProviderKind
import com.example.core.OperationMode
import com.example.database.StyleEntity
import com.example.settings.AutoPenSettings
import com.example.settings.SettingsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class ModelRouter(
    private val settingsRepository: SettingsRepository,
    val firebaseGemini: FirebaseGeminiLlmProvider,
    val localEngine: LocalRuleAndPromptEngine
) {
    private val providerCache: Map<LlmProviderKind, LlmProvider> = mapOf(
        LlmProviderKind.FIREBASE_GEMINI to firebaseGemini,
        LlmProviderKind.LOCAL_RULE_ENGINE to localEngine,
        LlmProviderKind.LOCAL_GGUF to localEngine,
        LlmProviderKind.OPENROUTER to OpenAiCompatibleLlmProvider(LlmProviderKind.OPENROUTER, settingsRepository),
        LlmProviderKind.GROQ to OpenAiCompatibleLlmProvider(LlmProviderKind.GROQ, settingsRepository),
        LlmProviderKind.OPENAI to OpenAiCompatibleLlmProvider(LlmProviderKind.OPENAI, settingsRepository),
        LlmProviderKind.ANTHROPIC to OpenAiCompatibleLlmProvider(LlmProviderKind.ANTHROPIC, settingsRepository),
        LlmProviderKind.DEEPSEEK to OpenAiCompatibleLlmProvider(LlmProviderKind.DEEPSEEK, settingsRepository),
        LlmProviderKind.OLLAMA to OpenAiCompatibleLlmProvider(LlmProviderKind.OLLAMA, settingsRepository),
        LlmProviderKind.CUSTOM_OPENAI to OpenAiCompatibleLlmProvider(LlmProviderKind.CUSTOM_OPENAI, settingsRepository)
    )

    fun providerFor(kind: LlmProviderKind): LlmProvider = providerCache[kind] ?: localEngine

    fun processTextStream(
        rawTranscript: String,
        style: StyleEntity,
        dictionaryTerms: List<String>
    ): Flow<LlmStreamEvent> = flow {
        val settings = settingsRepository.currentSettings()
        val (sys, usr) = PromptBuilder.buildRewritePrompts(
            rawTranscript = rawTranscript,
            style = style,
            sourceLanguage = settings.sourceLanguage.bcp47,
            targetLanguage = settings.targetLanguage.bcp47,
            processingLevel = settings.processingLevel,
            outputFormat = settings.outputFormat,
            dictionaryTerms = dictionaryTerms,
            toneOverride = settings.toneOverride,
            lengthOverride = settings.lengthOverride,
            detailOverride = settings.detailOverride,
            personalSample = settings.personalWritingSample
        )

        if (settings.operationMode == OperationMode.LOCAL_ONLY) {
            val offline = localEngine.processOffline(
                rawTranscript, style, settings.processingLevel, settings.outputFormat, dictionaryTerms
            )
            emit(LlmStreamEvent.Delta(offline))
            emit(LlmStreamEvent.Completed(offline, LlmProviderKind.LOCAL_RULE_ENGINE.defaultModel, LlmProviderKind.LOCAL_RULE_ENGINE.id))
            return@flow
        }

        val primary = resolveAuthorizedProvider(settings.primaryLlm, settings)
        val cfg = settingsRepository.getProviderConfig(primary.id)
        val req = LlmRequest(sys, usr, cfg.temperature, cfg.maxTokens)

        if (primary.isCloud && !checkDailyQuota()) {
            throw IllegalStateException("Daily cloud AI request limit (${settings.dailyRequestLimit}) reached. Switch to Local mode or raise limit in Settings.")
        }

        try {
            primary.generateStream(req).collect { emit(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (primaryErr: Exception) {
            if (!settings.allowFallback) throw primaryErr
            val fallback = resolveAuthorizedProvider(settings.fallbackLlm, settings)
            // Never silently fall back to a paid provider if primary was free/local
            if (fallback.isPaidOrKeyed && !primary.isPaidOrKeyed) {
                throw primaryErr
            }
            if (fallback.id == primary.id) throw primaryErr
            if (fallback.id == LlmProviderKind.LOCAL_RULE_ENGINE.id) {
                val offline = localEngine.processOffline(
                    rawTranscript, style, settings.processingLevel, settings.outputFormat, dictionaryTerms
                )
                emit(LlmStreamEvent.Delta(offline))
                emit(LlmStreamEvent.Completed(offline, "${LlmProviderKind.LOCAL_RULE_ENGINE.defaultModel} (fallback)", fallback.id))
            } else {
                fallback.generateStream(req).collect { emit(it) }
            }
        }
    }

    suspend fun runDirectPrompt(
        systemPrompt: String,
        userPrompt: String
    ): Pair<String, String> {
        val settings = settingsRepository.currentSettings()
        if (settings.operationMode == OperationMode.LOCAL_ONLY) {
            return localEngine.generate(LlmRequest(systemPrompt, userPrompt))
        }
        val primary = resolveAuthorizedProvider(settings.primaryLlm, settings)
        if (primary.isCloud && !checkDailyQuota()) {
            throw IllegalStateException("Daily cloud AI request limit reached.")
        }
        val cfg = settingsRepository.getProviderConfig(primary.id)
        return try {
            primary.generate(LlmRequest(systemPrompt, userPrompt, cfg.temperature, cfg.maxTokens))
        } catch (e: CancellationException) {
            throw e
        } catch (err: Exception) {
            if (!settings.allowFallback) throw err
            val fallback = resolveAuthorizedProvider(settings.fallbackLlm, settings)
            if (fallback.isPaidOrKeyed && !primary.isPaidOrKeyed) throw err
            fallback.generate(LlmRequest(systemPrompt, userPrompt, cfg.temperature, cfg.maxTokens))
        }
    }

    private fun resolveAuthorizedProvider(kind: LlmProviderKind, settings: AutoPenSettings): LlmProvider {
        val candidate = providerFor(kind)
        if (candidate.isCloud && !settings.cloudConsentGranted) {
            throw IllegalStateException("Cloud transmission disabled by privacy settings.")
        }
        if (settings.forbidPaidProviders && candidate.isPaidOrKeyed) {
            throw IllegalStateException("Paid providers are blocked by Privacy Policy toggle.")
        }
        return candidate
    }

    private suspend fun checkDailyQuota(): Boolean {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return settingsRepository.incrementRequestCounter(todayKey)
    }
}
