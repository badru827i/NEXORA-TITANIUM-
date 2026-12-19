package com.nexora.titanium.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    suspend fun signIn(context: Context): UserSession {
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

        // First try the normal account/authorized-account chooser.
        val accountOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()

        val accountRequest = GetCredentialRequest.Builder()
            .addCredentialOption(accountOption)
            .build()

        val result = try {
            credentialManager.getCredential(
                context = context,
                request = accountRequest
            )
        } catch (noCredential: NoCredentialException) {
            // Google recommends this explicit button flow when the first
            // credential request cannot find an eligible credential.
            val signInOption = GetSignInWithGoogleOption.Builder(clientId).build()
            val signInRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            credentialManager.getCredential(
                context = context,
                request = signInRequest
            )
        }

        val credential = GoogleIdTokenCredential.createFrom(result.credential.data)
        return UserSession(
            displayName = credential.displayName,
            email = credential.id,
            idToken = credential.idToken
        )
    }

    suspend fun signOut() {
        credentialManager.clearCredentialState(
            androidx.credentials.ClearCredentialStateRequest()
        )
    }
}
