package com.example.desktop.platform

import com.example.data.alerts.StormAudioToneProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.sin

/**
 * Cross-platform desktop audio synthesizer (Java Sound PCM — works on Windows WASAPI/DirectSound
 * and Linux ALSA/PulseAudio/PipeWire) and optional OS Speech TTS:
 * - Windows: System.Speech.Synthesis.SpeechSynthesizer
 * - Linux: `spd-say` (speech-dispatcher), falling back to `espeak-ng` or `espeak`
 * Muted by default unless explicitly triggered or enabled by the user.
 */
object WindowsAudioAndSpeechEngine {

    private const val SAMPLE_RATE = 44100f

    suspend fun playStormTone(profile: StormAudioToneProfile) = withContext(Dispatchers.IO) {
        if (profile == StormAudioToneProfile.SILENT) return@withContext
        runCatching {
            val format = AudioFormat(SAMPLE_RATE, 16, 1, true, false)
            val line = AudioSystem.getSourceDataLine(format)
            line.open(format)
            line.start()
            val pcm = synthesizeProfile(profile)
            line.write(pcm, 0, pcm.size)
            line.drain()
            line.stop()
            line.close()
        }
    }

    suspend fun speakBriefing(text: String, muted: Boolean = true) = withContext(Dispatchers.IO) {
        if (muted) return@withContext
        val safe = text.replace(Regex("[^A-Za-z0-9 .,:%°/\\-]"), " ").trim().take(280)
        if (safe.isEmpty()) return@withContext
        when (DesktopPlatform.currentOs) {
            DesktopOs.WINDOWS -> speakWindows(safe)
            DesktopOs.LINUX -> speakLinux(safe)
            else -> Unit
        }
    }

    private fun speakWindows(safe: String) {
        runCatching {
            val script = """
                Add-Type -AssemblyName System.Speech
                ${'$'}synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
                ${'$'}synth.Speak('$safe')
            """.trimIndent()
            ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", script)
                .redirectErrorStream(true)
                .start()
                .waitFor(15, TimeUnit.SECONDS)
        }
    }

    private fun speakLinux(safe: String) {
        val candidates = listOf(
            listOf("spd-say", "--wait", "--", safe),
            listOf("espeak-ng", "--", safe),
            listOf("espeak", "--", safe)
        )
        for (cmd in candidates) {
            val succeeded = runCatching {
                val proc = ProcessBuilder(cmd)
                    .redirectErrorStream(true)
                    .start()
                val finished = proc.waitFor(15, TimeUnit.SECONDS)
                if (!finished) {
                    proc.destroyForcibly()
                    false
                } else {
                    proc.exitValue() == 0
                }
            }.getOrDefault(false)
            if (succeeded) break
        }
    }

    private fun synthesizeProfile(profile: StormAudioToneProfile): ByteArray {
        val durationSec = when (profile) {
            StormAudioToneProfile.NOAA_SAME_ALERT -> 0.85
            StormAudioToneProfile.DOPPLER_SONAR_PING -> 0.65
            StormAudioToneProfile.TORNADO_SIREN_PULSE -> 0.90
            StormAudioToneProfile.CHIME_SUBTLE -> 0.55
            StormAudioToneProfile.SILENT -> 0.0
        }
        val numSamples = (SAMPLE_RATE * durationSec).toInt()
        val buf = ByteArray(numSamples * 2)
        for (i in 0 until numSamples) {
            val t = i / SAMPLE_RATE.toDouble()
            val env = (1.0 - (i.toDouble() / numSamples)).coerceIn(0.0, 1.0)
            val sample = when (profile) {
                StormAudioToneProfile.NOAA_SAME_ALERT ->
                    0.35 * (sin(2 * PI * 853.0 * t) + sin(2 * PI * 960.0 * t)) * env
                StormAudioToneProfile.DOPPLER_SONAR_PING -> {
                    val freq = when {
                        t < 0.2 -> 660.0
                        t < 0.4 -> 880.0
                        else -> 1175.0
                    }
                    0.45 * sin(2 * PI * freq * t) * env
                }
                StormAudioToneProfile.TORNADO_SIREN_PULSE -> {
                    val freq = 520.0 + 360.0 * sin(2 * PI * 2.2 * t)
                    0.45 * sin(2 * PI * freq * t) * env
                }
                StormAudioToneProfile.CHIME_SUBTLE ->
                    0.35 * (sin(2 * PI * 523.25 * t) + 0.6 * sin(2 * PI * 659.25 * t)) * env
                StormAudioToneProfile.SILENT -> 0.0
            }
            val pcmVal = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buf[i * 2] = (pcmVal and 0xFF).toByte()
            buf[i * 2 + 1] = ((pcmVal shr 8) and 0xFF).toByte()
        }
        return buf
    }
}
