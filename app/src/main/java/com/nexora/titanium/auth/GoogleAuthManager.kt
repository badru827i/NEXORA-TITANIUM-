package com.nexora.titanium.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Google identity sign-in for the Android app.
 *
 * The Web OAuth client ID is a public client identifier and is used only to
 * request an ID token. The token must be verified by a trusted backend before
 * the app treats the identity as server-authenticated.
 */
class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext

    suspend fun signIn(context: Context): UserSession {
        val activity = context as? Activity
            ?: throw IllegalStateException(
                "Google sign-in needs a foreground Activity to display the account picker."
            )

        val clientId = appContext.getString(
            com.nexora.titanium.R.string.google_server_client_id
        ).trim()

        require(
            clientId.isNotBlank() &&
                !clientId.startsWith("YOUR_") &&
                clientId.endsWith(".apps.googleusercontent.com")
        ) {
            "Google Web Client ID is missing or malformed in res/values/strings.xml."
        }

        // Use the explicit Google sign-in option because the user has tapped
        // the Google button and expects the account-selection UI to appear.
        val signInOption = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        // Pass the foreground Activity directly. Credential Manager needs an
        // Activity context to launch the Google account-selection UI.
        val credentialManager = CredentialManager.create(activity)
        val result = credentialManager.getCredential(
            context = activity,
            request = request
        )

        val returnedCredential = result.credential
        if (
            returnedCredential !is CustomCredential ||
            returnedCredential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw IllegalStateException(
                "Google returned an unexpected credential type: ${returnedCredential.type}"
            )
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(returnedCredential.data)
        if (googleCredential.idToken.isBlank() || googleCredential.id.isBlank()) {
            throw IllegalStateException("Google returned an empty ID token or account identifier.")
        }

        return UserSession(
            displayName = googleCredential.displayName,
            email = googleCredential.id,
            idToken = googleCredential.idToken
        )
    }

    suspend fun signOut() {
        CredentialManager.create(appContext).clearCredentialState(
            ClearCredentialStateRequest()
        )
    }
}
