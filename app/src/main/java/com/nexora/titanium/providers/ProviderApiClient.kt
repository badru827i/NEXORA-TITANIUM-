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
        apiKey: String,
        conversationContext: String
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw ProviderApiException("This account has no saved credential.")
        val json = when (account.provider) {
            ProviderType.OPENAI -> JSONObject()
                .put("model", account.model)
                .put("input", conversationContext)
                .put("store", false)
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
                .header("Authorization", "Bearer $apiKey")
            ProviderType.ANTHROPIC -> Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
            ProviderType.GEMINI -> {
                val safeModel = URLEncoder.encode(account.model, Charsets.UTF_8.name())
                Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
                    .header("x-goog-api-key", apiKey)
            }
        }
        val request = builder.post(requestBody).build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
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
            parseResponse(account.provider, raw)
        }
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
