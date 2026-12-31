package com.example.data.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.weather.AlertSeverity
import com.example.data.weather.SevereAlert
import com.example.data.weather.StormCellSeverity
import com.example.data.weather.TrackedStormCell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class StormAudioToneProfile(
    val label: String,
    val description: String
) {
    NOAA_SAME_ALERT(
        label = "NOAA EAS Tone",
        description = "Dual-tone 853/960 Hz weather radio attention cadence"
    ),
    DOPPLER_SONAR_PING(
        label = "Doppler Ping",
        description = "Crisp three-step ascending radar sweep chime"
    ),
    TORNADO_SIREN_PULSE(
        label = "Storm Siren",
        description = "Urgent dual-sweep severe weather warning siren"
    ),
    CHIME_SUBTLE(
        label = "Warm Chime",
        description = "Calm two-note harmonic bell alert"
    ),
    SILENT(
        label = "Muted",
        description = "Visual notification and vibration only"
    )
}

enum class StormVibrationPattern(
    val label: String,
    val description: String,
    val timingsMs: LongArray,
    val amplitudes: IntArray
) {
    TORNADO_PULSE(
        label = "Urgent Pulse",
        description = "Rapid triple-burst severe storm cadence",
        timingsMs = longArrayOf(0, 260, 120, 260, 120, 420),
        amplitudes = intArrayOf(0, 240, 0, 255, 0, 255)
    ),
    SOS_MORSE(
        label = "SOS Emergency",
        description = "Three short, three long, three short emergency pattern",
        timingsMs = longArrayOf(0, 120, 80, 120, 80, 120, 180, 320, 100, 320, 100, 320, 180, 120, 80, 120, 80, 120),
        amplitudes = intArrayOf(0, 220, 0, 220, 0, 220, 0, 255, 0, 255, 0, 255, 0, 220, 0, 220, 0, 220)
    ),
    RADAR_HEARTBEAT(
        label = "Radar Sweep",
        description = "Double-tap Doppler pulse cadence",
        timingsMs = longArrayOf(0, 110, 90, 220, 240, 110, 90, 220),
        amplitudes = intArrayOf(0, 180, 0, 245, 0, 180, 0, 245)
    ),
    GENTLE_DOUBLE(
        label = "Gentle Tap",
        description = "Two subtle haptic warning taps",
        timingsMs = longArrayOf(0, 90, 120, 130),
        amplitudes = intArrayOf(0, 130, 0, 165)
    ),
    OFF(
        label = "Off",
        description = "Disable custom vibration patterns",
        timingsMs = longArrayOf(),
        amplitudes = intArrayOf()
    )
}

enum class RadarAlertMinSeverity(
    val label: String,
    val description: String
) {
    EXTREME_TORNADO(
        label = "Tornado / Extreme",
        description = "Only Tornado Warnings & Extreme advisories"
    ),
    SEVERE(
        label = "Severe+",
        description = "Tornado, Severe Thunderstorm & Flash Flood warnings"
    ),
    ALL_WARNINGS(
        label = "All Storm Alerts",
        description = "All active radar storm cells & advisories"
    )
}

data class RadarStormAlertAudioConfig(
    val radarLoopAlertsEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val audioTone: StormAudioToneProfile = StormAudioToneProfile.NOAA_SAME_ALERT,
    val vibrationPattern: StormVibrationPattern = StormVibrationPattern.TORNADO_PULSE,
    val autoEscalateTornado: Boolean = true,
    val minSeverity: RadarAlertMinSeverity = RadarAlertMinSeverity.SEVERE,
    val volumePercent: Int = 80
) {
    fun normalized(): RadarStormAlertAudioConfig = copy(
        volumePercent = volumePercent.coerceIn(20, 100)
    )

    fun summaryBadge(): String {
        if (!radarLoopAlertsEnabled) return "Off"
        val audioPart = if (audioEnabled && audioTone != StormAudioToneProfile.SILENT) {
            audioTone.label
        } else {
            "Muted"
        }
        val vibPart = if (vibrationEnabled && vibrationPattern != StormVibrationPattern.OFF) {
            vibrationPattern.label
        } else {
            "No Vibe"
        }
        return "$audioPart • $vibPart"
    }
}

data class RadarLoopStormTrigger(
    val dedupeKey: String,
    val title: String,
    val detailLine: String,
    val isTornadoOrExtreme: Boolean,
    val severityRank: Int,
    val resolvedTone: StormAudioToneProfile,
    val resolvedVibration: StormVibrationPattern
)

/**
 * Pure, unit-testable detector that evaluates active radar loop warnings and tracked severe cells
 * against the user's audio/vibration thresholds and auto-escalation preferences.
 */
object RadarLoopStormDetector {

    fun detectHighestPriorityTrigger(
        alerts: List<SevereAlert>,
        trackedCells: List<TrackedStormCell>,
        config: RadarStormAlertAudioConfig
    ): RadarLoopStormTrigger? {
        if (!config.radarLoopAlertsEnabled) return null

        val minAlertRank = when (config.minSeverity) {
            RadarAlertMinSeverity.EXTREME_TORNADO -> AlertSeverity.EXTREME.rank
            RadarAlertMinSeverity.SEVERE -> AlertSeverity.SEVERE.rank
            RadarAlertMinSeverity.ALL_WARNINGS -> AlertSeverity.MODERATE.rank
        }
        val minCellRank = when (config.minSeverity) {
            RadarAlertMinSeverity.EXTREME_TORNADO -> StormCellSeverity.TORNADO.rank
            RadarAlertMinSeverity.SEVERE -> StormCellSeverity.SEVERE.rank
            RadarAlertMinSeverity.ALL_WARNINGS -> StormCellSeverity.HEAVY_CONVECTIVE.rank
        }

        val matchingAlert = alerts
            .filter { alert ->
                val isTornado = alert.event.contains("tornado", ignoreCase = true) ||
                    !alert.tornadoTag.isNullOrBlank()
                val meetsThreshold = alert.severity.rank >= minAlertRank ||
                    (isTornado && config.minSeverity == RadarAlertMinSeverity.EXTREME_TORNADO)
                val isRadarRelevant = alert.polygons.isNotEmpty() ||
                    alert.stormMotion != null ||
                    alert.severity.rank >= AlertSeverity.SEVERE.rank
                meetsThreshold && isRadarRelevant
            }
            .maxByOrNull { alert ->
                val tornadoBonus = if (alert.event.contains("tornado", ignoreCase = true)) 10 else 0
                alert.severity.rank + tornadoBonus
            }

        val matchingCell = trackedCells
            .filter { cell ->
                cell.severity.rank >= minCellRank &&
                    (cell.arrival.isOverhead || cell.arrival.willImpactTarget || cell.severity == StormCellSeverity.TORNADO)
            }
            .maxByOrNull { it.severity.rank }

        if (matchingAlert == null && matchingCell == null) return null

        val alertIsTornado = matchingAlert?.let {
            it.event.contains("tornado", ignoreCase = true) ||
                it.severity == AlertSeverity.EXTREME ||
                !it.tornadoTag.isNullOrBlank()
        } ?: false
        val cellIsTornado = matchingCell?.severity == StormCellSeverity.TORNADO
        val isTornadoOrExtreme = alertIsTornado || cellIsTornado

        val (resolvedTone, resolvedVibration) = resolveFeedback(config, isTornadoOrExtreme)

        // Prefer tracked severe cell if it has direct ETA or tornado status, otherwise official severe alert
        val preferCell = matchingCell != null &&
            (matchingAlert == null || matchingCell.severity.rank >= matchingAlert.severity.rank)

        return if (preferCell && matchingCell != null) {
            val etaPart = when {
                matchingCell.arrival.isOverhead -> "Storm core overhead now"
                matchingCell.arrival.etaMinutes != null -> "Estimated arrival in ~${matchingCell.arrival.etaMinutes} min"
                else -> "Severe cell tracked nearby"
            }
            val hazardBits = buildList {
                matchingCell.tornadoTag?.let { add("Tornado: $it") }
                matchingCell.maxHailInches?.let { add(String.format(Locale.US, "Hail %.2f\"", it)) }
                matchingCell.maxWindGustKmh?.let { add("Gusts ${it.roundToInt()} km/h") }
            }
            val detail = if (hazardBits.isNotEmpty()) {
                "$etaPart • ${hazardBits.joinToString(" • ")}"
            } else {
                "$etaPart • ${matchingCell.sourceLabel}"
            }
            RadarLoopStormTrigger(
                dedupeKey = "radar_cell_${matchingCell.id}_${matchingCell.severity.name}",
                title = "${matchingCell.label}: ${matchingCell.title}",
                detailLine = detail,
                isTornadoOrExtreme = isTornadoOrExtreme,
                severityRank = matchingCell.severity.rank,
                resolvedTone = resolvedTone,
                resolvedVibration = resolvedVibration
            )
        } else {
            val alert = matchingAlert!!
            RadarLoopStormTrigger(
                dedupeKey = "radar_alert_${alert.id}_${alert.effectiveIso}",
                title = "${alert.severity.label.uppercase(Locale.US)}: ${alert.event}",
                detailLine = alert.headline.ifBlank { alert.areaDesc },
                isTornadoOrExtreme = isTornadoOrExtreme,
                severityRank = alert.severity.rank,
                resolvedTone = resolvedTone,
                resolvedVibration = resolvedVibration
            )
        }
    }

    fun resolveFeedback(
        config: RadarStormAlertAudioConfig,
        isTornadoOrExtreme: Boolean
    ): Pair<StormAudioToneProfile, StormVibrationPattern> {
        val tone = when {
            !config.audioEnabled || config.audioTone == StormAudioToneProfile.SILENT -> StormAudioToneProfile.SILENT
            isTornadoOrExtreme && config.autoEscalateTornado -> StormAudioToneProfile.TORNADO_SIREN_PULSE
            else -> config.audioTone
        }
        val vibration = when {
            !config.vibrationEnabled || config.vibrationPattern == StormVibrationPattern.OFF -> StormVibrationPattern.OFF
            isTornadoOrExtreme && config.autoEscalateTornado -> StormVibrationPattern.SOS_MORSE
            else -> config.vibrationPattern
        }
        return tone to vibration
    }
}

/**
 * Pure 16-bit PCM waveform synthesizer for custom storm alert audio tones.
 * Uses smooth cosine attack/release envelopes to eliminate clicks or pops.
 */
object StormAudioWaveformSynthesizer {
    const val SAMPLE_RATE_HZ = 22050

    fun synthesizePcm(
        profile: StormAudioToneProfile,
        volumePercent: Int
    ): ShortArray {
        if (profile == StormAudioToneProfile.SILENT) return ShortArray(0)
        val gain = (volumePercent.coerceIn(20, 100) / 100.0) * 0.72

        return when (profile) {
            StormAudioToneProfile.SILENT -> ShortArray(0)

            // Classic NOAA/EAS 853 Hz + 960 Hz dual-tone cadence (2 crisp pulses)
            StormAudioToneProfile.NOAA_SAME_ALERT -> {
                val pulseA = dualToneSegment(853.0, 960.0, durationMs = 340, gain = gain)
                val gap = ShortArray(msToSamples(120))
                val pulseB = dualToneSegment(853.0, 960.0, durationMs = 420, gain = gain)
                concat(pulseA, gap, pulseB)
            }

            // Crisp ascending Doppler radar ping (A5 -> E6 -> A6 with warm harmonic tail)
            StormAudioToneProfile.DOPPLER_SONAR_PING -> {
                val ping1 = sineToneSegment(880.0, durationMs = 150, gain = gain * 0.85)
                val gap1 = ShortArray(msToSamples(55))
                val ping2 = sineToneSegment(1318.5, durationMs = 160, gain = gain * 0.92)
                val gap2 = ShortArray(msToSamples(55))
                val ping3 = sineToneSegment(1760.0, durationMs = 280, gain = gain)
                concat(ping1, gap1, ping2, gap2, ping3)
            }

            // Urgent frequency-sweeping tornado/severe siren (2 sweeps)
            StormAudioToneProfile.TORNADO_SIREN_PULSE -> {
                val sweep1 = frequencySweepSegment(620.0, 1180.0, durationMs = 460, gain = gain)
                val gap = ShortArray(msToSamples(100))
                val sweep2 = frequencySweepSegment(640.0, 1220.0, durationMs = 520, gain = gain)
                concat(sweep1, gap, sweep2)
            }

            // Calm warm two-note harmonic bell chime (C5 + G5)
            StormAudioToneProfile.CHIME_SUBTLE -> {
                val note1 = dualToneSegment(523.25, 1046.5, durationMs = 240, gain = gain * 0.72)
                val gap = ShortArray(msToSamples(70))
                val note2 = dualToneSegment(783.99, 1567.98, durationMs = 360, gain = gain * 0.78)
                concat(note1, gap, note2)
            }
        }
    }

    private fun msToSamples(ms: Int): Int = ((SAMPLE_RATE_HZ * ms) / 1000.0).roundToInt().coerceAtLeast(1)

    private fun envelope(index: Int, total: Int): Double {
        val fadeSamples = minOf(msToSamples(16), total / 3).coerceAtLeast(1)
        return when {
            index < fadeSamples -> 0.5 * (1.0 - cos(PI * index / fadeSamples))
            index > total - fadeSamples -> 0.5 * (1.0 - cos(PI * (total - index) / fadeSamples))
            else -> 1.0
        }
    }

    private fun sineToneSegment(freqHz: Double, durationMs: Int, gain: Double): ShortArray {
        val count = msToSamples(durationMs)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE_HZ
            val sample = sin(2.0 * PI * freqHz * t) * envelope(i, count) * gain
            out[i] = (sample * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun dualToneSegment(freqA: Double, freqB: Double, durationMs: Int, gain: Double): ShortArray {
        val count = msToSamples(durationMs)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE_HZ
            val wave = 0.55 * sin(2.0 * PI * freqA * t) + 0.45 * sin(2.0 * PI * freqB * t)
            val sample = wave * envelope(i, count) * gain
            out[i] = (sample * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun frequencySweepSegment(startHz: Double, endHz: Double, durationMs: Int, gain: Double): ShortArray {
        val count = msToSamples(durationMs)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val frac = i.toDouble() / count.coerceAtLeast(1)
            // Rise to peak at 65% then fall slightly for unmistakable siren urgency
            val sweepCurve = if (frac < 0.65) frac / 0.65 else 1.0 - ((frac - 0.65) / 0.35) * 0.35
            val freq = startHz + (endHz - startHz) * sweepCurve
            phase += 2.0 * PI * freq / SAMPLE_RATE_HZ
            val sample = sin(phase) * envelope(i, count) * gain
            out[i] = (sample * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun concat(vararg chunks: ShortArray): ShortArray {
        val total = chunks.sumOf { it.size }
        val result = ShortArray(total)
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(result, offset)
            offset += chunk.size
        }
        return result
    }
}

/**
 * Plays synthesized severe-storm audio tones via Android AudioTrack and triggers custom
 * VibrationEffect waveforms safely on background dispatchers.
 */
class StormAudioAlertPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    private var activePlaybackJob: Job? = null
    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    fun playAlertFeedback(
        tone: StormAudioToneProfile,
        vibration: StormVibrationPattern,
        volumePercent: Int
    ) {
        triggerVibration(vibration)
        if (tone == StormAudioToneProfile.SILENT) return

        stopAudio()
        activePlaybackJob = scope.launch {
            var track: AudioTrack? = null
            try {
                val samples = StormAudioWaveformSynthesizer.synthesizePcm(tone, volumePercent)
                if (samples.isEmpty() || !isActive) return@launch
                val bufferBytes = samples.size * 2

                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val audioFormat = AudioFormat.Builder()
                    .setSampleRate(StormAudioWaveformSynthesizer.SAMPLE_RATE_HZ)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(audioAttrs)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                activeAudioTrack = track
                track.write(samples, 0, samples.size)
                if (!isActive) return@launch
                track.play()

                val durationMs = ((samples.size * 1000L) / StormAudioWaveformSynthesizer.SAMPLE_RATE_HZ) + 120L
                kotlinx.coroutines.delay(durationMs)
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.RADAR, "Storm audio playback unavailable", e.message)
            } finally {
                runCatching {
                    track?.stop()
                    track?.release()
                }
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                }
            }
        }
    }

    fun triggerVibration(pattern: StormVibrationPattern) {
        if (pattern == StormVibrationPattern.OFF || pattern.timingsMs.isEmpty()) return
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl() && pattern.amplitudes.size == pattern.timingsMs.size) {
                    VibrationEffect.createWaveform(pattern.timingsMs, pattern.amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(pattern.timingsMs, -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern.timingsMs, -1)
            }
        } catch (e: SecurityException) {
            AppDebugLogger.warn(DebugCategory.RADAR, "Vibration blocked by system setting", e.message)
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.RADAR, "Vibration motor unavailable", e.message)
        }
    }

    fun stopAudio() {
        activePlaybackJob?.cancel()
        activePlaybackJob = null
        runCatching {
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        }
        activeAudioTrack = null
    }

    fun release() {
        stopAudio()
        scope.cancel()
    }
}
