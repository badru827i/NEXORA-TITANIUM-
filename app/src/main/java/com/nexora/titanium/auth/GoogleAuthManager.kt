package com.nexora.titanium.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Google sign-in is used only to identify the NEXORA app user.
 * It does not grant access to ChatGPT, Gemini, or Claude accounts.
 */
class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    suspend fun signIn(activityContext: Context): UserSession {
        val clientId = appContext.getString(
            com.nexora.titanium.R.string.google_server_client_id
        ).trim()

        require(
            clientId.isNotBlank() &&
                !clientId.startsWith("YOUR_") &&
                clientId.endsWith(".apps.googleusercontent.com")
        ) {
            "Google OAuth configuration error: Web application Client ID is missing or malformed."
        }

        val accountOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()

        val accountRequest = GetCredentialRequest.Builder()
            .addCredentialOption(accountOption)
            .build()

        val credentialResult = try {
            credentialManager.getCredential(
                context = activityContext,
                request = accountRequest
            )
        } catch (_: NoCredentialException) {
            // Explicit Google button flow is the supported fallback when no
            // eligible credential is returned by the account option.
            val signInOption = GetSignInWithGoogleOption.Builder(clientId).build()
            val signInRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            credentialManager.getCredential(
                context = activityContext,
                request = signInRequest
            )
        }

        val credential = credentialResult.credential
        require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Google returned an unsupported credential type: ${credential.type}. Please retry Google sign-in."
        }

        val googleCredential = try {
            GoogleIdTokenCredential.createFrom(credential.data)
        } catch (error: Exception) {
            throw IllegalStateException(
                "Google returned an invalid ID token credential. Check the Web Client ID and OAuth configuration.",
                error
            )
        }

        require(googleCredential.idToken.isNotBlank()) {
            "Google sign-in returned an empty ID token. Check the OAuth client configuration."
        }

        return UserSession(
            displayName = googleCredential.displayName,
            email = googleCredential.id,
            idToken = googleCredential.idToken
        )
    }

    suspend fun signOut() {
        credentialManager.clearCredentialState(
            androidx.credentials.ClearCredentialStateRequest()
        )
    }
}
