package com.example.data.ai

import android.util.Log
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.roundToInt

private const val TAG = "MeteorologyAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val DEEP_THINKING_TIMEOUT_MS = 50_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

enum class AiChatMode(val label: String, val subtitle: String) {
    FAST("Fast Lite", "Low-latency voice & quick answers"),
    SEARCH("Live Search", "Google Search grounded weather news"),
    DEEP_THINKING("Deep Think", "High-thinking multi-station storm analysis")
}

data class GroundingSource(
    val title: String,
    val uri: String
)

data class AiStreamEvent(
    val accumulatedText: String,
    val sources: List<GroundingSource> = emptyList(),
    val isComplete: Boolean = false
)

enum class VoiceCommandAction {
    READ_CONDITIONS,
    CHECK_ALERTS,
    OPEN_RADAR,
    COMPARE_STATIONS,
    OPEN_FORECAST,
    SWITCH_LOCATION,
    CHECK_AIR_QUALITY,
    CONVERSATIONAL_QUERY
}

data class VoiceIntentResult(
    val action: VoiceCommandAction,
    val spokenReply: String,
    val refinedQuery: String,
    val targetLocationName: String = ""
)

data class SynthesizedAudio(
    val bytes: ByteArray,
    val mimeType: String
)

class MeteorologyAiService(
    private val customClient: CustomOpenAiClient = CustomOpenAiClient()
) {

    private val systemPromptText =
        "You are SkyPulse Chief Meteorologist, a precise, calm, and actionable weather intelligence assistant. " +
            "You analyze multi-station weather telemetry (physical METAR/ASOS stations alongside ECMWF IFS, NOAA GFS, and DWD ICON models), " +
            "severe weather alerts, and Doppler radar movement. Keep answers clear, well-structured, safety-first during severe weather, " +
            "and concise enough to be read aloud cleanly when in voice mode."

    private val systemPrompt = content {
        text(systemPromptText)
    }

    // 1. Low-latency model (gemini-3.5-flash-lite with ThinkingLevel.MINIMAL)
    private val fastLiteModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    // 2. General / Search-grounded primary model (gemini-4-hydrogen with ThinkingLevel.LOW + Google Search)
    private val searchGroundedPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            systemInstruction = systemPrompt,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val searchGroundedFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = systemPrompt,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    // 3. High-thinking model (gemini-4-hydrogen with ThinkingLevel.HIGH, no maxOutputTokens cap)
    private val highThinkingModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            }
        )
    }

    // 4. Structured Voice Intent Router (low-latency JSON schema)
    private val voiceIntentSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = listOf(
                    "READ_CONDITIONS",
                    "CHECK_ALERTS",
                    "OPEN_RADAR",
                    "COMPARE_STATIONS",
                    "OPEN_FORECAST",
                    "SWITCH_LOCATION",
                    "CHECK_AIR_QUALITY",
                    "CONVERSATIONAL_QUERY"
                ),
                description = "The primary user intent from the spoken weather command."
            ),
            "spokenReply" to Schema.string(
                description = "A concise, natural spoken response (1-3 sentences) answering the command using the live telemetry."
            ),
            "refinedQuery" to Schema.string(
                description = "Cleaned text of what the user asked."
            ),
            "targetLocationName" to Schema.string(
                description = "City or location name if the user asked to switch cities or check weather in a different place, otherwise empty string."
            )
        )
    )

    private val voiceIntentModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceIntentSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    // 5. Gemini Expressive TTS model
    private val ttsModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallbackChain(
        attempts: List<Triple<String, GenerativeModel, Long>>,
        block: suspend (GenerativeModel) -> T
    ): T {
        var lastTransient: Exception? = null
        for ((index, attempt) in attempts.withIndex()) {
            val (label, model, timeoutMs) = attempt
            val isLast = index == attempts.lastIndex
            try {
                AppDebugLogger.info(DebugCategory.AI, "Invoking $label", "timeout=${timeoutMs}ms")
                return withTimeout(timeoutMs) { block(model) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastTransient = e
                AppDebugLogger.warn(DebugCategory.AI, "$label timed out (${timeoutMs}ms)", if (isLast) "No further fallback" else "Trying fallback")
                Log.w(TAG, "$label timed out after ${timeoutMs}ms", e)
                if (isLast) throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val transient = isTransientAiFailure(e)
                if (!transient || isLast) {
                    AppDebugLogger.error(DebugCategory.AI, "$label failed", e)
                    throw e
                }
                lastTransient = e
                AppDebugLogger.warn(DebugCategory.AI, "$label transient error -> failing over", e.message)
                Log.w(TAG, "$label hit transient failure; trying next fallback", e)
            }
        }
        throw lastTransient ?: IllegalStateException("All AI attempts failed.")
    }

    /**
     * Transcribes recorded WAV microphone audio using Gemini multimodal audio input.
     */
    suspend fun transcribeAudio(
        wavBytes: ByteArray,
        aiConfig: AiFeatureConfig = AiFeatureConfig()
    ): Result<String> {
        if (aiConfig.providerMode != AiProviderMode.GEMINI || !aiConfig.isVoiceCommandsActive) {
            return Result.failure(
                IllegalStateException("Voice transcription requires Built-in Gemini with Voice Commands enabled in AI Settings.")
            )
        }
        return try {
            val prompt = content {
                inlineData(wavBytes, "audio/wav")
                text("Transcribe the spoken audio accurately into plain English text. Return only the spoken words without timestamps, commentary, or quotes.")
            }
            val text = withTimeout(PRIMARY_TIMEOUT_MS) {
                val sb = StringBuilder()
                fastLiteModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            if (text.isBlank()) {
                AppDebugLogger.warn(DebugCategory.VOICE, "Audio transcription returned empty text")
                Result.failure(IllegalStateException("No speech detected in audio recording."))
            } else {
                AppDebugLogger.info(DebugCategory.VOICE, "Audio transcribed (${wavBytes.size / 1024} KB)", text)
                Result.success(text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            AppDebugLogger.error(DebugCategory.VOICE, "Audio transcription failed", e)
            Result.failure(e)
        }
    }

    /**
     * Low-latency voice command router + live weather voice conversation response.
     */
    suspend fun interpretVoiceCommand(
        transcript: String,
        weatherBundle: WeatherBundle?,
        useFahrenheit: Boolean,
        useMph: Boolean,
        aiConfig: AiFeatureConfig = AiFeatureConfig(),
        customApiKey: String? = null
    ): Result<VoiceIntentResult> {
        if (!aiConfig.isVoiceCommandsActive) {
            return Result.failure(IllegalStateException("Voice Commands are disabled in AI Settings."))
        }
        return try {
            val contextSummary = buildTelemetryContext(weatherBundle, useFahrenheit, useMph)
            val prompt = """
                Live multi-station weather telemetry:
                $contextSummary

                User spoken command: "$transcript"

                Choose the best action:
                - SWITCH_LOCATION if user asks to switch to, open, or check weather for a specific city or place (put the city name in targetLocationName).
                - CHECK_AIR_QUALITY if user asks about air quality, AQI, pollen, smoke, or UV index.
                - READ_CONDITIONS if user wants current weather, temperature, wind, or a full conditions readout for the active city.
                - CHECK_ALERTS if user asks about severe weather, warnings, advisories, or storm danger.
                - OPEN_RADAR if user asks to see radar, rain map, storm cells, or satellite.
                - COMPARE_STATIONS if user asks about station accuracy, ECMWF/NOAA/METAR comparison, or sensor spread.
                - OPEN_FORECAST if user asks to view hourly or 10-day forecast.
                - CONVERSATIONAL_QUERY for any other weather question (clothing, commute, travel, umbrella, outdoor plans).

                Write a crisp, natural spokenReply (1 to 3 sentences, plain spoken words without markdown symbols) using the live telemetry.
                Return ONLY valid JSON with keys: action, spokenReply, refinedQuery, targetLocationName.
            """.trimIndent()

            val jsonStr = if (aiConfig.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) {
                val res = customClient.chatCompletion(
                    baseUrl = aiConfig.customBaseUrl,
                    modelName = aiConfig.customModelName,
                    apiKey = customApiKey,
                    systemPrompt = systemPromptText,
                    historyPairs = emptyList(),
                    userMessage = prompt
                )
                val raw = res.getOrElse { return Result.failure(it) }
                raw.substringAfter("{").let { "{${it.substringBeforeLast("}")}}" }
            } else {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    val sb = StringBuilder()
                    voiceIntentModel.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }
            }

            if (jsonStr.isBlank()) {
                return Result.failure(IllegalStateException("Empty voice command response."))
            }

            val obj = JSONObject(jsonStr)
            val actionRaw = obj.optString("action", "CONVERSATIONAL_QUERY")
            val action = enumValues<VoiceCommandAction>().firstOrNull { it.name == actionRaw }
                ?: VoiceCommandAction.CONVERSATIONAL_QUERY
            val reply = obj.optString("spokenReply", "Here are the latest weather conditions.")
            val refined = obj.optString("refinedQuery", transcript)
            val targetLoc = obj.optString("targetLocationName", "").trim()
            Result.success(VoiceIntentResult(action, reply, refined, targetLoc))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice command interpretation failed", e)
            Result.failure(e)
        }
    }

    /**
     * Multi-turn streaming Meteorologist Chat supporting Built-in Gemini OR user-configured Custom AI.
     */
    fun streamMeteorologistChat(
        userMessage: String,
        historyPairs: List<Pair<String, String>>,
        mode: AiChatMode,
        weatherBundle: WeatherBundle?,
        useFahrenheit: Boolean,
        useMph: Boolean,
        aiConfig: AiFeatureConfig = AiFeatureConfig(),
        customApiKey: String? = null
    ): Flow<AiStreamEvent> = flow {
        if (!aiConfig.isProviderEnabled) {
            throw IllegalStateException("AI is currently turned off. Enable Gemini or Custom AI in Settings.")
        }

        val telemetry = buildTelemetryContext(weatherBundle, useFahrenheit, useMph)
        val enrichedPrompt = buildString {
            append("[Live Telemetry Context]\n")
            append(telemetry)
            append("\n\n[User Request]\n")
            append(userMessage)
        }

        if (aiConfig.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) {
            val res = customClient.chatCompletion(
                baseUrl = aiConfig.customBaseUrl,
                modelName = aiConfig.customModelName,
                apiKey = customApiKey,
                systemPrompt = systemPromptText,
                historyPairs = historyPairs,
                userMessage = enrichedPrompt
            )
            val reply = res.getOrThrow()
            emit(AiStreamEvent(accumulatedText = reply, sources = emptyList(), isComplete = true))
            return@flow
        }

        val chatHistory: List<Content> = historyPairs.takeLast(12).map { (role, text) ->
            content(role = if (role == "user") "user" else "model") { text(text) }
        }

        val attempts = when (mode) {
            AiChatMode.FAST -> listOf(
                Triple("gemini-3.5-flash-lite (MINIMAL)", fastLiteModel, PRIMARY_TIMEOUT_MS)
            )
            AiChatMode.SEARCH -> listOf(
                Triple("gemini-4-hydrogen + Search", searchGroundedPrimaryModel, PRIMARY_TIMEOUT_MS),
                Triple("gemini-3.5-flash-lite + Search", searchGroundedFallbackModel, 20_000L),
                Triple("gemini-3.5-flash-lite (Telemetry Fallback)", fastLiteModel, FALLBACK_TIMEOUT_MS)
            )
            AiChatMode.DEEP_THINKING -> listOf(
                Triple("gemini-4-hydrogen (HIGH Thinking)", highThinkingModel, DEEP_THINKING_TIMEOUT_MS),
                Triple("gemini-3.5-flash-lite (Fallback)", fastLiteModel, FALLBACK_TIMEOUT_MS)
            )
        }

        val collectedSources = LinkedHashMap<String, GroundingSource>()
        val finalBuffer = StringBuilder()

        val result = runWithFallbackChain(attempts) { model ->
            finalBuffer.clear()
            collectedSources.clear()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    finalBuffer.append(delta)
                }
                val chunks = chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks
                chunks?.forEach { gChunk ->
                    val web = gChunk.web
                    val uri = web?.uri.orEmpty()
                    if (uri.startsWith("https://")) {
                        val title = web?.title?.takeIf { it.isNotBlank() } ?: uri
                        collectedSources[uri] = GroundingSource(title = title, uri = uri)
                    }
                }
                if (finalBuffer.isNotEmpty()) {
                    emit(
                        AiStreamEvent(
                            accumulatedText = finalBuffer.toString(),
                            sources = collectedSources.values.toList(),
                            isComplete = false
                        )
                    )
                }
            }
            finalBuffer.toString()
        }

        AppDebugLogger.info(
            DebugCategory.AI,
            "Completed ${mode.label} response (${result.length} chars)",
            "Grounded sources=${collectedSources.size}"
        )

        emit(
            AiStreamEvent(
                accumulatedText = result,
                sources = collectedSources.values.toList(),
                isComplete = true
            )
        )
    }

    /**
     * Synthesizes natural spoken narration via Gemini TTS only when Built-in Gemini + Voice Commands are active.
     * Otherwise fails fast so caller uses 100% private on-device Android TTS.
     */
    suspend fun synthesizeSpeech(
        narrationText: String,
        aiConfig: AiFeatureConfig = AiFeatureConfig()
    ): Result<SynthesizedAudio> {
        if (aiConfig.providerMode != AiProviderMode.GEMINI || !aiConfig.isVoiceCommandsActive) {
            return Result.failure(IllegalStateException("Using on-device private speech synthesis."))
        }
        return try {
            val clean = narrationText.replace(Regex("[*_#`]+"), " ").trim().take(1200)
            if (clean.isBlank()) {
                return Result.failure(IllegalArgumentException("Narration text is empty."))
            }
            val response = withTimeout(20_000L) {
                ttsModel.generateContent("Read the following weather report aloud in a clear, calm broadcast voice:\n$clean")
            }
            val audioPart = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.startsWith("audio/") }

            if (audioPart != null && audioPart.inlineData.isNotEmpty()) {
                AppDebugLogger.info(
                    DebugCategory.VOICE,
                    "Gemini TTS synthesized ${audioPart.inlineData.size / 1024} KB",
                    "mime=${audioPart.mimeType}"
                )
                Result.success(SynthesizedAudio(audioPart.inlineData, audioPart.mimeType))
            } else {
                AppDebugLogger.warn(DebugCategory.VOICE, "Gemini TTS returned no inline audio; using local TTS fallback")
                Result.failure(IllegalStateException("Gemini TTS returned no inline audio bytes."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini TTS synthesis unavailable; caller will use fallback speech", e)
            AppDebugLogger.warn(DebugCategory.VOICE, "Gemini TTS unavailable -> local TTS fallback", e.message)
            Result.failure(e)
        }
    }

    fun buildSpokenWeatherBriefing(
        bundle: WeatherBundle,
        useFahrenheit: Boolean,
        useMph: Boolean
    ): String {
        val c = bundle.consensus
        val temp = WeatherFormatters.formatTempWithUnit(c.temperatureC, useFahrenheit)
        val feels = WeatherFormatters.formatTempWithUnit(c.feelsLikeC, useFahrenheit)
        val wind = WeatherFormatters.formatWind(c.windSpeedKmh, useMph)
        val dir = WeatherFormatters.windCardinal(c.windDirectionDeg)
        val alertClause = if (bundle.alerts.isEmpty()) {
            "There are currently no active severe weather alerts."
        } else {
            val top = bundle.alerts.first()
            "Attention: ${bundle.alerts.size} active weather alert${if (bundle.alerts.size > 1) "s" else ""}. " +
                "Top alert: ${top.event}, severity ${top.severity.label}. ${top.headline}"
        }
        return "Current conditions for ${bundle.location.displayTitle}, aggregated across ${c.activeStationCount} weather stations " +
            "with ${c.agreementScorePercent} percent station agreement. " +
            "It is $temp and ${c.conditionTitle}, feeling like $feels. " +
            "Humidity is ${c.humidityPercent} percent, wind is $wind from the $dir, " +
            "and barometric pressure is ${c.pressureHpa.roundToInt()} hectopascals. $alertClause"
    }

    fun buildAirQualitySpokenBriefing(bundle: WeatherBundle): String {
        val aq = bundle.airQuality
        val uv = aq?.uvIndex ?: bundle.consensus.uvIndex
        val uvWord = when {
            uv < 3.0 -> "low"
            uv < 6.0 -> "moderate"
            uv < 8.0 -> "high"
            else -> "very high"
        }
        return if (aq != null) {
            "Air quality in ${bundle.location.displayTitle} is ${aq.categoryLabel}, with a U.S. AQI of ${aq.usAqi}. " +
                (aq.pm25?.let { "Fine particulate PM 2.5 is ${String.format("%.1f", it)} micrograms per cubic meter. " } ?: "") +
                "The UV index is ${String.format("%.1f", uv)}, which is $uvWord."
        } else {
            "Air quality sensor readings are currently unavailable for ${bundle.location.displayTitle}, " +
                "and the UV index is ${String.format("%.1f", uv)}, which is $uvWord."
        }
    }

    /**
     * Generates a Daily AI Weather Summary via Built-in Gemini or Custom AI when enabled.
     */
    suspend fun generateDailyWeatherSummary(
        bundle: WeatherBundle,
        useFahrenheit: Boolean,
        useMph: Boolean,
        tone: com.example.data.weather.SummaryTone = com.example.data.weather.SummaryTone.FRIENDLY,
        aiConfig: AiFeatureConfig = AiFeatureConfig(),
        customApiKey: String? = null
    ): Result<String> {
        if (!aiConfig.isDailySummaryActive) {
            return Result.success("")
        }
        return try {
            val contextSummary = buildTelemetryContext(bundle, useFahrenheit, useMph)
            val toneInstruction = when (tone) {
                com.example.data.weather.SummaryTone.MINIMAL ->
                    "Write an ultra-concise 1-sentence plain-text weather summary (under 22 words, strictly data-first, no fluff, no markdown) covering remaining conditions today, high/low, and any precipitation or alert."
                com.example.data.weather.SummaryTone.FRIENDLY ->
                    "Write a helpful, friendly, plain-text 2-sentence daily weather summary (under 42 words total, no bullet points, no markdown, no asterisks) telling the user what to expect for the rest of today, any rain or severe alerts to watch for, and a practical clothing tip."
                com.example.data.weather.SummaryTone.SASSY ->
                    "Write a playful, witty, slightly sassy plain-text 1-to-2 sentence weather quip (under 36 words, PG-13, no markdown, no hashtags) accurately describing the remaining weather today and giving a cheeky outfit or umbrella tip."
            }
            val prompt = """
                Live multi-station weather telemetry:
                $contextSummary

                $toneInstruction
            """.trimIndent()

            val text = if (aiConfig.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) {
                customClient.chatCompletion(
                    baseUrl = aiConfig.customBaseUrl,
                    modelName = aiConfig.customModelName,
                    apiKey = customApiKey,
                    systemPrompt = systemPromptText,
                    historyPairs = emptyList(),
                    userMessage = prompt
                ).getOrElse { "" }
            } else {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    val sb = StringBuilder()
                    fastLiteModel.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString().trim()
                }
            }
            if (text.isBlank()) {
                Result.success(buildFallbackToneSummary(bundle, useFahrenheit, useMph, tone))
            } else {
                AppDebugLogger.info(DebugCategory.AI, "Generated Daily AI Weather Summary (${tone.label}, ${text.length} chars)")
                Result.success(text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.AI, "Daily AI summary fallback (${tone.label})", e.message)
            Result.success(buildFallbackToneSummary(bundle, useFahrenheit, useMph, tone))
        }
    }

    fun buildFallbackToneSummary(
        bundle: WeatherBundle,
        useFahrenheit: Boolean,
        useMph: Boolean,
        tone: com.example.data.weather.SummaryTone
    ): String {
        val c = bundle.consensus
        val today = bundle.daily.firstOrNull()
        val tempNow = WeatherFormatters.formatTempWithUnit(c.temperatureC, useFahrenheit)
        val hi = today?.let { WeatherFormatters.formatTemp(it.tempMaxC, useFahrenheit) } ?: tempNow
        val lo = today?.let { WeatherFormatters.formatTemp(it.tempMinC, useFahrenheit) } ?: tempNow
        val remProb = today?.precipProbability ?: 0
        val cond = c.conditionTitle
        val badge = today?.secondaryPrecipBadge
        val topAlert = bundle.alerts.firstOrNull()?.event

        return when (tone) {
            com.example.data.weather.SummaryTone.MINIMAL -> buildString {
                append("$tempNow, $cond. High $hi / Low $lo, $remProb% rain remaining")
                if (badge != null) append(" ($badge)")
                if (topAlert != null) append(" • $topAlert active")
                append(".")
            }
            com.example.data.weather.SummaryTone.FRIENDLY -> buildString {
                append("It's $tempNow with $cond right now, heading for a high of $hi and low of $lo. ")
                when {
                    topAlert != null -> append("Keep an eye on the active $topAlert and stay safe outdoors.")
                    remProb >= 45 -> append("Expect a $remProb% chance of rain ahead — toss a light rain jacket in your bag.")
                    badge != null -> append("Mostly dry during the day with just $badge to note.")
                    else -> append("Remaining hours look dry with ${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)} winds — great window to get outside.")
                }
            }
            com.example.data.weather.SummaryTone.SASSY -> buildString {
                when {
                    topAlert != null -> append("$tempNow and $cond with a $topAlert crashing the party — maybe don't pick today to be a hero.")
                    remProb >= 55 -> append("It's $tempNow with a $remProb% chance the sky ruins your hair ($hi/$lo). Grab an umbrella unless you enjoy dramatic entrances.")
                    c.temperatureC <= 5.0 -> append("$tempNow and $cond — officially coat-and-complaints weather (high of $hi). Layer up.")
                    c.temperatureC >= 31.0 -> append("$tempNow and climbing to $hi — Mother Nature left the oven on. Hydrate like it's your job.")
                    badge != null -> append("$tempNow and $cond for your waking hours, plus a sneaky $badge trying to keep you humble.")
                    else -> append("$tempNow, $cond, and zero rain drama ($hi/$lo). Go outside before the forecast changes its mind.")
                }
            }
        }
    }

    fun buildTelemetryContext(
        bundle: WeatherBundle?,
        useFahrenheit: Boolean,
        useMph: Boolean
    ): String {
        if (bundle == null) return "No live weather telemetry loaded yet."
        val c = bundle.consensus
        val sb = StringBuilder()
        sb.appendLine("Location: ${bundle.location.displayTitle} (${bundle.location.country}), lat=${bundle.location.latitude}, lon=${bundle.location.longitude}")
        sb.appendLine(
            "Consensus (${c.activeStationCount} stations, ${c.agreementScorePercent}% agreement, spread ${WeatherFormatters.formatTempSpread(c.tempSpreadC, useFahrenheit)}): " +
                "${WeatherFormatters.formatTempWithUnit(c.temperatureC, useFahrenheit)} (feels like ${WeatherFormatters.formatTempWithUnit(c.feelsLikeC, useFahrenheit)}), " +
                "${c.conditionTitle}, humidity ${c.humidityPercent}%, wind ${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)} ${WeatherFormatters.windCardinal(c.windDirectionDeg)} " +
                "(gusts ${WeatherFormatters.formatWind(c.windGustKmh, useMph)}), pressure ${c.pressureHpa.roundToInt()} hPa, UV ${String.format("%.1f", c.uvIndex)}, visibility ${String.format("%.1f", c.visibilityKm)} km."
        )
        sb.appendLine("Station Breakdown:")
        bundle.stations.take(6).forEach { s ->
            sb.appendLine(
                "- ${s.stationId} (${s.stationName}, ${s.sourceType.name}): ${WeatherFormatters.formatTempWithUnit(s.temperatureC, useFahrenheit)}, ${s.conditionLabel}" +
                    (s.windSpeedKmh?.let { ", wind ${WeatherFormatters.formatWind(it, useMph)}" } ?: "") +
                    (s.pressureHpa?.let { ", pressure ${it.roundToInt()} hPa" } ?: "")
            )
        }
        if (bundle.alerts.isNotEmpty()) {
            sb.appendLine("Active Severe Alerts (${bundle.alerts.size}):")
            bundle.alerts.take(4).forEach { a ->
                sb.appendLine("- [${a.severity.label}] ${a.event}: ${a.headline}")
            }
        } else {
            sb.appendLine("Active Severe Alerts: None")
        }
        if (bundle.daily.isNotEmpty()) {
            sb.appendLine("Upcoming 3-Day Outlook:")
            bundle.daily.take(3).forEach { d ->
                sb.appendLine(
                    "- ${d.dayLabel}: High ${WeatherFormatters.formatTempWithUnit(d.tempMaxC, useFahrenheit)}, " +
                        "Low ${WeatherFormatters.formatTempWithUnit(d.tempMinC, useFahrenheit)}, " +
                        "Precip ${d.precipProbability}%, ${WeatherFormatters.wmoConditionTitle(d.weatherCode)}"
                )
            }
        }
        return sb.toString()
    }
}
