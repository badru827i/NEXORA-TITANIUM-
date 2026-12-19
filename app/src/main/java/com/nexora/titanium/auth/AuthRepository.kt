package com.nexora.titanium.auth

import android.content.Context

/**
 * Stores non-sensitive profile display data only.
 * Never store the Google ID token or OAuth client secret in SharedPreferences.
 */
class AuthRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "nexora_google_profile",
        Context.MODE_PRIVATE
    )

    fun saveProfile(session: UserSession) {
        preferences.edit()
            .putString("email", session.email)
            .putString("display_name", session.displayName)
            .apply()
    }

    fun getEmail(): String? = preferences.getString("email", null)

    fun getDisplayName(): String? = preferences.getString("display_name", null)

    fun clearProfile() {
        preferences.edit().clear().apply()
    }
}
