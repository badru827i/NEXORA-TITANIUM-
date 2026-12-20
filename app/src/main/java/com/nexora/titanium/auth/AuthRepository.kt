package com.nexora.titanium.auth

import android.content.Context
import android.util.Base64

/**
 * Stores up to five Google account display profiles locally.
 *
 * Google ID tokens are deliberately NOT persisted here. They are short-lived
 * credentials and must be verified by a trusted backend before being used as
 * proof of identity. This repository is only a local account picker/profile
 * store; it is not a backend authentication service.
 */
class AuthRepository(context: Context) {
    companion object {
        const val MAX_GOOGLE_ACCOUNTS = 5
        private const val PREFS = "nexora_google_profiles"
        private const val KEY_EMAILS = "profile_emails"
        private const val KEY_ACTIVE_EMAIL = "active_email"
    }

    private val preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class GoogleProfile(val email: String, val displayName: String?)

    @Synchronized
    fun saveProfile(session: UserSession): Boolean {
        val profiles = readProfiles().toMutableMap()
        val normalizedEmail = session.email.trim().lowercase()
        require(normalizedEmail.isNotBlank()) { "Google did not return an email address." }
        if (!profiles.containsKey(normalizedEmail) && profiles.size >= MAX_GOOGLE_ACCOUNTS) {
            return false
        }
        profiles[normalizedEmail] = session.displayName?.trim()?.takeIf { it.isNotEmpty() }
        writeProfiles(profiles)
        preferences.edit().putString(KEY_ACTIVE_EMAIL, normalizedEmail).apply()
        return true
    }

    @Synchronized
    fun getProfiles(): List<GoogleProfile> =
        readProfiles().map { GoogleProfile(it.key, it.value) }.sortedBy { it.email }

    fun getActiveEmail(): String? = preferences.getString(KEY_ACTIVE_EMAIL, null)
        ?.takeIf { it.isNotBlank() }

    fun setActiveAccount(email: String): Boolean {
        val normalized = email.trim().lowercase()
        if (!readProfiles().containsKey(normalized)) return false
        preferences.edit().putString(KEY_ACTIVE_EMAIL, normalized).apply()
        return true
    }

    @Synchronized
    fun removeProfile(email: String) {
        val profiles = readProfiles().toMutableMap()
        val normalized = email.trim().lowercase()
        profiles.remove(normalized)
        writeProfiles(profiles)
        if (getActiveEmail() == normalized) {
            preferences.edit().putString(KEY_ACTIVE_EMAIL, profiles.keys.firstOrNull()).apply()
        }
    }

    fun getEmail(): String? = getActiveEmail()

    fun getDisplayName(): String? {
        val email = getActiveEmail() ?: return null
        return readProfiles()[email]
    }

    /** Backward-compatible local clear; removes all saved profile labels. */
    fun clearProfile() {
        preferences.edit().clear().apply()
    }

    private fun readProfiles(): Map<String, String?> {
        val emails = preferences.getStringSet(KEY_EMAILS, emptySet()).orEmpty()
        return emails.associateWith { email ->
            preferences.getString(nameKey(email), preferences.getString(legacyNameKey(email), null))
        }
    }

    private fun writeProfiles(profiles: Map<String, String?>) {
        val editor = preferences.edit().putStringSet(KEY_EMAILS, profiles.keys.toSet())
        // Remove stale display-name keys before writing the current set.
        val oldEmails = preferences.getStringSet(KEY_EMAILS, emptySet()).orEmpty()
        (oldEmails - profiles.keys).forEach {
            editor.remove(nameKey(it))
            editor.remove(legacyNameKey(it))
        }
        profiles.forEach { (email, name) ->
            if (name == null) editor.remove(nameKey(email))
            else editor.putString(nameKey(email), name)
        }
        editor.apply()
    }

    private fun nameKey(email: String) = "display_name_v2_" + Base64.encodeToString(
        email.toByteArray(Charsets.UTF_8), Base64.NO_WRAP or Base64.URL_SAFE
    )

    private fun legacyNameKey(email: String) =
        "display_name_" + email.replace(Regex("[^a-zA-Z0-9]"), "_")
}
