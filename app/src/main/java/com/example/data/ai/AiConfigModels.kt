package com.example.data.ai

import java.net.URI
import java.util.Locale

enum class AiProviderMode(val label: String, val subtitle: String) {
    OFF("Off (Private)", "Zero AI calls — 100% weather telemetry only"),
    GEMINI("Built-in Gemini", "Keyless Gemini AI via Firebase App Check"),
    CUSTOM_OPENAI_COMPATIBLE("Custom AI", "Bring your own HTTPS OpenAI-compatible API")
}

data class CustomAiPreset(
    val name: String,
    val baseUrl: String,
    val defaultModel: String
)

val CUSTOM_AI_PRESETS = listOf(
    CustomAiPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    CustomAiPreset("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
    CustomAiPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    CustomAiPreset("Mistral", "https://api.mistral.ai/v1", "mistral-small-latest")
)

/**
 * Granular AI provider & per-feature configuration.
 * Default is strictly OFF so zero AI requests or UI clutter appear unless opted in.
 */
data class AiFeatureConfig(
    val providerMode: AiProviderMode = AiProviderMode.OFF,
    val dailySummaryEnabled: Boolean = false,
    val copilotChatEnabled: Boolean = false,
    val voiceCommandsEnabled: Boolean = false,
    val radarAiAnalysisEnabled: Boolean = false,
    val liveStormSearchEnabled: Boolean = false,
    val customBaseUrl: String = "https://api.openai.com/v1",
    val customModelName: String = "gpt-4o-mini"
) {
    val isProviderEnabled: Boolean
        get() = providerMode != AiProviderMode.OFF

    val isDailySummaryActive: Boolean
        get() = isProviderEnabled && dailySummaryEnabled

    val isCopilotChatActive: Boolean
        get() = isProviderEnabled && copilotChatEnabled

    val isVoiceCommandsActive: Boolean
        get() = isProviderEnabled && voiceCommandsEnabled

    val isRadarAiActive: Boolean
        get() = isProviderEnabled && radarAiAnalysisEnabled

    val isLiveStormSearchActive: Boolean
        get() = providerMode == AiProviderMode.GEMINI && liveStormSearchEnabled

    val isCopilotTabVisible: Boolean
        get() = isCopilotChatActive || isVoiceCommandsActive

    val enabledFeatureCount: Int
        get() = if (!isProviderEnabled) {
            0
        } else {
            listOf(
                isDailySummaryActive,
                isCopilotChatActive,
                isVoiceCommandsActive,
                isRadarAiActive,
                isLiveStormSearchActive
            ).count { it }
        }

    fun statusBadgeLabel(): String = when (providerMode) {
        AiProviderMode.OFF -> "Off (Private)"
        AiProviderMode.GEMINI -> "Gemini • $enabledFeatureCount on"
        AiProviderMode.CUSTOM_OPENAI_COMPATIBLE -> "Custom AI • $enabledFeatureCount on"
    }

    fun withProviderMode(nextMode: AiProviderMode): AiFeatureConfig {
        if (nextMode == AiProviderMode.OFF) {
            return copy(providerMode = AiProviderMode.OFF)
        }
        val anySelected = dailySummaryEnabled || copilotChatEnabled || voiceCommandsEnabled ||
            radarAiAnalysisEnabled || liveStormSearchEnabled
        return if (!anySelected) {
            copy(
                providerMode = nextMode,
                dailySummaryEnabled = true,
                copilotChatEnabled = true,
                voiceCommandsEnabled = nextMode == AiProviderMode.GEMINI,
                radarAiAnalysisEnabled = true,
                liveStormSearchEnabled = nextMode == AiProviderMode.GEMINI
            )
        } else {
            copy(providerMode = nextMode)
        }
    }
}

sealed interface EndpointValidationResult {
    data class Valid(val chatCompletionsUrl: String, val host: String) : EndpointValidationResult
    data class Invalid(val reason: String) : EndpointValidationResult
}

/**
 * Validates user-supplied custom AI endpoints:
 * - Strictly requires HTTPS (prevents cleartext token interception)
 * - Blocks userinfo credentials in URLs
 * - Blocks loopback, private RFC1918, and link-local cloud metadata addresses
 * - Normalizes base URLs cleanly to /chat/completions
 */
object CustomEndpointValidator {
    fun validateAndNormalize(rawUrl: String): EndpointValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return EndpointValidationResult.Invalid("Enter an HTTPS API endpoint URL.")
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return EndpointValidationResult.Invalid("Invalid URL format.")
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return EndpointValidationResult.Invalid("Custom AI endpoint must use https:// for security.")
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return EndpointValidationResult.Invalid("Do not embed credentials inside the URL.")
        }
        val host = uri.host?.trim()?.lowercase(Locale.US)?.removePrefix("[")?.removeSuffix("]")
            ?: return EndpointValidationResult.Invalid("Endpoint URL must include a valid domain host.")

        if (isBlockedHost(host)) {
            return EndpointValidationResult.Invalid("Local, loopback, and private network addresses are not permitted.")
        }

        val normalizedBase = trimmed.trimEnd('/')
        val endpoint = when {
            normalizedBase.endsWith("/chat/completions", ignoreCase = true) -> normalizedBase
            else -> "$normalizedBase/chat/completions"
        }
        return EndpointValidationResult.Valid(chatCompletionsUrl = endpoint, host = host)
    }

    private fun isBlockedHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
        if (host == "::1" || host == "0:0:0:0:0:0:0:1" || host == "0.0.0.0") return true
        if (host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) return true

        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return when {
                a == 0 || a == 10 || a == 127 -> true
                a == 169 && b == 254 -> true // Link-local / cloud metadata
                a == 172 && b in 16..31 -> true
                a == 192 && b == 168 -> true
                a == 100 && b in 64..127 -> true // CGNAT
                else -> false
            }
        }
        return false
    }
}
