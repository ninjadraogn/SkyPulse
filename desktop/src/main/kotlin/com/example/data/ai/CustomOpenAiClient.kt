package com.example.data.ai

import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Privacy-hardened client for user-configured HTTPS OpenAI-compatible AI providers.
 * - Validates HTTPS-only non-private endpoints via [CustomEndpointValidator]
 * - Dedicated OkHttpClient with NO HTTP body/header logging so user API keys can never leak
 */
class CustomOpenAiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun chatCompletion(
        baseUrl: String,
        modelName: String,
        apiKey: String?,
        systemPrompt: String,
        historyPairs: List<Pair<String, String>>,
        userMessage: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val validation = CustomEndpointValidator.validateAndNormalize(baseUrl)
        if (validation is EndpointValidationResult.Invalid) {
            return@withContext Result.failure(IllegalArgumentException(validation.reason))
        }
        val valid = validation as EndpointValidationResult.Valid
        val cleanModel = modelName.trim().take(120)
        if (cleanModel.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a model name in AI settings."))
        }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            historyPairs.takeLast(10).forEach { (role, text) ->
                val normalizedRole = if (role == "user") "user" else "assistant"
                put(JSONObject().put("role", normalizedRole).put("content", text.take(4000)))
            }
            put(JSONObject().put("role", "user").put("content", userMessage.take(8000)))
        }

        val payload = JSONObject()
            .put("model", cleanModel)
            .put("messages", messages)
            .put("temperature", 0.4)

        val requestBuilder = Request.Builder()
            .url(valid.chatCompletionsUrl)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))

        val trimmedKey = apiKey?.trim().orEmpty()
        if (trimmedKey.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $trimmedKey")
        }

        AppDebugLogger.info(
            DebugCategory.AI,
            "Invoking Custom AI (${valid.host})",
            "model=$cleanModel"
        )

        try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val code = response.code
                    val hint = when (code) {
                        401, 403 -> "Custom AI authentication failed (HTTP $code). Verify your API key."
                        404 -> "Custom AI endpoint or model not found (HTTP 404). Check Base URL and Model ID."
                        429 -> "Custom AI provider rate limit reached (HTTP 429). Please retry shortly."
                        else -> "Custom AI provider returned HTTP $code."
                    }
                    AppDebugLogger.warn(DebugCategory.AI, "Custom AI HTTP $code (${valid.host})")
                    return@withContext Result.failure(IllegalStateException(hint))
                }

                val root = JSONObject(bodyText)
                val choices = root.optJSONArray("choices")
                val firstChoice = choices?.optJSONObject(0)
                val content = firstChoice?.optJSONObject("message")?.optString("content")?.trim().orEmpty()

                if (content.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Custom AI provider returned an empty reply."))
                }
                AppDebugLogger.info(
                    DebugCategory.AI,
                    "Custom AI response received (${content.length} chars)",
                    "host=${valid.host}"
                )
                Result.success(content)
            }
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.AI, "Custom AI request failed (${valid.host})", e.javaClass.simpleName)
            Result.failure(
                IllegalStateException("Unable to reach custom AI provider (${valid.host}). Check connection and settings.")
            )
        }
    }
}
