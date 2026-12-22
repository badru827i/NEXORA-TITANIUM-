package com.nexora.titanium.providers

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ProviderType(val title: String, val defaultModel: String) {
    OPENAI("OpenAI", "gpt-4.1-mini"),
    ANTHROPIC("Anthropic", "claude-sonnet-4-5"),
    GEMINI("Gemini", "gemini-2.5-flash")
}

data class ProviderAccount(
    val id: String,
    val provider: ProviderType,
    val label: String,
    val model: String
)

/**
 * Encrypts user-supplied provider credentials with an Android Keystore AES-GCM key.
 * This protects credentials at rest; a native app is not a substitute for a trusted
 * server when an application operator needs to protect shared provider credentials.
 */
private class CredentialVault(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "nexora_provider_vault", Context.MODE_PRIVATE
    )
    private val alias = "nexora.provider.credentials.v1"

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun put(accountId: String, secret: String) {
        require(secret.isNotBlank()) { "API key cannot be empty." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        preferences.edit().putString(accountId, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    fun get(accountId: String): String? {
        val encoded = preferences.getString(accountId, null) ?: return null
        return try {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            require(packed.size > 12) { "Stored credential is invalid." }
            val iv = packed.copyOfRange(0, 12)
            val ciphertext = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun remove(accountId: String) {
        preferences.edit().remove(accountId).apply()
    }
}

class ProviderAccountStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("nexora_provider_accounts", Context.MODE_PRIVATE)
    private val vault = CredentialVault(appContext)
    private val accountsKey = "accounts_json"

    @Synchronized
    fun list(): List<ProviderAccount> {
        val json = preferences.getString(accountsKey, "[]") ?: "[]"
        val array = JSONArray(json)
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val provider = runCatching {
                    ProviderType.valueOf(item.optString("provider"))
                }.getOrNull() ?: continue
                add(
                    ProviderAccount(
                        id = item.optString("id"),
                        provider = provider,
                        label = item.optString("label"),
                        model = item.optString("model").ifBlank { provider.defaultModel }
                    )
                )
            }
        }
    }

    @Synchronized
    fun add(provider: ProviderType, label: String, model: String, apiKey: String): ProviderAccount {
        val current = list()
        require(current.size < 5) { "NEXORA supports up to five provider accounts." }
        require(label.isNotBlank()) { "Give this account a label." }
        require(apiKey.isNotBlank()) { "API key cannot be empty." }
        val account = ProviderAccount(
            id = UUID.randomUUID().toString(),
            provider = provider,
            label = label.trim(),
            model = model.trim().ifBlank { provider.defaultModel }
        )
        vault.put(account.id, apiKey.trim())
        save(current + account)
        return account
    }

    fun credential(accountId: String): String? = vault.get(accountId)

    @Synchronized
    fun remove(accountId: String) {
        val updated = list().filterNot { it.id == accountId }
        save(updated)
        vault.remove(accountId)
    }

    @Synchronized
    private fun save(accounts: List<ProviderAccount>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject()
                    .put("id", account.id)
                    .put("provider", account.provider.name)
                    .put("label", account.label)
                    .put("model", account.model)
            )
        }
        preferences.edit().putString(accountsKey, array.toString()).apply()
    }
}
