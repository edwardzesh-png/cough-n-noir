package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build

enum class UiLanguage(val code: String, val displayName: String) {
    SYSTEM("system", "System"),
    BE("be", "Беларуская"),
    UK("uk", "Украiнская"),
    EN("en", "English"),
    PL("pl", "Polski"),
    RU("ru", "Русский")
}

enum class SpeechLanguage(val bcp47: String, val shortCode: String, val label: String) {
    AUTO("auto", "AUTO", "Auto"),
    BE("be-BY", "BE", "Беларуская"),
    UK("uk-UA", "UK", "Украiнская"),
    EN("en-US", "EN", "English"),
    PL("pl-PL", "PL", "Polski"),
    RU("ru-RU", "RU", "Русский")
}

enum class ProcessingLevel(val id: String) {
    MINIMAL("minimal"),
    BALANCED("balanced"),
    MAXIMUM("maximum")
}

enum class OperationMode(val id: String) {
    LOCAL_ONLY("local_only"),
    CLOUD("cloud"),
    HYBRID("hybrid")
}

enum class ThemeMode(val id: String, val labelRu: String) {
    SYSTEM("system", "Система"),
    LIGHT("light", "Светлая"),
    DARK("dark", "Тёмная")
}

enum class DesignStyle(
    val id: String,
    val title: String,
    val badge: String,
    val descRu: String,
    val cardRadiusDp: Float,
    val chipRadiusDp: Float,
    val borderWidthDp: Float,
    val elevationDp: Float,
    val defaultThemeMode: ThemeMode
) {
    OBSIDIAN_NEON(
        id = "obsidian_neon",
        title = "Obsidian Studio",
        badge = "Студия 2.0",
        descRu = "Тёмная премиальная студия с изумрудными, циановыми и фиолетовыми акцентами.",
        cardRadiusDp = 18f,
        chipRadiusDp = 12f,
        borderWidthDp = 1f,
        elevationDp = 4f,
        defaultThemeMode = ThemeMode.DARK
    ),
    MINIMALIST(
        id = "minimalist",
        title = "Paper Minimal",
        badge = "Editorial",
        descRu = "Светлый скандинавский минимализм без лишних теней и мягкая графитовая ночь.",
        cardRadiusDp = 12f,
        chipRadiusDp = 8f,
        borderWidthDp = 1f,
        elevationDp = 0f,
        defaultThemeMode = ThemeMode.LIGHT
    ),
    BRUTALIST(
        id = "brutalist",
        title = "Cyber Brutalism",
        badge = "2dp Бордеры",
        descRu = "Архитектурная сетка, чёткие углы 4dp, нулевые тени и выразительные рамки 2dp.",
        cardRadiusDp = 4f,
        chipRadiusDp = 4f,
        borderWidthDp = 2f,
        elevationDp = 0f,
        defaultThemeMode = ThemeMode.DARK
    ),
    PASTEL(
        id = "pastel",
        title = "Pale Mint",
        badge = "Mint & Peach",
        descRu = "Бледная мята и персик со свежими изумрудными контурами и мягкой глубиной.",
        cardRadiusDp = 16f,
        chipRadiusDp = 12f,
        borderWidthDp = 1.2f,
        elevationDp = 2f,
        defaultThemeMode = ThemeMode.LIGHT
    )
}

enum class HomeLayoutMode(val id: String, val labelRu: String) {
    BENTO("bento", "Bento Студия"),
    SEARCH_GRID("search_grid", "Поиск и Сетка"),
    COMPACT_TILES("compact_tiles", "Живые плитки")
}

enum class BackdropKind(val id: String, val labelRu: String) {
    NONE("none", "Без фона"),
    WET_CONCRETE("wet_concrete", "Мокрый бетон"),
    ASPHALT("asphalt", "Асфальт"),
    WINTER_GLASS("winter_glass", "Зимний пейзаж")
}

enum class GemmaBannerVariant(val id: String, val labelRu: String) {
    HUD("hud", "Джемма HUD"),
    NOIR("noir", "Джемма Noir")
}

enum class OutputFormat(val id: String) {
    MARKDOWN("markdown"),
    PLAIN_TEXT("plain_text")
}

enum class SttProviderKind(val id: String, val isCloud: Boolean) {
    ANDROID_SPEECH("android_speech", false),
    LOCAL_WHISPER("local_whisper", false),
    OPENAI_WHISPER("openai_whisper", true),
    GROQ_STT("groq_stt", true),
    GOOGLE_CLOUD_STT("google_cloud_stt", true),
    CUSTOM_STT("custom_stt", true)
}

enum class LlmProviderKind(
    val id: String,
    val displayName: String,
    val isCloud: Boolean,
    val isPaidOrKeyed: Boolean,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    FIREBASE_GEMINI(
        id = "firebase_gemini",
        displayName = "Google Gemini (Firebase AI)",
        isCloud = true,
        isPaidOrKeyed = false,
        defaultBaseUrl = "firebase://ai-logic",
        defaultModel = "gemini-4-hydrogen"
    ),
    LOCAL_RULE_ENGINE(
        id = "local_rules",
        displayName = "Local Offline Processor",
        isCloud = false,
        isPaidOrKeyed = false,
        defaultBaseUrl = "local://on-device",
        defaultModel = "autopen-local-formatter-v1"
    ),
    LOCAL_GGUF(
        id = "local_gguf",
        displayName = "Local GGUF (On-Device)",
        isCloud = false,
        isPaidOrKeyed = false,
        defaultBaseUrl = "local://gguf",
        defaultModel = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        isCloud = true,
        isPaidOrKeyed = true,
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "google/gemini-2.5-flash"
    ),
    GROQ(
        id = "groq",
        displayName = "Groq",
        isCloud = true,
        isPaidOrKeyed = true,
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile"
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        isCloud = true,
        isPaidOrKeyed = true,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini"
    ),
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic Claude",
        isCloud = true,
        isPaidOrKeyed = true,
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-haiku-latest"
    ),
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        isCloud = true,
        isPaidOrKeyed = true,
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat"
    ),
    OLLAMA(
        id = "ollama",
        displayName = "Ollama (LAN / Remote)",
        isCloud = false,
        isPaidOrKeyed = false,
        defaultBaseUrl = "http://192.168.1.100:11434/v1",
        defaultModel = "llama3.2"
    ),
    CUSTOM_OPENAI(
        id = "custom_openai",
        displayName = "Custom OpenAI-Compatible",
        isCloud = true,
        isPaidOrKeyed = true,
        defaultBaseUrl = "https://api.example.com/v1",
        defaultModel = "custom-model"
    )
}

enum class TtsProviderKind(val id: String, val displayName: String) {
    ANDROID_TTS("android_tts", "Android TTS"),
    GOOGLE_CLOUD_TTS("google_cloud_tts", "Google Cloud TTS"),
    LOCAL_PIPER("local_piper", "Piper Local TTS")
}

data class DeviceHardwareProfile(
    val abi: String,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val cpuCores: Int,
    val recommendedThreads: Int
) {
    companion object {
        fun inspect(context: Context): DeviceHardwareProfile {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalMb = memInfo.totalMem / (1024L * 1024L)
            val availMb = memInfo.availMem / (1024L * 1024L)
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
            val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }
            val recThreads = (cores / 2).coerceIn(2, 6)
            return DeviceHardwareProfile(
                abi = abi,
                totalRamMb = totalMb,
                availableRamMb = availMb,
                cpuCores = cores,
                recommendedThreads = recThreads
            )
        }
    }
}
