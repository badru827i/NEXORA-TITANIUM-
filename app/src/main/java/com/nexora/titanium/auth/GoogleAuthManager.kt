package com.nexora.titanium.auth

import android.content.Context
import androidx.credentials.CustomCredential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.io.IOException
import kotlinx.coroutines.CancellationException

class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    suspend fun signIn(context: Context): GoogleSignInResult {
        val clientId = appContext.getString(
            com.nexora.titanium.R.string.google_server_client_id
        )
        if (
            clientId.isBlank() ||
            clientId.startsWith("YOUR_") ||
            !clientId.endsWith(".apps.googleusercontent.com")
        ) {
            return GoogleSignInResult.Failure(
                "Google Web Client ID is missing or invalid in the app configuration."
            )
        }

        val googleOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                context = context,
                request = request
            )
            val returnedCredential = result.credential
            if (
                returnedCredential !is CustomCredential ||
                returnedCredential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return GoogleSignInResult.Failure("Google returned an unsupported credential.")
            }

            val credential = GoogleIdTokenCredential.createFrom(returnedCredential.data)
            if (credential.id.isBlank() || credential.idToken.isBlank()) {
                return GoogleSignInResult.Failure("Google returned incomplete sign-in credentials.")
            }
            GoogleSignInResult.Success(
                UserSession(
                    displayName = credential.displayName,
                    email = credential.id,
                    idToken = credential.idToken
                )
            )
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (_: GoogleIdTokenParsingException) {
            GoogleSignInResult.Failure("Google returned an invalid sign-in credential. Try again.")
        } catch (_: IOException) {
            GoogleSignInResult.Failure("A network error interrupted Google sign-in. Check your connection.")
        } catch (_: GetCredentialException) {
            GoogleSignInResult.Failure(
                "Google sign-in could not complete. Check Google Play services, network access, and OAuth configuration."
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            GoogleSignInResult.Failure("Google sign-in failed. Try again.")
        }
    }

    suspend fun signOut() {
        credentialManager.clearCredentialState(
            androidx.credentials.ClearCredentialStateRequest()
        )
    }
}
