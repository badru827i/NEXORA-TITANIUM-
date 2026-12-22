package com.nexora.titanium.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ProviderApiException(
    message: String,
    val httpCode: Int? = null,
    val retryable: Boolean = false
) : Exception(message)

class ProviderApiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .build()

    suspend fun generate(
        account: ProviderAccount,
        credential: String,
        conversationContext: String,
        chatGptPlanOAuth: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (credential.isBlank()) throw ProviderApiException("This account has no saved credential.")
        val json = when (account.provider) {
            ProviderType.OPENAI -> JSONObject()
                .put("model", account.model)
                .put("input", conversationContext)
                .put("store", false)
                .put("stream", chatGptPlanOAuth)
            ProviderType.ANTHROPIC -> JSONObject()
                .put("model", account.model)
                .put("max_tokens", 1200)
                .put("messages", JSONArray().put(
                    JSONObject().put("role", "user").put("content", conversationContext)
                ))
            ProviderType.GEMINI -> JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", conversationContext))
                    )
                )
            )
        }
        val requestBody = json.toString().toRequestBody("application/json".toMediaType())
        val builder = when (account.provider) {
            ProviderType.OPENAI -> Request.Builder()
                .url("https://api.openai.com/v1/responses")
                .header("Authorization", "Bearer $credential")
            ProviderType.ANTHROPIC -> Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .header("x-api-key", credential)
                .header("anthropic-version", "2023-06-01")
            ProviderType.GEMINI -> {
                val safeModel = URLEncoder.encode(account.model, Charsets.UTF_8.name())
                Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
                    .header("x-goog-api-key", credential)
            }
        }
        val request = builder.post(requestBody).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                val detail = runCatching {
                    val error = JSONObject(raw)
                    error.optJSONObject("error")?.optString("message")
                        ?.takeIf { !it.isNullOrBlank() }
                        ?: error.optString("message")
                }.getOrNull().orEmpty()
                val retryable = response.code == 408 || response.code == 429 || response.code >= 500
                val safeDetail = detail.take(240).ifBlank { "Provider returned HTTP ${response.code}." }
                throw ProviderApiException(safeDetail, response.code, retryable)
            }
            if (account.provider == ProviderType.OPENAI && chatGptPlanOAuth) {
                parseOpenAiEventStream(response.body?.source())
            } else {
                val raw = response.body?.string().orEmpty()
                parseResponse(account.provider, raw)
            }
        }
    }

    private fun parseOpenAiEventStream(source: okio.BufferedSource?): String {
        if (source == null) throw ProviderApiException("OpenAI stream response was empty.")
        val output = StringBuilder()
        var completed = false
        while (true) {
            val line = source.readUtf8Line() ?: break
            if (!line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data.isBlank() || data == "[DONE]") continue
            val event = runCatching { JSONObject(data) }.getOrNull() ?: continue
            when (event.optString("type")) {
                "response.output_text.delta" -> output.append(event.optString("delta"))
                "response.completed" -> completed = true
                "response.failed", "response.incomplete", "error" -> {
                    val error = event.optJSONObject("response")?.optJSONObject("error")
                        ?: event.optJSONObject("error")
                    val code = error?.optString("code").orEmpty()
                    val detail = error?.optString("message")
                        ?: "OpenAI response stream did not complete."
                    val retryable = code == "subscription_sharing_usage_limit_exceeded" ||
                        code == "subscription_sharing_usage_unavailable"
                    throw ProviderApiException(detail.take(240), retryable = retryable)
                }
            }
        }
        if (!completed) throw ProviderApiException("OpenAI stream ended before response.completed.")
        if (output.isBlank()) throw ProviderApiException("OpenAI returned no readable text.")
        return output.toString()
    }

    private fun parseResponse(provider: ProviderType, raw: String): String {
        val json = JSONObject(raw)
        val text = when (provider) {
            ProviderType.OPENAI -> {
                json.optString("output_text").takeIf { it.isNotBlank() } ?: run {
                    val output = json.optJSONArray("output") ?: JSONArray()
                    buildString {
                        for (i in 0 until output.length()) {
                            val content = output.optJSONObject(i)?.optJSONArray("content") ?: continue
                            for (j in 0 until content.length()) {
                                val item = content.optJSONObject(j) ?: continue
                                if (item.optString("type") == "output_text") append(item.optString("text"))
                            }
                        }
                    }
                }
            }
            ProviderType.ANTHROPIC -> {
                val content = json.optJSONArray("content") ?: JSONArray()
                buildString {
                    for (i in 0 until content.length()) {
                        val item = content.optJSONObject(i) ?: continue
                        if (item.optString("type") == "text") append(item.optString("text"))
                    }
                }
            }
            ProviderType.GEMINI -> {
                json.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.let { parts ->
                        buildString {
                            for (i in 0 until parts.length()) {
                                append(parts.optJSONObject(i)?.optString("text").orEmpty())
                            }
                        }
                    }.orEmpty()
            }
        }
        if (text.isBlank()) throw ProviderApiException("Provider returned no readable text.")
        return text
    }
}
