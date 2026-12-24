package com.nexora.titanium.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Google sign-in identifies the NEXORA app user only.
 * It does not authenticate ChatGPT, Gemini, or Claude provider accounts.
 */
class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    suspend fun signIn(activityContext: Context): UserSession {
        val webClientId = appContext.getString(
            com.nexora.titanium.R.string.google_server_client_id
        ).trim()

        require(
            webClientId.isNotBlank() &&
                !webClientId.startsWith("YOUR_") &&
                webClientId.endsWith(".apps.googleusercontent.com")
        ) {
            "Google OAuth setup error: configure the Web application Client ID in google_server_client_id."
        }

        // Explicit button flow for the visible Continue with Google action.
        // This must use the Web application OAuth client ID.
        val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val result = try {
            credentialManager.getCredential(
                context = activityContext,
                request = request
            )
        } catch (error: GetCredentialException) {
            throw IllegalStateException(
                "Google Credential Manager failed (" + error.javaClass.simpleName + "): " +
                    (error.message ?: "No additional details") +
                    ". Verify Android OAuth client package com.nexora.titanium and this APK signing SHA-1 in the same Google Cloud project as the Web client ID.",
                error
            )
        }

        val credential = result.credential
        require(
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            "Google returned an unsupported credential type: " + credential.type
        }

        val googleCredential = try {
            GoogleIdTokenCredential.createFrom(credential.data)
        } catch (error: Exception) {
            throw IllegalStateException(
                "Google returned an invalid ID-token credential. Confirm that the Web client ID belongs to the same Google Cloud project as the Android OAuth client.",
                error
            )
        }

        require(googleCredential.idToken.isNotBlank()) {
            "Google sign-in returned an empty ID token."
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
