package com.nexora.titanium.auth

/**
 * Google identity returned by Credential Manager.
 * The ID token is transient and must be verified by a trusted backend before
 * treating this identity as an authenticated application account.
 */
data class UserSession(
    val displayName: String?,
    val email: String,
    val idToken: String
)
