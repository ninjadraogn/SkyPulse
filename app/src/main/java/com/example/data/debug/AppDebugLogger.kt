package com.example.data.debug

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class DebugLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR")
}

enum class DebugCategory(val label: String) {
    WEATHER("Weather"),
    RADAR("Radar"),
    AI("Gemini AI"),
    VOICE("Voice"),
    FIRESTORE("Cloud"),
    LOCATION("GPS")
}

data class DebugLogEntry(
    val id: Long,
    val timestamp: String,
    val level: DebugLevel,
    val category: DebugCategory,
    val message: String,
    val details: String? = null
)

/**
 * In-memory, privacy-sanitized diagnostic ring buffer for real-time debugging in SkyPulse.
 * Automatically redacts emails, tokens, and API key patterns so logs remain safe to share.
 */
object AppDebugLogger {
    private const val MAX_ENTRIES = 250
    private val nextId = AtomicLong(1L)

    private val emailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val keyRegex = Regex(
        "(AIza[0-9A-Za-z_\\-]{10,}|Bearer\\s+[A-Za-z0-9._\\-]+|sk-[A-Za-z0-9]{10,}|eyJ[A-Za-z0-9_\\-]{12,}\\.[A-Za-z0-9_\\-]{12,}\\.[A-Za-z0-9_\\-]*)"
    )
    private val packetRegex = Regex("SKYPULSE[12]\\.[A-Za-z0-9_\\-=]+")
    private val kvSecretRegex = Regex(
        "(?i)(passphrase|password|secret|apikey|api_key|token)\\s*[=:]\\s*[^\\s,&;]+"
    )
    private val coordRegex = Regex("-?\\d{1,3}\\.\\d{4,}\\s*,\\s*-?\\d{1,3}\\.\\d{4,}")

    private val _entries = MutableStateFlow<List<DebugLogEntry>>(emptyList())
    val entries: StateFlow<List<DebugLogEntry>> = _entries.asStateFlow()

    fun info(category: DebugCategory, message: String, details: String? = null) {
        append(DebugLevel.INFO, category, message, details)
    }

    fun warn(category: DebugCategory, message: String, details: String? = null) {
        append(DebugLevel.WARN, category, message, details)
    }

    fun error(category: DebugCategory, message: String, throwable: Throwable? = null, details: String? = null) {
        val mergedDetails = listOfNotNull(
            details?.takeIf { it.isNotBlank() },
            throwable?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
        ).joinToString(" | ").ifBlank { null }
        append(DebugLevel.ERROR, category, message, mergedDetails)
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun exportAsText(): String {
        val list = _entries.value
        if (list.isEmpty()) return "SkyPulse Debug Log (empty)"
        return buildString {
            appendLine("=== SkyPulse Diagnostic Log (${list.size} events) ===")
            list.forEach { e ->
                append("[${e.timestamp}] [${e.level.tag}] [${e.category.label}] ${e.message}")
                if (!e.details.isNullOrBlank()) {
                    append(" — ${e.details}")
                }
                appendLine()
            }
        }
    }

    private fun append(
        level: DebugLevel,
        category: DebugCategory,
        message: String,
        details: String?
    ) {
        val safeMessage = sanitize(message).take(320)
        val safeDetails = details?.let { sanitize(it).take(500) }
        val timeStr = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val entry = DebugLogEntry(
            id = nextId.getAndIncrement(),
            timestamp = timeStr,
            level = level,
            category = category,
            message = safeMessage,
            details = safeDetails
        )

        val logTag = "SkyPulse-${category.name}"
        when (level) {
            DebugLevel.INFO -> Log.i(logTag, "$safeMessage${safeDetails?.let { " | $it" }.orEmpty()}")
            DebugLevel.WARN -> Log.w(logTag, "$safeMessage${safeDetails?.let { " | $it" }.orEmpty()}")
            DebugLevel.ERROR -> Log.e(logTag, "$safeMessage${safeDetails?.let { " | $it" }.orEmpty()}")
        }

        _entries.update { current ->
            val updated = listOf(entry) + current
            if (updated.size > MAX_ENTRIES) updated.take(MAX_ENTRIES) else updated
        }
    }

    private fun sanitize(input: String): String {
        return input
            .replace(emailRegex, "[redacted-email]")
            .replace(keyRegex, "[redacted-token]")
            .replace(packetRegex, "[redacted-e2ee-packet]")
            .replace(kvSecretRegex) { "${it.groupValues[1]}=[redacted]" }
            .replace(coordRegex, "[redacted-coords]")
    }
}
