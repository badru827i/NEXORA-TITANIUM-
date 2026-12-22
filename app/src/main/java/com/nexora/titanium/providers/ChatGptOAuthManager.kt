package com.nexora.titanium.providers

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jose4j.jwk.HttpsJwks
import org.jose4j.keys.resolvers.HttpsJwksVerificationKeyResolver
import org.jose4j.jwt.consumer.JwtConsumerBuilder
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ChatGptSession(
    val email: String,
    val subject: String,
    val clientId: String,
    val hostId: String,
    val accessToken: String,
    val refreshToken: String,
    val idToken: String,
    val expiresAtMillis: Long,
    val scopes: String
) {
    fun toJson(): String = JSONObject()
        .put("email", email)
        .put("subject", subject)
        .put("client_id", clientId)
        .put("host_id", hostId)
        .put("access_token", accessToken)
        .put("refresh_token", refreshToken)
        .put("id_token", idToken)
        .put("expires_at", expiresAtMillis)
        .put("scopes", scopes)
        .toString()

    companion object {
        fun fromJson(value: String): ChatGptSession {
            val json = JSONObject(value)
            return ChatGptSession(
                email = json.getString("email"),
                subject = json.getString("subject"),
                clientId = json.getString("client_id"),
                hostId = json.getString("host_id"),
                accessToken = json.getString("access_token"),
                refreshToken = json.getString("refresh_token"),
                idToken = json.getString("id_token"),
                expiresAtMillis = json.getLong("expires_at"),
                scopes = json.optString("scopes")
            )
        }
    }
}

/**
 * OpenAI Sign in with ChatGPT flow for eligible open-source, locally hosted clients.
 * Uses loopback OAuth callback, PKCE, state/nonce validation, dynamic client registration,
 * ID-token signature validation and refresh-token rotation.
 */
class ChatGptOAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("nexora_chatgpt_oauth", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private fun stableHostId(): String {
        val saved = preferences.getString("host_id", null)
        if (!saved.isNullOrBlank()) return saved
        val created = "urn:uuid:${UUID.randomUUID()}"
        preferences.edit().putString("host_id", created).apply()
        return created
    }

    suspend fun signIn(activity: Activity): ChatGptSession = coroutineScope {
        val hostId = stableHostId()
        val verifier = randomUrlSafe(48)
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        val state = randomUrlSafe(32)
        val nonce = randomUrlSafe(32)
        val server = withContext(Dispatchers.IO) {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 180_000 }
        }
        val redirectUri = "http://127.0.0.1:${server.localPort}/auth/callback"

        try {
            val callbackTask = async(Dispatchers.IO) { acceptCallback(server) }
            val authorizeUri = Uri.parse("https://auth.openai.com/api/accounts/authorize")
                .buildUpon()
                .appendQueryParameter("client_id", "dynamic_agent_client")
                .appendQueryParameter("agent_name_hint", "NEXORA TITANIUM")
                .appendQueryParameter("ext_agent_host_id", hostId)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("redirect_uri", redirectUri)
                .appendQueryParameter("scope", "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct")
                .appendQueryParameter("resource", "https://api.openai.com/v1")
                .appendQueryParameter("state", state)
                .appendQueryParameter("nonce", nonce)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("code_challenge", challenge)
                .build()

            activity.startActivity(Intent(Intent.ACTION_VIEW, authorizeUri))
            val callback = withTimeout(180_000) { callbackTask.await() }
            if (callback["state"] != state) throw IllegalStateException("OAuth state validation failed.")
            callback["error"]?.let { throw IllegalStateException("ChatGPT authorization failed: $it") }
            val code = callback["code"].orEmpty()
            val issuedClientId = callback["client_id"].orEmpty()
            if (code.isBlank() || issuedClientId.isBlank()) {
                throw IllegalStateException("ChatGPT registration did not return an authorization code and issued client ID.")
            }

            val token = withContext(Dispatchers.IO) { exchangeCode(code, verifier, redirectUri, issuedClientId) }
            val idToken = token.getString("id_token")
            val scopes = token.optString("scope")
            if (!scopes.split(" ").contains("chatgpt.tokens.use.direct")) {
                throw IllegalStateException("ChatGPT plan-use permission was not granted. Reconnect and approve the requested access.")
            }
            val identity = withContext(Dispatchers.IO) { validateIdToken(idToken, issuedClientId, nonce) }
            val expiresIn = token.optLong("expires_in", 3600L)
            ChatGptSession(
                email = identity.optString("email").ifBlank { "ChatGPT account" },
                subject = identity.getString("sub"),
                clientId = issuedClientId,
                hostId = hostId,
                accessToken = token.getString("access_token"),
                refreshToken = token.getString("refresh_token"),
                idToken = idToken,
                expiresAtMillis = System.currentTimeMillis() + expiresIn * 1000L,
                scopes = scopes
            )
        } finally {
            withContext(Dispatchers.IO) { runCatching { server.close() } }
        }
    }

    suspend fun refreshIfNeeded(sessionJson: String): ChatGptSession = withContext(Dispatchers.IO) {
        val session = ChatGptSession.fromJson(sessionJson)
        if (session.expiresAtMillis > System.currentTimeMillis() + 90_000L) return@withContext session

        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", session.clientId)
            .add("refresh_token", session.refreshToken)
            .add("resource", "https://api.openai.com/v1")
            .build()
        val request = Request.Builder()
            .url("https://auth.openai.com/api/accounts/oauth/token")
            .post(body)
            .build()
        val json = executeJson(request)
        val newRefresh = json.optString("refresh_token").ifBlank { session.refreshToken }
        val newScopes = json.optString("scope").ifBlank { session.scopes }
        if (!newScopes.split(" ").contains("chatgpt.tokens.use.direct")) {
            throw IllegalStateException("Refreshed ChatGPT session no longer has plan-use permission.")
        }
        session.copy(
            accessToken = json.getString("access_token"),
            refreshToken = newRefresh,
            idToken = json.optString("id_token").ifBlank { session.idToken },
            expiresAtMillis = System.currentTimeMillis() + json.optLong("expires_in", 3600L) * 1000L,
            scopes = newScopes
        )
    }

    suspend fun revoke(sessionJson: String): Boolean = withContext(Dispatchers.IO) {
        val session = ChatGptSession.fromJson(sessionJson)
        val discovery = executeJson(
            Request.Builder()
                .url("https://auth.openai.com/.well-known/openid-configuration")
                .get()
                .build()
        )
        val endpoint = discovery.optString("revocation_endpoint")
        if (endpoint.isBlank()) return@withContext false
        val body = FormBody.Builder()
            .add("token", session.refreshToken)
            .add("token_type_hint", "refresh_token")
            .add("client_id", session.clientId)
            .build()
        val request = Request.Builder().url(endpoint).post(body).build()
        http.newCall(request).execute().use { it.code == 200 }
    }

    private fun exchangeCode(
        code: String,
        verifier: String,
        redirectUri: String,
        clientId: String
    ): JSONObject {
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("redirect_uri", redirectUri)
            .add("resource", "https://api.openai.com/v1")
            .build()
        val request = Request.Builder()
            .url("https://auth.openai.com/api/accounts/oauth/token")
            .post(body)
            .build()
        return executeJson(request)
    }

    private fun executeJson(request: Request): JSONObject {
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                        ?: JSONObject(raw).optString("error_description")
                }.getOrNull().orEmpty()
                throw IllegalStateException(message.ifBlank { "ChatGPT OAuth returned HTTP ${response.code}." })
            }
            return JSONObject(raw)
        }
    }

    private fun validateIdToken(idToken: String, clientId: String, nonce: String): JSONObject {
        val discoveryRequest = Request.Builder()
            .url("https://auth.openai.com/.well-known/openid-configuration")
            .get()
            .build()
        val discovery = executeJson(discoveryRequest)
        val issuer = discovery.getString("issuer")
        val jwksUri = discovery.getString("jwks_uri")
        val resolver = HttpsJwksVerificationKeyResolver(HttpsJwks(jwksUri))
        val consumer = JwtConsumerBuilder()
            .setRequireExpirationTime()
            .setRequireSubject()
            .setExpectedIssuer(issuer)
            .setExpectedAudience(clientId)
            .setVerificationKeyResolver(resolver)
            .build()
        val claims = consumer.processToClaims(idToken)
        if (claims.getStringClaimValue("nonce") != nonce) {
            throw IllegalStateException("ChatGPT ID token nonce validation failed.")
        }
        return JSONObject()
            .put("sub", claims.subject)
            .put("email", claims.getStringClaimValue("email") ?: "")
    }

    private fun acceptCallback(server: ServerSocket): Map<String, String> {
        server.accept().use { socket: Socket ->
            socket.soTimeout = 20_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine().orEmpty()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }
            val target = requestLine.split(" ").getOrNull(1).orEmpty()
            val callbackUri = Uri.parse("http://127.0.0.1:${server.localPort}$target")
            val html = "<html><body><h2>NEXORA</h2><p>Authentication received. You can return to the app.</p></body></html>"
            val bytes = html.toByteArray(Charsets.UTF_8)
            val response = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().apply {
                write(response.toByteArray(Charsets.UTF_8))
                write(bytes)
                flush()
            }
            if (callbackUri.path != "/auth/callback") throw IllegalStateException("Unexpected OAuth callback path.")
            return listOf("code", "state", "client_id", "error").mapNotNull { key ->
                callbackUri.getQueryParameter(key)?.let { key to it }
            }.toMap()
        }
    }

    private fun randomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
