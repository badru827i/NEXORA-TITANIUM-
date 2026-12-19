package com.nexora.titanium.ai

/**
 * Deterministic provider router. It never fabricates an account session:
 * callers must supply accounts whose authorization has already been verified.
 *
 * Explicit provider preference wins first. Within that preference group,
 * FreeTierPolicy ranks known free accounts ahead of unknown and paid plans.
 */
class ProviderRouter(adapters: List<AIProviderAdapter>) {
    private val adaptersByProvider = adapters.associateBy { it.provider }

    suspend fun execute(
        request: ProviderRequest,
        accounts: List<ProviderAccount>,
        preferredProvider: AIProvider? = null,
        excludedAccountIds: Set<String> = emptySet(),
        usage: Map<String, ProviderUsageSnapshot> = emptyMap(),
        freeFirst: Boolean = true
    ): RoutedResponse {
        val eligible = accounts
            .filter { it.id !in excludedAccountIds }
            .filter { adaptersByProvider.containsKey(it.provider) }

        val ranked = FreeTierPolicy.rank(eligible, usage, freeFirst)
        val candidates = ranked.withIndex()
            .sortedWith(
                compareBy<IndexedValue<ProviderAccount>> {
                    if (preferredProvider != null && it.value.provider == preferredProvider) 0 else 1
                }.thenBy { it.index }
            )
            .map { it.value }

        if (candidates.isEmpty()) {
            throw IllegalStateException(
                "No eligible authorized AI provider account is connected. Check account status and usage availability."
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
