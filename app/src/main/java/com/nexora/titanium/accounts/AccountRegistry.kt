package com.nexora.titanium.accounts

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AccountProvider { OPENAI, ANTHROPIC, GEMINI }
enum class AccountAuthType { API_KEY, OAUTH }
enum class AccountConnectionState { NEEDS_CREDENTIALS, READY, DISABLED }

data class AIAccount(
    val id: String,
    val provider: AccountProvider,
    val label: String,
    val authType: AccountAuthType,
    val priority: Int = 100,
    val enabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val credentialAlias: String get() = "provider_account_$id"
}

/**
 * Metadata-only account registry. Credentials are always delegated to CredentialVault.
 * The five-account limit is global across all providers.
 */
class AccountRegistry(context: Context) {
    companion object {
        const val MAX_ACCOUNTS = 5
        private const val PREFS = "nexora_ai_accounts"
        private const val KEY_ACCOUNTS = "accounts_json"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(): List<AIAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        AIAccount(
                            id = item.getString("id"),
                            provider = AccountProvider.valueOf(item.getString("provider")),
                            label = item.getString("label"),
                            authType = AccountAuthType.valueOf(item.getString("authType")),
                            priority = item.optInt("priority", 100),
                            enabled = item.optBoolean("enabled", true),
                            createdAtMillis = item.optLong("createdAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(
        provider: AccountProvider,
        label: String,
        authType: AccountAuthType,
        priority: Int = 100
    ): AIAccount {
        require(label.isNotBlank()) { "Account label cannot be empty." }
        val accounts = getAll()
        require(accounts.size < MAX_ACCOUNTS) { "NEXORA supports up to $MAX_ACCOUNTS connected AI accounts." }
        val account = AIAccount(
            id = UUID.randomUUID().toString(),
            provider = provider,
            label = label.trim(),
            authType = authType,
            priority = priority
        )
        save(accounts + account)
        return account
    }

    @Synchronized
    fun update(account: AIAccount) {
        val accounts = getAll()
        require(accounts.any { it.id == account.id }) { "Account not found." }
        save(accounts.map { if (it.id == account.id) account else it })
    }

    @Synchronized
    fun remove(accountId: String, vault: CredentialVault) {
        save(getAll().filterNot { it.id == accountId })
        vault.remove("provider_account_$accountId")
    }

    fun connectionState(account: AIAccount, vault: CredentialVault): AccountConnectionState =
        when {
            !account.enabled -> AccountConnectionState.DISABLED
            vault.contains(account.credentialAlias) -> AccountConnectionState.READY
            else -> AccountConnectionState.NEEDS_CREDENTIALS
        }

    @Synchronized
    private fun save(accounts: List<AIAccount>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject()
                    .put("id", account.id)
                    .put("provider", account.provider.name)
                    .put("label", account.label)
                    .put("authType", account.authType.name)
                    .put("priority", account.priority)
                    .put("enabled", account.enabled)
                    .put("createdAtMillis", account.createdAtMillis)
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS, array.toString()).apply()
    }
}
