package com.example.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Continuous live dictation engine built on Android's native SpeechRecognizer.
 * Supports multi-segment continuous capture, partial text streaming, and timestamp tracking.
 */
class AndroidLiveSpeechEngine(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var languageTag: String = "auto"
    private var sessionStartMs = 0L

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _committedSegments = MutableStateFlow<List<TranscriptSegment>>(emptyList())
    val committedSegments: StateFlow<List<TranscriptSegment>> = _committedSegments.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var segmentStartMs = 0L
    private var onFinalUtterance: ((String) -> Unit)? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start(
        languageBcp47: String,
        onUtterance: ((String) -> Unit)? = null
    ) {
        if (!isAvailable()) {
            _lastError.value = "Android SpeechRecognizer unavailable on this device"
            return
        }
        languageTag = languageBcp47
        onFinalUtterance = onUtterance
        active = true
        sessionStartMs = System.currentTimeMillis()
        segmentStartMs = 0L
        _partialText.value = ""
        _committedSegments.value = emptyList()
        _lastError.value = null
        launchRecognizerCycle()
    }

    fun stop(): List<TranscriptSegment> {
        active = false
        val pending = _partialText.value.trim()
        if (pending.isNotBlank()) {
            val nowMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(segmentStartMs + 500L)
            _committedSegments.value = _committedSegments.value + TranscriptSegment(
                startMs = segmentStartMs,
                endMs = nowMs,
                text = pending
            )
            _partialText.value = ""
        }
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
        return _committedSegments.value
    }

    fun fullTranscript(): String {
        val parts = _committedSegments.value.map { it.text }.toMutableList()
        val partial = _partialText.value.trim()
        if (partial.isNotBlank()) parts.add(partial)
        return parts.joinToString(" ").trim()
    }

    private fun launchRecognizerCycle() {
        if (!active) return
        runCatching {
            recognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    segmentStartMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    Log.d(TAG, "SpeechRecognizer error code=$error")
                    if (active && (error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
                    ) {
                        launchRecognizerCycle()
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty().trim()
                    if (text.isNotBlank()) {
                        val endMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(segmentStartMs + 400L)
                        _committedSegments.value = _committedSegments.value + TranscriptSegment(
                            startMs = segmentStartMs,
                            endMs = endMs,
                            text = text
                        )
                        _partialText.value = ""
                        onFinalUtterance?.invoke(text)
                    }
                    if (active) {
                        launchRecognizerCycle()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialText.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val resolvedLocale = when (languageTag) {
                "auto" -> Locale.getDefault().toLanguageTag()
                else -> languageTag
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedLocale)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            sr.startListening(intent)
        }.onFailure { e ->
            _lastError.value = e.localizedMessage
        }
    }

    companion object {
        private const val TAG = "AndroidLiveSpeech"
    }
}
