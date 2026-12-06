package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RecordingState {
    IDLE,
    RECORDING,
    PAUSED,
    INTERRUPTED
}

class AudioRecorderEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(RecordingState.IDLE)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _waveformHistory = MutableStateFlow<List<Float>>(List(40) { 0.05f })
    val waveformHistory: StateFlow<List<Float>> = _waveformHistory.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var outputFile: File? = null
    private var totalAudioBytes: Long = 0L
    private var activeSegmentStartMs: Long = 0L
    private var accumulatedMs: Long = 0L
    private var focusRequest: AudioFocusRequest? = null
    private var bluetoothScoActive = false
    private var onCheckpoint: ((File, Long) -> Unit)? = null
    private var onCallInterrupted: (() -> Unit)? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            if (_state.value == RecordingState.RECORDING) {
                pauseRecording(interrupted = true)
                onCallInterrupted?.invoke()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        targetFile: File,
        useBluetoothMic: Boolean,
        onCheckpointCallback: ((File, Long) -> Unit)? = null,
        onCallInterruptCallback: (() -> Unit)? = null
    ): Boolean {
        if (_state.value == RecordingState.RECORDING) return true
        onCheckpoint = onCheckpointCallback
        onCallInterrupted = onCallInterruptCallback

        targetFile.parentFile?.mkdirs()
        outputFile = targetFile
        totalAudioBytes = 0L
        accumulatedMs = 0L
        _elapsedMs.value = 0L
        _waveformHistory.value = List(40) { 0.05f }

        writeWavHeader(targetFile, 0L)
        if (useBluetoothMic) {
            enableBluetoothMicIfAvailable()
        }
        requestAudioFocus()
        return beginCapture(append = false)
    }

    @SuppressLint("MissingPermission")
    fun resumeRecording(): Boolean {
        if (_state.value != RecordingState.PAUSED && _state.value != RecordingState.INTERRUPTED) return false
        requestAudioFocus()
        return beginCapture(append = true)
    }

    fun pauseRecording(interrupted: Boolean = false) {
        if (_state.value != RecordingState.RECORDING) return
        accumulatedMs += (System.currentTimeMillis() - activeSegmentStartMs).coerceAtLeast(0L)
        _elapsedMs.value = accumulatedMs
        _state.value = if (interrupted) RecordingState.INTERRUPTED else RecordingState.PAUSED
        stopCaptureInternal()
        outputFile?.let { updateWavHeader(it, totalAudioBytes) }
    }

    fun stopRecording(): Pair<File?, Long> {
        if (_state.value == RecordingState.RECORDING) {
            accumulatedMs += (System.currentTimeMillis() - activeSegmentStartMs).coerceAtLeast(0L)
        }
        _state.value = RecordingState.IDLE
        _amplitude.value = 0f
        stopCaptureInternal()
        releaseBluetoothAndFocus()
        val file = outputFile
        if (file != null && file.exists()) {
            updateWavHeader(file, totalAudioBytes)
        }
        val finalDuration = accumulatedMs
        _elapsedMs.value = finalDuration
        return file to finalDuration
    }

    @SuppressLint("MissingPermission")
    private fun beginCapture(append: Boolean): Boolean {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            .coerceAtLeast(4096)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            minBuf * 2
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            Log.e(TAG, "AudioRecord failed to initialize")
            return false
        }
        audioRecord = record
        activeSegmentStartMs = System.currentTimeMillis()
        _state.value = RecordingState.RECORDING
        record.startRecording()

        val file = outputFile ?: return false
        captureJob = scope.launch {
            val buffer = ByteArray(minBuf)
            val raf = RandomAccessFile(file, "rw")
            try {
                if (append && file.length() > WAV_HEADER_SIZE) {
                    raf.seek(file.length())
                } else {
                    raf.seek(WAV_HEADER_SIZE.toLong())
                }
                var lastCheckpoint = System.currentTimeMillis()
                while (isActive && _state.value == RecordingState.RECORDING) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        raf.write(buffer, 0, read)
                        totalAudioBytes += read
                        val rms = computeRms(buffer, read)
                        _amplitude.value = rms
                        _waveformHistory.value = (_waveformHistory.value.drop(1) + rms)
                        val now = System.currentTimeMillis()
                        val liveMs = accumulatedMs + (now - activeSegmentStartMs)
                        _elapsedMs.value = liveMs
                        if (now - lastCheckpoint > 3000L) {
                            lastCheckpoint = now
                            updateWavHeader(file, totalAudioBytes)
                            onCheckpoint?.invoke(file, liveMs)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Capture loop error", e)
            } finally {
                runCatching { raf.close() }
            }
        }
        return true
    }

    private fun stopCaptureInternal() {
        captureJob?.cancel()
        captureJob = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }

    private fun computeRms(bytes: ByteArray, length: Int): Float {
        var sum = 0.0
        val samples = length / 2
        if (samples <= 0) return 0f
        val bb = ByteBuffer.wrap(bytes, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samples) {
            val sample = bb.short.toDouble() / Short.MAX_VALUE
            sum += sample * sample
        }
        val rms = sqrt(sum / samples).toFloat()
        return (rms * 3.2f).coerceIn(0.03f, 1.0f)
    }

    private fun writeWavHeader(file: File, pcmDataLen: Long) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            raf.write(buildWavHeader(pcmDataLen))
        }
    }

    private fun updateWavHeader(file: File, pcmDataLen: Long) {
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write(buildWavHeader(pcmDataLen))
            }
        }
    }

    private fun buildWavHeader(pcmDataLen: Long): ByteArray {
        val totalDataLen = pcmDataLen + 36
        val byteRate = SAMPLE_RATE * 1 * 16 / 8
        return ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(totalDataLen.toInt())
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())
            putShort(1.toShort())
            putInt(SAMPLE_RATE)
            putInt(byteRate)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray())
            putInt(pcmDataLen.toInt())
        }.array()
    }

    private fun enableBluetoothMicIfAvailable() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val btDevice = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                if (btDevice != null) {
                    audioManager.setCommunicationDevice(btDevice)
                    bluetoothScoActive = true
                }
            } else {
                @Suppress("DEPRECATION")
                if (audioManager.isBluetoothScoAvailableOffCall) {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    bluetoothScoActive = true
                }
            }
        }
    }

    private fun requestAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusListener)
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }
    }

    private fun releaseBluetoothAndFocus() {
        runCatching {
            if (bluetoothScoActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
                bluetoothScoActive = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusListener)
            }
        }
    }

    companion object {
        private const val TAG = "AudioRecorderEngine"
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val WAV_HEADER_SIZE = 44
    }
}
