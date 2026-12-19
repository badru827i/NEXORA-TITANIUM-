package com.nexora.titanium.ai

/**
 * Deterministic provider router. It never fabricates an account session:
 * callers must supply accounts whose authorization has already been verified.
 */
class ProviderRouter(adapters: List<AIProviderAdapter>) {
    private val adaptersByProvider = adapters.associateBy { it.provider }

    suspend fun execute(
        request: ProviderRequest,
        accounts: List<ProviderAccount>,
        preferredProvider: AIProvider? = null,
        excludedAccountIds: Set<String> = emptySet()
    ): RoutedResponse {
        val candidates = accounts
            .asSequence()
            .filter { it.enabled }
            .filter { it.status == ProviderAccountStatus.CONNECTED }
            .filterNot { it.id in excludedAccountIds }
            .filter { adaptersByProvider.containsKey(it.provider) }
            .sortedWith(
                compareBy<ProviderAccount> { if (preferredProvider == null || it.provider == preferredProvider) 0 else 1 }
                    .thenBy { it.priority }
                    .thenBy { it.id }
            )
            .toList()

        if (candidates.isEmpty()) {
            throw IllegalStateException(
                "No authorized AI provider account is connected. Connect a provider first."
            )
        }

        val attempted = mutableListOf<String>()
        var lastRetryableError: Exception? = null

        for (account in candidates) {
            attempted += account.id
            val adapter = adaptersByProvider.getValue(account.provider)
            try {
                val response = adapter.send(account, request)
                return RoutedResponse(
                    accountId = account.id,
                    provider = account.provider,
                    response = response,
                    attemptedAccountIds = attempted.toList()
                )
            } catch (error: ProviderRateLimitException) {
                lastRetryableError = error
            } catch (error: ProviderUnavailableException) {
                lastRetryableError = error
            } catch (error: ProviderAuthorizationException) {
                // Do not silently retry a revoked/invalid credential.
                throw error
            }
        }

        throw lastRetryableError
            ?: IllegalStateException("All eligible provider accounts failed.")
    }
}
