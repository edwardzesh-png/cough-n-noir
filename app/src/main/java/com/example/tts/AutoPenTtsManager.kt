package com.example.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import com.example.core.TtsProviderKind
import com.example.settings.SettingsRepository
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class TtsVoiceInfo(
    val id: String,
    val label: String,
    val locale: String
)

interface TtsProvider {
    val state: StateFlow<TtsPlaybackState>
    fun speak(text: String, speechRate: Float, voiceName: String)
    fun pause()
    fun resume()
    fun stop()
    suspend fun exportToAudioFile(text: String, speechRate: Float, voiceName: String): Result<File>
    fun availableVoices(): List<TtsVoiceInfo>
}

enum class TtsStatus { IDLE, SPEAKING, PAUSED }

data class TtsPlaybackState(
    val status: TtsStatus = TtsStatus.IDLE,
    val activeProvider: TtsProviderKind = TtsProviderKind.ANDROID_TTS,
    val lastError: String? = null
)

class AutoPenTtsManager(
    context: Context,
    private val settingsRepository: SettingsRepository
) : TtsProvider {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(TtsPlaybackState())
    override val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    private var androidTts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingChunks: List<String> = emptyList()
    private var currentIndex = 0
    private var activeRate = 1.0f
    private var activeVoice = ""

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    init {
        androidTts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (_state.value.status == TtsStatus.SPEAKING) {
                            currentIndex++
                            if (currentIndex < pendingChunks.size) {
                                speakCurrentChunk()
                            } else {
                                _state.value = _state.value.copy(status = TtsStatus.IDLE)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(status = TtsStatus.IDLE, lastError = "TTS playback error")
                    }
                })
            }
        }
    }

    override fun speak(text: String, speechRate: Float, voiceName: String) {
        if (!ttsReady || text.isBlank()) return
        activeRate = speechRate.coerceIn(0.5f, 2.0f)
        activeVoice = voiceName
        pendingChunks = text.split(Regex("(?<=[.!?\\n])\\s+")).filter { it.isNotBlank() }.ifEmpty { listOf(text) }
        currentIndex = 0
        applyVoiceAndRate(activeRate, activeVoice)
        _state.value = _state.value.copy(status = TtsStatus.SPEAKING, lastError = null)
        speakCurrentChunk()
    }

    override fun pause() {
        if (_state.value.status == TtsStatus.SPEAKING) {
            androidTts?.stop()
            _state.value = _state.value.copy(status = TtsStatus.PAUSED)
        }
    }

    override fun resume() {
        if (_state.value.status == TtsStatus.PAUSED && currentIndex < pendingChunks.size) {
            applyVoiceAndRate(activeRate, activeVoice)
            _state.value = _state.value.copy(status = TtsStatus.SPEAKING)
            speakCurrentChunk()
        }
    }

    override fun stop() {
        androidTts?.stop()
        pendingChunks = emptyList()
        currentIndex = 0
        _state.value = _state.value.copy(status = TtsStatus.IDLE)
    }

    override fun availableVoices(): List<TtsVoiceInfo> {
        if (!ttsReady) return emptyList()
        return androidTts?.voices?.map { v ->
            TtsVoiceInfo(v.name, "${v.locale.displayLanguage} (${v.name.takeLast(10)})", v.locale.toLanguageTag())
        }?.sortedBy { it.locale } ?: emptyList()
    }

    override suspend fun exportToAudioFile(text: String, speechRate: Float, voiceName: String): Result<File> =
        withContext(Dispatchers.IO) {
            val settings = settingsRepository.currentSettings()
            if (settings.ttsProvider == TtsProviderKind.GOOGLE_CLOUD_TTS) {
                return@withContext exportGoogleCloudTts(text, speechRate)
            }
            if (!ttsReady) return@withContext Result.failure(IllegalStateException("Android TTS not initialized"))
            val ttsDir = File(appContext.filesDir, "tts").apply { mkdirs() }
            val outFile = File(ttsDir, "autopen_tts_${System.currentTimeMillis()}.wav")
            applyVoiceAndRate(speechRate, voiceName)

            val ok = suspendCancellableCoroutine { cont ->
                val uttId = "export_${UUID.randomUUID()}"
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(true)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == uttId && cont.isActive) cont.resume(false)
                    }
                })
                val res = androidTts?.synthesizeToFile(text, Bundle(), outFile, uttId)
                if (res != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resume(false)
                }
            }
            if (ok && outFile.exists() && outFile.length() > 44L) {
                Result.success(outFile)
            } else {
                Result.failure(IOException("Failed to synthesize TTS WAV file"))
            }
        }

    private fun exportGoogleCloudTts(text: String, speechRate: Float): Result<File> = runCatching {
        val apiKey = settingsRepository.secretVault.getSecret("api_key_${TtsProviderKind.GOOGLE_CLOUD_TTS.id}")
        if (apiKey.isBlank()) throw IllegalStateException("Google Cloud TTS API key is missing")
        val payload = JSONObject().apply {
            put("input", JSONObject().put("text", text.take(4800)))
            put("voice", JSONObject().apply {
                put("languageCode", Locale.getDefault().toLanguageTag())
                put("ssmlGender", "NEUTRAL")
            })
            put("audioConfig", JSONObject().apply {
                put("audioEncoding", "MP3")
                put("speakingRate", speechRate.toDouble())
            })
        }
        val req = Request.Builder()
            .url("https://texttospeech.googleapis.com/v1/text:synthesize?key=$apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("Google Cloud TTS HTTP ${resp.code}")
            val audioContent = JSONObject(raw).getString("audioContent")
            val bytes = Base64.decode(audioContent, Base64.DEFAULT)
            val out = File(File(appContext.filesDir, "tts").apply { mkdirs() }, "autopen_gtts_${System.currentTimeMillis()}.mp3")
            FileOutputStream(out).use { it.write(bytes) }
            out
        }
    }

    private fun applyVoiceAndRate(rate: Float, voiceName: String) {
        androidTts?.setSpeechRate(rate)
        if (voiceName.isNotBlank()) {
            androidTts?.voices?.firstOrNull { it.name == voiceName }?.let { v ->
                androidTts?.voice = v
            }
        }
    }

    private fun speakCurrentChunk() {
        val chunk = pendingChunks.getOrNull(currentIndex) ?: return
        val uttId = "utt_${currentIndex}_${System.currentTimeMillis()}"
        androidTts?.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, uttId)
    }
}
