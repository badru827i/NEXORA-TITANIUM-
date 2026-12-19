package com.nexora.titanium.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    suspend fun signIn(context: Context): UserSession {
        val clientId = appContext.getString(
            com.nexora.titanium.R.string.google_server_client_id
        )
        require(
            clientId.isNotBlank() &&
                !clientId.startsWith("YOUR_") &&
                clientId.endsWith(".apps.googleusercontent.com")
        ) {
            "Add your Google Web Client ID in res/values/strings.xml first."
        }

        val googleOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val result = credentialManager.getCredential(
            context = context,
            request = request
        )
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
