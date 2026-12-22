package com.nexora.titanium.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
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
        val body = when (account.provider) {
            ProviderType.OPENAI -> openAiRequest(account.model, conversationContext)
            ProviderType.ANTHROPIC -> anthropicRequest(account.model, conversationContext)
            ProviderType.GEMINI -> geminiRequest(account.model, conversationContext)
        }
        execute(account.provider, apiKey, body)
    }

    private fun openAiRequest(model: String, prompt: String): Request {
        val payload = JSONObject()
            .put("model", model)
            .put("input", prompt)
            .put("store", false)
        return Request.Builder()
            .url("https://api.openai.com/v1/responses")
            .header("Authorization", "Bearer __API_KEY__")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun anthropicRequest(model: String, prompt: String): Request {
        val payload = JSONObject()
            .put("model", model)
            .put("max_tokens", 1200)
            .put("messages", JSONArray().put(
                JSONObject().put("role", "user").put("content", prompt)
            ))
        return Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", "__API_KEY__")
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun geminiRequest(model: String, prompt: String): Request {
        val safeModel = URLEncoder.encode(model, Charsets.UTF_8.name())
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", prompt))
                )
            )
        )
        return Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
            .header("x-goog-api-key", "__API_KEY__")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun execute(provider: ProviderType, apiKey: String, template: Request): String {
        val request = template.newBuilder()
            .header("Authorization", template.header("Authorization")?.replace("__API_KEY__", apiKey) ?: "")
            .header("x-api-key", template.header("x-api-key")?.replace("__API_KEY__", apiKey) ?: "")
            .header("x-goog-api-key", template.header("x-goog-api-key")?.replace("__API_KEY__", apiKey) ?: "")
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                        ?: JSONObject(raw).optString("message")
                }.getOrNull().orEmpty()
                val retryable = response.code == 408 || response.code == 429 || response.code >= 500
                val safeDetail = detail.take(240).ifBlank { "Provider returned HTTP ${response.code}." }
                throw ProviderApiException(safeDetail, response.code, retryable)
            }
            return parseResponse(provider, raw)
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
                                if (item.optString("type") == "output_text") {
                                    append(item.optString("text"))
                                }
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
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
            }
        }
        if (text.isBlank()) throw ProviderApiException("Provider returned no readable text.")
        return text
    }
}
