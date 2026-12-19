package com.nexora.titanium.auth

sealed interface GoogleAuthState {
    data object SignedOut : GoogleAuthState
    data object SigningIn : GoogleAuthState
    data class SignedIn(val email: String, val displayName: String?) : GoogleAuthState
    data class Failed(val message: String) : GoogleAuthState
}

sealed interface GoogleSignInResult {
    data class Success(val session: UserSession) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Failure(val message: String) : GoogleSignInResult
}

internal fun GoogleSignInResult.toAuthState(previousState: GoogleAuthState): GoogleAuthState =
    when (this) {
        is GoogleSignInResult.Success ->
            GoogleAuthState.SignedIn(session.email, session.displayName)
        GoogleSignInResult.Cancelled ->
            previousState.takeIf { it is GoogleAuthState.SignedIn } ?: GoogleAuthState.SignedOut
        is GoogleSignInResult.Failure -> GoogleAuthState.Failed(message)
    }
