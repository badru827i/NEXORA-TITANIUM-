package com.nexora.titanium.ai

/**
 * Provider-neutral contracts. A Google app login is not a provider login;
 * each adapter must be authorized independently by its provider.
 */
enum class AIProvider { OPENAI, ANTHROPIC, GEMINI }

enum class ProviderAccountStatus { CONNECTED, NEEDS_AUTH, DISABLED }

data class ProviderAccount(
    val id: String,
    val provider: AIProvider,
    val displayLabel: String,
    val status: ProviderAccountStatus,
    val priority: Int = 100,
    val enabled: Boolean = true
)

data class ProviderRequest(
    val prompt: String,
    val projectId: String,
    val checkpoint: String? = null
)

data class ProviderResponse(
    val text: String,
    val model: String? = null,
    val providerRequestId: String? = null
)

interface AIProviderAdapter {
    val provider: AIProvider
    suspend fun send(account: ProviderAccount, request: ProviderRequest): ProviderResponse
}

data class RoutedResponse(
    val accountId: String,
    val provider: AIProvider,
    val response: ProviderResponse,
    val attemptedAccountIds: List<String>
)

/** Only these failures are eligible for automatic account/provider failover. */
class ProviderRateLimitException(message: String? = null) : Exception(message)
class ProviderUnavailableException(message: String? = null) : Exception(message)
class ProviderAuthorizationException(message: String? = null) : Exception(message)
