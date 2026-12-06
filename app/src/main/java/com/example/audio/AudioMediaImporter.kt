package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class ImportedMediaChunk(
    val file: File,
    val startMs: Long,
    val durationMs: Long,
    val mimeType: String
)

class AudioMediaImporter(private val context: Context) {

    suspend fun importAndSegment(uri: Uri, segmentDurationMs: Long = 45_000L): List<ImportedMediaChunk> =
        withContext(Dispatchers.IO) {
            val recordingsDir = File(context.filesDir, "recordings").apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val rawCopy = File(recordingsDir, "import_$stamp.bin")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(rawCopy).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Cannot open selected audio/video URI")

            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            if (mime.contains("wav") || rawCopy.readBytes().take(4).toByteArray().decodeToString() == "RIFF") {
                val wavTarget = File(recordingsDir, "import_${stamp}.wav")
                rawCopy.renameTo(wavTarget)
                return@withContext splitWavIntoSegments(wavTarget, segmentDurationMs)
            }

            val decodedWav = File(recordingsDir, "decoded_${stamp}.wav")
            val decodedOk = decodeMediaTrackToWav(rawCopy, decodedWav)
            if (decodedOk && decodedWav.exists() && decodedWav.length() > 44L) {
                rawCopy.delete()
                return@withContext splitWavIntoSegments(decodedWav, segmentDurationMs)
            }

            // Fallback: keep raw audio container if codec didn't decode (e.g. opus/ogg directly accepted by Whisper)
            val ext = guessExtension(mime)
            val directFile = File(recordingsDir, "import_${stamp}.$ext")
            rawCopy.renameTo(directFile)
            listOf(ImportedMediaChunk(directFile, 0L, 0L, mime.ifBlank { "audio/$ext" }))
        }

    private fun decodeMediaTrackToWav(sourceFile: File, targetWav: File): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return runCatching {
            extractor.setDataSource(sourceFile.absolutePath)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return false

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            val pcmOut = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec!!.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec!!.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec!!.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec!!.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec!!.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = codec!!.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val chunk = ByteArray(bufferInfo.size)
                        outBuf.position(bufferInfo.offset)
                        outBuf.get(chunk)
                        pcmOut.write(chunk)
                    }
                    codec!!.releaseOutputBuffer(outIdx, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }

            val rawPcm = pcmOut.toByteArray()
            val monoPcm = downsampleToMono16k(rawPcm, sampleRate, channels)
            writeWav(targetWav, monoPcm, 16000)
            true
        }.getOrElse {
            false
        }.also {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun downsampleToMono16k(pcm: ByteArray, srcRate: Int, channels: Int): ByteArray {
        val totalFrames = pcm.size / (2 * channels.coerceAtLeast(1))
        if (totalFrames <= 0) return ByteArray(0)
        val bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val mono = ShortArray(totalFrames)
        for (i in 0 until totalFrames) {
            var acc = 0
            for (c in 0 until channels) {
                acc += bb.short.toInt()
            }
            mono[i] = (acc / channels).toShort()
        }
        if (srcRate == 16000) {
            val out = ByteBuffer.allocate(mono.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            mono.forEach { out.putShort(it) }
            return out.array()
        }
        val ratio = srcRate.toDouble() / 16000.0
        val targetCount = (mono.size / ratio).toInt().coerceAtLeast(1)
        val out = ByteBuffer.allocate(targetCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until targetCount) {
            val srcIdx = (i * ratio).toInt().coerceIn(0, mono.lastIndex)
            out.putShort(mono[srcIdx])
        }
        return out.array()
    }

    private fun splitWavIntoSegments(wavFile: File, segmentDurationMs: Long): List<ImportedMediaChunk> {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return listOf(ImportedMediaChunk(wavFile, 0L, 0L, "audio/wav"))
        val pcmLen = bytes.size - 44
        val bytesPerMs = 32 // 16000 Hz * 2 bytes / 1000 ms
        val totalMs = pcmLen / bytesPerMs.toLong()
        val maxSegmentBytes = (segmentDurationMs * bytesPerMs).toInt().coerceAtLeast(32_000)
        if (pcmLen <= maxSegmentBytes) {
            return listOf(ImportedMediaChunk(wavFile, 0L, totalMs, "audio/wav"))
        }
        val segments = mutableListOf<ImportedMediaChunk>()
        var offset = 44
        var index = 0
        var startMs = 0L
        while (offset < bytes.size) {
            val end = (offset + maxSegmentBytes).coerceAtMost(bytes.size)
            val slice = bytes.copyOfRange(offset, end)
            val segFile = File(wavFile.parentFile, "${wavFile.nameWithoutExtension}_seg$index.wav")
            writeWav(segFile, slice, 16000)
            val dur = slice.size / bytesPerMs.toLong()
            segments.add(ImportedMediaChunk(segFile, startMs, dur, "audio/wav"))
            startMs += dur
            offset = end
            index++
        }
        return segments
    }

    private fun writeWav(target: File, pcm: ByteArray, sampleRate: Int) {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(pcm.size + 36)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())
            putShort(1.toShort())
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray())
            putInt(pcm.size)
        }.array()
        FileOutputStream(target).use { out ->
            out.write(header)
            out.write(pcm)
        }
    }

    private fun guessExtension(mime: String): String = when {
        mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
        mime.contains("ogg") -> "ogg"
        mime.contains("opus") -> "opus"
        mime.contains("flac") -> "flac"
        mime.contains("aac") -> "aac"
        mime.contains("mp4") || mime.contains("m4a") -> "m4a"
        else -> "audio"
    }
}

class AudioPlayerEngine {
    private var player: MediaPlayer? = null
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath: StateFlow<String?> = _playingPath.asStateFlow()

    fun togglePlay(filePath: String) {
        if (_playingPath.value == filePath && _isPlaying.value) {
            stop()
            return
        }
        stop()
        val file = File(filePath)
        if (!file.exists()) return
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _isPlaying.value = false
                    _playingPath.value = null
                }
                prepare()
                start()
            }
            _playingPath.value = filePath
            _isPlaying.value = true
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _isPlaying.value = false
        _playingPath.value = null
    }
}
