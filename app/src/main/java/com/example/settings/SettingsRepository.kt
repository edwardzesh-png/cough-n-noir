package com.example.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.BackdropKind
import com.example.core.DesignStyle
import com.example.core.GemmaBannerVariant
import com.example.core.HomeLayoutMode
import com.example.core.KeystoreSecretVault
import com.example.core.LlmProviderKind
import com.example.core.OperationMode
import com.example.core.OutputFormat
import com.example.core.ProcessingLevel
import com.example.core.SpeechLanguage
import com.example.core.SttProviderKind
import com.example.core.ThemeMode
import com.example.core.TtsProviderKind
import com.example.core.UiLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.autoPenDataStore by preferencesDataStore(name = "autopen_prefs")

data class ProviderEndpointConfig(
    val providerId: String,
    val baseUrl: String,
    val modelName: String,
    val temperature: Float = 0.3f,
    val maxTokens: Int = 2048,
    val enabled: Boolean = true
)

data class RecoveryDraft(
    val audioPath: String,
    val partialTranscript: String,
    val startedAt: Long,
    val durationMs: Long
)

data class AutoPenSettings(
    val uiLanguage: UiLanguage = UiLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val fontScale: Float = 1.0f,
    val operationMode: OperationMode = OperationMode.CLOUD,
    val sttProvider: SttProviderKind = SttProviderKind.ANDROID_SPEECH,
    val primaryLlm: LlmProviderKind = LlmProviderKind.FIREBASE_GEMINI,
    val fallbackLlm: LlmProviderKind = LlmProviderKind.LOCAL_RULE_ENGINE,
    val allowFallback: Boolean = true,
    val forbidPaidProviders: Boolean = false,
    val cloudConsentGranted: Boolean = true,
    val dailyRequestLimit: Int = 250,
    val requestsTodayCount: Int = 0,
    val requestsDateKey: String = "",
    val saveSourceAudio: Boolean = true,
    val useBluetoothMic: Boolean = true,
    val sourceLanguage: SpeechLanguage = SpeechLanguage.AUTO,
    val targetLanguage: SpeechLanguage = SpeechLanguage.RU,
    val selectedStyleId: String = "smart_dictation",
    val processingLevel: ProcessingLevel = ProcessingLevel.BALANCED,
    val outputFormat: OutputFormat = OutputFormat.MARKDOWN,
    val toneOverride: String = "",
    val lengthOverride: String = "",
    val detailOverride: String = "",
    val personalWritingSample: String = "",
    val ttsProvider: TtsProviderKind = TtsProviderKind.ANDROID_TTS,
    val ttsSpeechRate: Float = 1.0f,
    val ttsVoiceName: String = "",
    val localThreads: Int = 4,
    val localMaxRamMb: Int = 1536,
    val autoExportNewNotes: Boolean = false,
    val autoExportIntegration: String = "WEBHOOK",
    val telegramChatId: String = "",
    val webhookUrl: String = "",
    val obsidianVaultLabel: String = "",
    val notionDatabaseId: String = "",
    val googleDriveFolder: String = "",
    val mcpEnabled: Boolean = false,
    val mcpPort: Int = 8765,
    val mcpAllowWrites: Boolean = false,
    val floatingButtonEnabled: Boolean = true,
    val floatingButtonX: Int = 24,
    val floatingButtonY: Int = 340,
    val selectedBackdrop: BackdropKind = BackdropKind.WINTER_GLASS,
    val selectedGemmaBanner: GemmaBannerVariant = GemmaBannerVariant.HUD,
    val liquidGlassOpacity: Float = 0.76f,
    val liquidGlassBlurDp: Float = 12f,
    val designStyle: DesignStyle = DesignStyle.OBSIDIAN_NEON,
    val chromePaletteId: String? = null,
    val homeLayoutMode: HomeLayoutMode = HomeLayoutMode.BENTO,
    val appLockEnabled: Boolean = true,
    val autoTriggerBiometric: Boolean = true,
    val cloudSyncEnabled: Boolean = true
)

class SettingsRepository(
    context: Context,
    val secretVault: KeystoreSecretVault
) {
    private val dataStore = context.applicationContext.autoPenDataStore

    val settingsFlow: Flow<AutoPenSettings> = dataStore.data.map { prefs ->
        AutoPenSettings(
            uiLanguage = UiLanguage.entries.firstOrNull { it.code == prefs[KEY_UI_LANG] } ?: UiLanguage.SYSTEM,
            themeMode = ThemeMode.entries.firstOrNull { it.id == prefs[KEY_THEME_MODE] } ?: ThemeMode.DARK,
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
            fontScale = prefs[KEY_FONT_SCALE] ?: 1.0f,
            operationMode = OperationMode.entries.firstOrNull { it.id == prefs[KEY_OP_MODE] } ?: OperationMode.CLOUD,
            sttProvider = SttProviderKind.entries.firstOrNull { it.id == prefs[KEY_STT_PROVIDER] } ?: SttProviderKind.ANDROID_SPEECH,
            primaryLlm = LlmProviderKind.entries.firstOrNull { it.id == prefs[KEY_PRIMARY_LLM] } ?: LlmProviderKind.FIREBASE_GEMINI,
            fallbackLlm = LlmProviderKind.entries.firstOrNull { it.id == prefs[KEY_FALLBACK_LLM] } ?: LlmProviderKind.LOCAL_RULE_ENGINE,
            allowFallback = prefs[KEY_ALLOW_FALLBACK] ?: true,
            forbidPaidProviders = prefs[KEY_FORBID_PAID] ?: false,
            cloudConsentGranted = prefs[KEY_CLOUD_CONSENT] ?: true,
            dailyRequestLimit = prefs[KEY_DAILY_LIMIT] ?: 250,
            requestsTodayCount = prefs[KEY_REQUESTS_TODAY] ?: 0,
            requestsDateKey = prefs[KEY_REQUESTS_DATE] ?: "",
            saveSourceAudio = prefs[KEY_SAVE_AUDIO] ?: true,
            useBluetoothMic = prefs[KEY_USE_BT_MIC] ?: true,
            sourceLanguage = SpeechLanguage.entries.firstOrNull { it.bcp47 == prefs[KEY_SRC_LANG] } ?: SpeechLanguage.AUTO,
            targetLanguage = SpeechLanguage.entries.firstOrNull { it.bcp47 == prefs[KEY_TGT_LANG] } ?: SpeechLanguage.RU,
            selectedStyleId = prefs[KEY_STYLE_ID] ?: "smart_dictation",
            processingLevel = ProcessingLevel.entries.firstOrNull { it.id == prefs[KEY_PROC_LEVEL] } ?: ProcessingLevel.BALANCED,
            outputFormat = OutputFormat.entries.firstOrNull { it.id == prefs[KEY_OUT_FORMAT] } ?: OutputFormat.MARKDOWN,
            toneOverride = prefs[KEY_TONE_OVERRIDE] ?: "",
            lengthOverride = prefs[KEY_LEN_OVERRIDE] ?: "",
            detailOverride = prefs[KEY_DETAIL_OVERRIDE] ?: "",
            personalWritingSample = prefs[KEY_WRITING_SAMPLE] ?: "",
            ttsProvider = TtsProviderKind.entries.firstOrNull { it.id == prefs[KEY_TTS_PROVIDER] } ?: TtsProviderKind.ANDROID_TTS,
            ttsSpeechRate = prefs[KEY_TTS_RATE] ?: 1.0f,
            ttsVoiceName = prefs[KEY_TTS_VOICE] ?: "",
            localThreads = prefs[KEY_LOCAL_THREADS] ?: 4,
            localMaxRamMb = prefs[KEY_LOCAL_RAM_MB] ?: 1536,
            autoExportNewNotes = prefs[KEY_AUTO_EXPORT] ?: false,
            autoExportIntegration = prefs[KEY_AUTO_EXPORT_TARGET] ?: "WEBHOOK",
            telegramChatId = prefs[KEY_TELEGRAM_CHAT_ID] ?: "",
            webhookUrl = prefs[KEY_WEBHOOK_URL] ?: "",
            obsidianVaultLabel = prefs[KEY_OBSIDIAN_VAULT] ?: "",
            notionDatabaseId = prefs[KEY_NOTION_DB] ?: "",
            googleDriveFolder = prefs[KEY_GDRIVE_FOLDER] ?: "",
            mcpEnabled = prefs[KEY_MCP_ENABLED] ?: false,
            mcpPort = prefs[KEY_MCP_PORT] ?: 8765,
            mcpAllowWrites = prefs[KEY_MCP_ALLOW_WRITES] ?: false,
            floatingButtonEnabled = prefs[KEY_FLOATING_BTN_ENABLED] ?: true,
            floatingButtonX = prefs[KEY_FLOATING_BTN_X] ?: 24,
            floatingButtonY = prefs[KEY_FLOATING_BTN_Y] ?: 340,
            selectedBackdrop = BackdropKind.entries.firstOrNull { it.id == prefs[KEY_BACKDROP] } ?: BackdropKind.WINTER_GLASS,
            selectedGemmaBanner = GemmaBannerVariant.entries.firstOrNull { it.id == prefs[KEY_GEMMA_BANNER] } ?: GemmaBannerVariant.HUD,
            liquidGlassOpacity = prefs[KEY_LIQUID_GLASS_OPACITY] ?: 0.76f,
            liquidGlassBlurDp = prefs[KEY_LIQUID_GLASS_BLUR_DP] ?: 12f,
            designStyle = DesignStyle.entries.firstOrNull { it.id == prefs[KEY_DESIGN_STYLE] } ?: DesignStyle.OBSIDIAN_NEON,
            chromePaletteId = prefs[KEY_CHROME_PALETTE_ID]?.takeIf { it.isNotBlank() },
            homeLayoutMode = HomeLayoutMode.entries.firstOrNull { it.id == prefs[KEY_HOME_LAYOUT_MODE] } ?: HomeLayoutMode.BENTO,
            appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: true,
            autoTriggerBiometric = prefs[KEY_AUTO_BIOMETRIC] ?: true,
            cloudSyncEnabled = prefs[KEY_CLOUD_SYNC_ENABLED] ?: true
        )
    }

    val recoveryDraftFlow: Flow<RecoveryDraft?> = dataStore.data.map { prefs ->
        val path = prefs[KEY_DRAFT_AUDIO].orEmpty()
        val text = prefs[KEY_DRAFT_TRANSCRIPT].orEmpty()
        if (path.isBlank() && text.isBlank()) null
        else RecoveryDraft(
            audioPath = path,
            partialTranscript = text,
            startedAt = prefs[KEY_DRAFT_STARTED_AT] ?: 0L,
            durationMs = prefs[KEY_DRAFT_DURATION_MS] ?: 0L
        )
    }

    suspend fun currentSettings(): AutoPenSettings = settingsFlow.first()

    suspend fun update(block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit { block(it) }
    }

    suspend fun setUiLanguage(lang: UiLanguage) = update { it[KEY_UI_LANG] = lang.code }
    suspend fun setThemeMode(mode: ThemeMode) = update { it[KEY_THEME_MODE] = mode.id }
    suspend fun setDynamicColor(enabled: Boolean) = update { it[KEY_DYNAMIC_COLOR] = enabled }
    suspend fun setFontScale(scale: Float) = update { it[KEY_FONT_SCALE] = scale.coerceIn(0.85f, 1.4f) }
    suspend fun setOperationMode(mode: OperationMode) = update { it[KEY_OP_MODE] = mode.id }
    suspend fun setSttProvider(kind: SttProviderKind) = update { it[KEY_STT_PROVIDER] = kind.id }
    suspend fun setPrimaryLlm(kind: LlmProviderKind) = update { it[KEY_PRIMARY_LLM] = kind.id }
    suspend fun setFallbackLlm(kind: LlmProviderKind) = update { it[KEY_FALLBACK_LLM] = kind.id }
    suspend fun setAllowFallback(allow: Boolean) = update { it[KEY_ALLOW_FALLBACK] = allow }
    suspend fun setForbidPaidProviders(forbid: Boolean) = update { it[KEY_FORBID_PAID] = forbid }
    suspend fun setCloudConsent(granted: Boolean) = update { it[KEY_CLOUD_CONSENT] = granted }
    suspend fun setDailyRequestLimit(limit: Int) = update { it[KEY_DAILY_LIMIT] = limit.coerceIn(1, 10000) }
    suspend fun setSaveSourceAudio(save: Boolean) = update { it[KEY_SAVE_AUDIO] = save }
    suspend fun setUseBluetoothMic(use: Boolean) = update { it[KEY_USE_BT_MIC] = use }
    suspend fun setSourceLanguage(lang: SpeechLanguage) = update { it[KEY_SRC_LANG] = lang.bcp47 }
    suspend fun setTargetLanguage(lang: SpeechLanguage) = update { it[KEY_TGT_LANG] = lang.bcp47 }
    suspend fun setSelectedStyleId(styleId: String) = update { it[KEY_STYLE_ID] = styleId }
    suspend fun setProcessingLevel(level: ProcessingLevel) = update { it[KEY_PROC_LEVEL] = level.id }
    suspend fun setOutputFormat(format: OutputFormat) = update { it[KEY_OUT_FORMAT] = format.id }
    suspend fun setPersonalWritingSample(sample: String) = update { it[KEY_WRITING_SAMPLE] = sample }
    suspend fun setResultStyleOverrides(tone: String, length: String, detail: String) = update {
        it[KEY_TONE_OVERRIDE] = tone
        it[KEY_LEN_OVERRIDE] = length
        it[KEY_DETAIL_OVERRIDE] = detail
    }
    suspend fun setTtsConfig(provider: TtsProviderKind, rate: Float, voice: String) = update {
        it[KEY_TTS_PROVIDER] = provider.id
        it[KEY_TTS_RATE] = rate.coerceIn(0.5f, 2.0f)
        it[KEY_TTS_VOICE] = voice
    }
    suspend fun setLocalResourceLimits(threads: Int, ramMb: Int) = update {
        it[KEY_LOCAL_THREADS] = threads.coerceIn(1, 8)
        it[KEY_LOCAL_RAM_MB] = ramMb.coerceIn(512, 6144)
    }
    suspend fun setIntegrationSettings(
        autoExport: Boolean,
        target: String,
        telegramChatId: String,
        webhookUrl: String,
        obsidianVault: String,
        notionDb: String,
        gdriveFolder: String
    ) = update {
        it[KEY_AUTO_EXPORT] = autoExport
        it[KEY_AUTO_EXPORT_TARGET] = target
        it[KEY_TELEGRAM_CHAT_ID] = telegramChatId
        it[KEY_WEBHOOK_URL] = webhookUrl
        it[KEY_OBSIDIAN_VAULT] = obsidianVault
        it[KEY_NOTION_DB] = notionDb
        it[KEY_GDRIVE_FOLDER] = gdriveFolder
    }

    suspend fun setMcpConfig(enabled: Boolean, port: Int) = update {
        it[KEY_MCP_ENABLED] = enabled
        it[KEY_MCP_PORT] = port.coerceIn(1024, 65535)
    }

    suspend fun setFloatingButtonEnabled(enabled: Boolean) = update {
        it[KEY_FLOATING_BTN_ENABLED] = enabled
    }

    suspend fun setFloatingButtonPosition(x: Int, y: Int) = update {
        it[KEY_FLOATING_BTN_X] = x
        it[KEY_FLOATING_BTN_Y] = y
    }

    suspend fun setSelectedBackdrop(kind: BackdropKind) = update { it[KEY_BACKDROP] = kind.id }
    suspend fun setSelectedGemmaBanner(variant: GemmaBannerVariant) = update { it[KEY_GEMMA_BANNER] = variant.id }
    suspend fun setLiquidGlassOpacity(opacity: Float) = update { it[KEY_LIQUID_GLASS_OPACITY] = opacity.coerceIn(0.45f, 0.94f) }
    suspend fun setLiquidGlassBlurDp(blurDp: Float) = update { it[KEY_LIQUID_GLASS_BLUR_DP] = blurDp.coerceIn(0f, 28f) }
    suspend fun setDesignStyle(style: DesignStyle) = update { it[KEY_DESIGN_STYLE] = style.id }
    suspend fun setChromePaletteId(paletteId: String?) = update {
        if (paletteId.isNullOrBlank()) it.remove(KEY_CHROME_PALETTE_ID) else it[KEY_CHROME_PALETTE_ID] = paletteId
    }
    suspend fun setHomeLayoutMode(mode: HomeLayoutMode) = update { it[KEY_HOME_LAYOUT_MODE] = mode.id }
    suspend fun setAppLockEnabled(enabled: Boolean) = update { it[KEY_APP_LOCK_ENABLED] = enabled }
    suspend fun setAutoTriggerBiometric(enabled: Boolean) = update { it[KEY_AUTO_BIOMETRIC] = enabled }
    suspend fun setCloudSyncEnabled(enabled: Boolean) = update { it[KEY_CLOUD_SYNC_ENABLED] = enabled }

    suspend fun getProviderConfig(providerId: String): ProviderEndpointConfig {
        val prefs = dataStore.data.first()
        val raw = prefs[KEY_PROVIDER_CONFIGS].orEmpty()
        val defLlm = LlmProviderKind.entries.firstOrNull { it.id == providerId }
        val defaultUrl = defLlm?.defaultBaseUrl ?: when (providerId) {
            SttProviderKind.OPENAI_WHISPER.id -> "https://api.openai.com/v1"
            SttProviderKind.GROQ_STT.id -> "https://api.groq.com/openai/v1"
            SttProviderKind.GOOGLE_CLOUD_STT.id -> "https://speech.googleapis.com/v1"
            else -> ""
        }
        val defaultModel = defLlm?.defaultModel ?: when (providerId) {
            SttProviderKind.OPENAI_WHISPER.id -> "whisper-1"
            SttProviderKind.GROQ_STT.id -> "whisper-large-v3-turbo"
            else -> ""
        }
        if (raw.isBlank()) {
            return ProviderEndpointConfig(providerId, defaultUrl, defaultModel)
        }
        return runCatching {
            val root = JSONObject(raw)
            val obj = root.optJSONObject(providerId) ?: return ProviderEndpointConfig(providerId, defaultUrl, defaultModel)
            ProviderEndpointConfig(
                providerId = providerId,
                baseUrl = obj.optString("baseUrl", defaultUrl).ifBlank { defaultUrl },
                modelName = obj.optString("modelName", defaultModel).ifBlank { defaultModel },
                temperature = obj.optDouble("temperature", 0.3).toFloat(),
                maxTokens = obj.optInt("maxTokens", 2048),
                enabled = obj.optBoolean("enabled", true)
            )
        }.getOrElse { ProviderEndpointConfig(providerId, defaultUrl, defaultModel) }
    }

    suspend fun saveProviderConfig(config: ProviderEndpointConfig, apiKey: String?) {
        if (apiKey != null) {
            secretVault.putSecret("api_key_${config.providerId}", apiKey)
        }
        update { prefs ->
            val root = runCatching {
                JSONObject(prefs[KEY_PROVIDER_CONFIGS].orEmpty())
            }.getOrElse { JSONObject() }
            val obj = JSONObject().apply {
                put("baseUrl", config.baseUrl.trim())
                put("modelName", config.modelName.trim())
                put("temperature", config.temperature.toDouble())
                put("maxTokens", config.maxTokens)
                put("enabled", config.enabled)
            }
            root.put(config.providerId, obj)
            prefs[KEY_PROVIDER_CONFIGS] = root.toString()
        }
    }

    suspend fun incrementRequestCounter(todayKey: String): Boolean {
        var allowed = true
        update { prefs ->
            val limit = prefs[KEY_DAILY_LIMIT] ?: 250
            val savedDate = prefs[KEY_REQUESTS_DATE] ?: ""
            val current = if (savedDate == todayKey) (prefs[KEY_REQUESTS_TODAY] ?: 0) else 0
            if (current >= limit) {
                allowed = false
            } else {
                prefs[KEY_REQUESTS_DATE] = todayKey
                prefs[KEY_REQUESTS_TODAY] = current + 1
            }
        }
        return allowed
    }

    suspend fun saveRecoveryDraft(audioPath: String, transcript: String, startedAt: Long, durationMs: Long) = update {
        it[KEY_DRAFT_AUDIO] = audioPath
        it[KEY_DRAFT_TRANSCRIPT] = transcript
        it[KEY_DRAFT_STARTED_AT] = startedAt
        it[KEY_DRAFT_DURATION_MS] = durationMs
    }

    suspend fun clearRecoveryDraft() = update {
        it.remove(KEY_DRAFT_AUDIO)
        it.remove(KEY_DRAFT_TRANSCRIPT)
        it.remove(KEY_DRAFT_STARTED_AT)
        it.remove(KEY_DRAFT_DURATION_MS)
    }

    suspend fun clearAllPreferences() {
        secretVault.clearAll()
        dataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_UI_LANG = stringPreferencesKey("ui_lang")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        private val KEY_OP_MODE = stringPreferencesKey("op_mode")
        private val KEY_STT_PROVIDER = stringPreferencesKey("stt_provider")
        private val KEY_PRIMARY_LLM = stringPreferencesKey("primary_llm")
        private val KEY_FALLBACK_LLM = stringPreferencesKey("fallback_llm")
        private val KEY_ALLOW_FALLBACK = booleanPreferencesKey("allow_fallback")
        private val KEY_FORBID_PAID = booleanPreferencesKey("forbid_paid")
        private val KEY_CLOUD_CONSENT = booleanPreferencesKey("cloud_consent")
        private val KEY_DAILY_LIMIT = intPreferencesKey("daily_limit")
        private val KEY_REQUESTS_TODAY = intPreferencesKey("requests_today")
        private val KEY_REQUESTS_DATE = stringPreferencesKey("requests_date")
        private val KEY_SAVE_AUDIO = booleanPreferencesKey("save_audio")
        private val KEY_USE_BT_MIC = booleanPreferencesKey("use_bt_mic")
        private val KEY_SRC_LANG = stringPreferencesKey("src_lang")
        private val KEY_TGT_LANG = stringPreferencesKey("tgt_lang")
        private val KEY_STYLE_ID = stringPreferencesKey("style_id")
        private val KEY_PROC_LEVEL = stringPreferencesKey("proc_level")
        private val KEY_OUT_FORMAT = stringPreferencesKey("out_format")
        private val KEY_TONE_OVERRIDE = stringPreferencesKey("tone_override")
        private val KEY_LEN_OVERRIDE = stringPreferencesKey("len_override")
        private val KEY_DETAIL_OVERRIDE = stringPreferencesKey("detail_override")
        private val KEY_WRITING_SAMPLE = stringPreferencesKey("writing_sample")
        private val KEY_TTS_PROVIDER = stringPreferencesKey("tts_provider")
        private val KEY_TTS_RATE = floatPreferencesKey("tts_rate")
        private val KEY_TTS_VOICE = stringPreferencesKey("tts_voice")
        private val KEY_LOCAL_THREADS = intPreferencesKey("local_threads")
        private val KEY_LOCAL_RAM_MB = intPreferencesKey("local_ram_mb")
        private val KEY_AUTO_EXPORT = booleanPreferencesKey("auto_export")
        private val KEY_AUTO_EXPORT_TARGET = stringPreferencesKey("auto_export_target")
        private val KEY_TELEGRAM_CHAT_ID = stringPreferencesKey("telegram_chat_id")
        private val KEY_WEBHOOK_URL = stringPreferencesKey("webhook_url")
        private val KEY_OBSIDIAN_VAULT = stringPreferencesKey("obsidian_vault")
        private val KEY_NOTION_DB = stringPreferencesKey("notion_db")
        private val KEY_GDRIVE_FOLDER = stringPreferencesKey("gdrive_folder")
        private val KEY_MCP_ENABLED = booleanPreferencesKey("mcp_enabled")
        private val KEY_MCP_PORT = intPreferencesKey("mcp_port")
        private val KEY_MCP_ALLOW_WRITES = booleanPreferencesKey("mcp_allow_writes")
        private val KEY_PROVIDER_CONFIGS = stringPreferencesKey("provider_configs")
        private val KEY_DRAFT_AUDIO = stringPreferencesKey("draft_audio")
        private val KEY_DRAFT_TRANSCRIPT = stringPreferencesKey("draft_transcript")
        private val KEY_DRAFT_STARTED_AT = longPreferencesKey("draft_started_at")
        private val KEY_DRAFT_DURATION_MS = longPreferencesKey("draft_duration_ms")
        private val KEY_FLOATING_BTN_ENABLED = booleanPreferencesKey("floating_btn_enabled")
        private val KEY_FLOATING_BTN_X = intPreferencesKey("floating_btn_x")
        private val KEY_FLOATING_BTN_Y = intPreferencesKey("floating_btn_y")
        private val KEY_BACKDROP = stringPreferencesKey("selected_backdrop")
        private val KEY_GEMMA_BANNER = stringPreferencesKey("selected_gemma_banner")
        private val KEY_LIQUID_GLASS_OPACITY = floatPreferencesKey("liquid_glass_opacity")
        private val KEY_LIQUID_GLASS_BLUR_DP = floatPreferencesKey("liquid_glass_blur_dp")
        private val KEY_DESIGN_STYLE = stringPreferencesKey("design_style")
        private val KEY_CHROME_PALETTE_ID = stringPreferencesKey("chrome_palette_id")
        private val KEY_HOME_LAYOUT_MODE = stringPreferencesKey("home_layout_mode")
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_AUTO_BIOMETRIC = booleanPreferencesKey("auto_biometric")
        private val KEY_CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
    }
}
