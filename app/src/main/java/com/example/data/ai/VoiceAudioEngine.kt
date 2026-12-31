package com.example.data.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "VoiceAudioEngine"
private const val RECORD_SAMPLE_RATE = 16000
private const val MAX_RECORD_BYTES = RECORD_SAMPLE_RATE * 2 * 25 // 25 seconds max

class VoiceAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var pcmBuffer = ByteArrayOutputStream()

    private var playbackJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeMediaPlayer: MediaPlayer? = null

    @Volatile
    private var ttsReady = false
    private var androidTts: TextToSpeech? = null

    init {
        androidTts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidTts?.language = Locale.US
                androidTts?.setSpeechRate(1.02f)
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
                ttsReady = true
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(): Boolean {
        if (_isRecording.value) return true
        stopSpeaking()

        val minBufSize = AudioRecord.getMinBufferSize(
            RECORD_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufSize <= 0) {
            Log.e(TAG, "Invalid AudioRecord buffer size: $minBufSize")
            AppDebugLogger.error(DebugCategory.VOICE, "AudioRecord invalid buffer size: $minBufSize")
            return false
        }

        return try {
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                RECORD_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBufSize * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                Log.e(TAG, "AudioRecord failed to initialize")
                AppDebugLogger.error(DebugCategory.VOICE, "Microphone AudioRecord failed to initialize")
                return false
            }

            pcmBuffer = ByteArrayOutputStream()
            audioRecord = recorder
            recorder.startRecording()
            _isRecording.value = true
            AppDebugLogger.info(DebugCategory.VOICE, "Microphone recording started (${RECORD_SAMPLE_RATE}Hz PCM16)")

            recordJob = engineScope.launch {
                val chunk = ShortArray(1024)
                val byteBuf = ByteArray(chunk.size * 2)
                try {
                    while (isActive && _isRecording.value) {
                        val read = recorder.read(chunk, 0, chunk.size)
                        if (read > 0) {
                            var sumSquares = 0.0
                            for (i in 0 until read) {
                                val s = chunk[i]
                                sumSquares += (s.toDouble() * s.toDouble())
                                byteBuf[i * 2] = (s.toInt() and 0xFF).toByte()
                                byteBuf[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                            }
                            val rms = sqrt(sumSquares / read)
                            _amplitude.value = min(1f, (rms / 12000.0).toFloat())

                            synchronized(pcmBuffer) {
                                if (pcmBuffer.size() < MAX_RECORD_BYTES) {
                                    pcmBuffer.write(byteBuf, 0, read * 2)
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Error while recording audio", e)
                } finally {
                    _amplitude.value = 0f
                }
            }
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Microphone permission missing", e)
            AppDebugLogger.error(DebugCategory.VOICE, "Microphone permission missing", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start microphone recording", e)
            AppDebugLogger.error(DebugCategory.VOICE, "Unable to start microphone recording", e)
            false
        }
    }

    suspend fun stopRecordingAndGetWav(): ByteArray? = withContext(Dispatchers.IO) {
        if (!_isRecording.value) return@withContext null
        _isRecording.value = false
        _amplitude.value = 0f
        try {
            recordJob?.cancel()
            recordJob?.join()
        } catch (_: Exception) {
            // Ignore cancellation join error
        } finally {
            recordJob = null
        }

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
            // Ignore stop state exception
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
            // Ignore release exception
        }
        audioRecord = null

        val rawPcm = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        if (rawPcm.size < 1600) { // Less than 50ms of audio
            return@withContext null
        }
        wrapPcmAsWav(rawPcm, RECORD_SAMPLE_RATE, 1, 16)
    }

    fun playAudioBytes(
        audioBytes: ByteArray,
        mimeType: String,
        fallbackText: String? = null
    ) {
        stopSpeaking()
        playbackJob = engineScope.launch {
            _isSpeaking.value = true
            try {
                val lowerMime = mimeType.lowercase(Locale.US)
                val isWavHeader = audioBytes.size > 12 &&
                    audioBytes[0] == 'R'.code.toByte() &&
                    audioBytes[1] == 'I'.code.toByte() &&
                    audioBytes[2] == 'F'.code.toByte() &&
                    audioBytes[3] == 'F'.code.toByte()

                when {
                    lowerMime.contains("pcm") || lowerMime.contains("l16") -> {
                        val sampleRate = parseSampleRateFromMime(lowerMime) ?: 24000
                        playRawPcm16(audioBytes, sampleRate)
                    }
                    isWavHeader -> {
                        val sampleRate = parseWavSampleRate(audioBytes) ?: 24000
                        val dataOffset = findWavDataOffset(audioBytes)
                        if (dataOffset in 44 until audioBytes.size) {
                            val pcm = audioBytes.copyOfRange(dataOffset, audioBytes.size)
                            playRawPcm16(pcm, sampleRate)
                        } else {
                            playViaMediaPlayer(audioBytes, ".wav")
                        }
                    }
                    else -> {
                        val ext = if (lowerMime.contains("mp3") || lowerMime.contains("mpeg")) ".mp3" else ".wav"
                        playViaMediaPlayer(audioBytes, ext)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini audio playback failed; falling back to on-device TTS", e)
                AppDebugLogger.warn(DebugCategory.VOICE, "Gemini audio playback failed; using on-device TTS", e.message)
                if (!fallbackText.isNullOrBlank()) {
                    speakWithAndroidTts(fallbackText)
                    return@launch
                }
            } finally {
                if (activeMediaPlayer == null) {
                    _isSpeaking.value = false
                }
            }
        }
    }

    fun speakWithAndroidTts(text: String) {
        stopSpeaking()
        val clean = text.replace(Regex("[*_#`]+"), " ").trim()
        if (clean.isBlank()) return
        if (ttsReady) {
            _isSpeaking.value = true
            AppDebugLogger.info(DebugCategory.VOICE, "Speaking via Android on-device TTS (${clean.length} chars)")
            androidTts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } else {
            Log.w(TAG, "Android TextToSpeech engine not yet initialized")
            AppDebugLogger.warn(DebugCategory.VOICE, "Android TextToSpeech engine not yet initialized")
        }
    }

    fun stopSpeaking() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        } catch (_: Exception) {
        } finally {
            activeAudioTrack = null
        }
        try {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            activeMediaPlayer = null
        }
        try {
            androidTts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
    }

    fun release() {
        stopSpeaking()
        _isRecording.value = false
        recordJob?.cancel()
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        try {
            androidTts?.shutdown()
        } catch (_: Exception) {
        }
        androidTts = null
    }

    private fun playRawPcm16(pcmBytes: ByteArray, sampleRate: Int) {
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuffer * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeAudioTrack = track
        track.play()
        var offset = 0
        val chunkSize = 4096
        while (offset < pcmBytes.size && _isSpeaking.value) {
            val len = min(chunkSize, pcmBytes.size - offset)
            val written = track.write(pcmBytes, offset, len)
            if (written <= 0) break
            offset += written
        }
        try {
            track.stop()
        } catch (_: Exception) {
        }
        track.release()
        activeAudioTrack = null
    }

    private fun playViaMediaPlayer(audioBytes: ByteArray, extension: String) {
        val tempFile = File.createTempFile("skypulse_tts_", extension, appContext.cacheDir)
        FileOutputStream(tempFile).use { it.write(audioBytes) }
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setDataSource(tempFile.absolutePath)
            setOnCompletionListener {
                _isSpeaking.value = false
                it.release()
                activeMediaPlayer = null
                tempFile.delete()
            }
            setOnErrorListener { mp, _, _ ->
                _isSpeaking.value = false
                mp.release()
                activeMediaPlayer = null
                tempFile.delete()
                true
            }
            prepare()
            start()
        }
        activeMediaPlayer = player
    }

    private fun parseSampleRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 8000..48000 }
    }

    private fun parseWavSampleRate(wav: ByteArray): Int? {
        if (wav.size < 28) return null
        val rate = ByteBuffer.wrap(wav, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return rate.takeIf { it in 8000..48000 }
    }

    private fun findWavDataOffset(wav: ByteArray): Int {
        var idx = 12
        while (idx + 8 <= wav.size) {
            val isData = wav[idx] == 'd'.code.toByte() &&
                wav[idx + 1] == 'a'.code.toByte() &&
                wav[idx + 2] == 't'.code.toByte() &&
                wav[idx + 3] == 'a'.code.toByte()
            if (isData) return idx + 8
            val chunkSize = ByteBuffer.wrap(wav, idx + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            idx += 8 + abs(chunkSize)
        }
        return 44
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val dataSize = pcm.size
        val chunkSize = 36 + dataSize
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk1 size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()
        out.write(header)
        out.write(pcm)
        return out.toByteArray()
    }
}
