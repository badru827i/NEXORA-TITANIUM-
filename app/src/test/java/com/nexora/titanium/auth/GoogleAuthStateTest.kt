package com.nexora.titanium.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleAuthStateTest {
    @Test
    fun cancellationReturnsToSignedOutWhenNoPreviousSessionExists() {
        assertEquals(
            GoogleAuthState.SignedOut,
            GoogleSignInResult.Cancelled.toAuthState(GoogleAuthState.SigningIn)
        )
    }

    @Test
    fun cancellationPreservesAnExistingSession() {
        val previousState = GoogleAuthState.SignedIn("user@example.com", "User")

        assertEquals(
            previousState,
            GoogleSignInResult.Cancelled.toAuthState(previousState)
        )
    }

    @Test
    fun successfulSignInMovesToSignedIn() {
        val session = UserSession("User", "user@example.com", "transient-token")

        assertEquals(
            GoogleAuthState.SignedIn("user@example.com", "User"),
            GoogleSignInResult.Success(session).toAuthState(GoogleAuthState.SigningIn)
        )
    }

    @Test
    fun failedSignInMovesToAuthenticationFailed() {
        assertEquals(
            GoogleAuthState.Failed("Network error"),
            GoogleSignInResult.Failure("Network error").toAuthState(GoogleAuthState.SigningIn)
        )
    }
}
