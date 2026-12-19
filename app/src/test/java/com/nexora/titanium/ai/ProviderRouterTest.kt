package com.nexora.titanium.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProviderRouterTest {
    private class FakeAdapter(
        override val provider: AIProvider,
        private val result: suspend (ProviderAccount, ProviderRequest) -> ProviderResponse
    ) : AIProviderAdapter {
        override suspend fun send(account: ProviderAccount, request: ProviderRequest): ProviderResponse =
            result(account, request)
    }

    private fun account(
        id: String,
        provider: AIProvider,
        priority: Int = 100
    ) = ProviderAccount(
        id = id,
        provider = provider,
        displayLabel = id,
        status = ProviderAccountStatus.CONNECTED,
        priority = priority
    )

    @Test
    fun prefersRequestedProviderThenPriority() = runBlocking {
        val router = ProviderRouter(
            listOf(
                FakeAdapter(AIProvider.OPENAI) { _, _ -> ProviderResponse("openai") },
                FakeAdapter(AIProvider.GEMINI) { _, _ -> ProviderResponse("gemini") }
            )
        )
        val result = router.execute(
            ProviderRequest("hello", "project"),
            listOf(
                account("openai-1", AIProvider.OPENAI, 1),
                account("gemini-1", AIProvider.GEMINI, 50)
            ),
            preferredProvider = AIProvider.GEMINI
        )
        assertEquals("gemini-1", result.accountId)
        assertEquals("gemini", result.response.text)
    }

    @Test
    fun freeTierAccountIsSelectedBeforePaidAccount() = runBlocking {
        val router = ProviderRouter(
            listOf(FakeAdapter(AIProvider.GEMINI) { account, _ -> ProviderResponse(account.id) })
        )
        val result = router.execute(
            ProviderRequest("hello", "project"),
            listOf(account("paid", AIProvider.GEMINI, 1), account("free", AIProvider.GEMINI, 99)),
            usage = mapOf(
                "paid" to ProviderUsageSnapshot(planTier = ProviderPlanTier.PAID),
                "free" to ProviderUsageSnapshot(
                    planTier = ProviderPlanTier.FREE,
                    availability = ProviderAvailability.AVAILABLE
                )
            )
        )
        assertEquals("free", result.accountId)
    }

    @Test
    fun explicitProviderPreferenceOverridesFreeTierRanking() = runBlocking {
        val router = ProviderRouter(
            listOf(
                FakeAdapter(AIProvider.OPENAI) { account, _ -> ProviderResponse(account.id) },
                FakeAdapter(AIProvider.GEMINI) { account, _ -> ProviderResponse(account.id) }
            )
        )
        val result = router.execute(
            ProviderRequest("hello", "project"),
            listOf(account("free-gemini", AIProvider.GEMINI), account("paid-openai", AIProvider.OPENAI)),
            preferredProvider = AIProvider.OPENAI,
            usage = mapOf(
                "free-gemini" to ProviderUsageSnapshot(planTier = ProviderPlanTier.FREE),
                "paid-openai" to ProviderUsageSnapshot(planTier = ProviderPlanTier.PAID)
            )
        )
        assertEquals("paid-openai", result.accountId)
    }

    @Test
    fun rateLimitedFreeAccountIsSkippedAndPaidFallbackCanRun() = runBlocking {
        val router = ProviderRouter(
            listOf(FakeAdapter(AIProvider.GEMINI) { account, _ -> ProviderResponse(account.id) })
        )
        val result = router.execute(
            ProviderRequest("hello", "project"),
            listOf(account("free", AIProvider.GEMINI), account("paid", AIProvider.GEMINI)),
            usage = mapOf(
                "free" to ProviderUsageSnapshot(
                    planTier = ProviderPlanTier.FREE,
                    availability = ProviderAvailability.RATE_LIMITED
                ),
                "paid" to ProviderUsageSnapshot(
                    planTier = ProviderPlanTier.PAID,
                    availability = ProviderAvailability.AVAILABLE
                )
            )
        )
        assertEquals("paid", result.accountId)
    }

    @Test
    fun failsOverOnRateLimitToAnotherAuthorizedAccount() = runBlocking {
        val router = ProviderRouter(
            listOf(
                FakeAdapter(AIProvider.OPENAI) { account, _ ->
                    if (account.id == "first") throw ProviderRateLimitException()
                    ProviderResponse("fallback")
                }
            )
        )
        val result = router.execute(
            ProviderRequest("continue", "project"),
            listOf(
                account("first", AIProvider.OPENAI, 1),
                account("second", AIProvider.OPENAI, 2)
            )
        )
        assertEquals("second", result.accountId)
        assertEquals(listOf("first", "second"), result.attemptedAccountIds)
    }

    @Test
    fun doesNotFailOverWhenAuthorizationIsInvalid() {
        assertThrows(ProviderAuthorizationException::class.java) {
            runBlocking {
                val router = ProviderRouter(
                    listOf(
                        FakeAdapter(AIProvider.OPENAI) { _, _ -> throw ProviderAuthorizationException() }
                    )
                )
                router.execute(
                    ProviderRequest("hello", "project"),
                    listOf(account("a", AIProvider.OPENAI), account("b", AIProvider.OPENAI))
                )
            }
        }
    }

    @Test
    fun ignoresDisabledAndUnauthorizedAccounts() = runBlocking {
        val router = ProviderRouter(
            listOf(FakeAdapter(AIProvider.OPENAI) { account, _ -> ProviderResponse(account.id) })
        )
        val result = router.execute(
            ProviderRequest("hello", "project"),
            listOf(
                account("disabled", AIProvider.OPENAI).copy(enabled = false),
                account("needs-auth", AIProvider.OPENAI).copy(status = ProviderAccountStatus.NEEDS_AUTH),
                account("ready", AIProvider.OPENAI)
            )
        )
        assertEquals("ready", result.accountId)
    }

    @Test
    fun failsClearlyWhenNoAdapterOrEligibleAccountExists() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                ProviderRouter(emptyList()).execute(
                    ProviderRequest("hello", "project"),
                    listOf(account("not-supported", AIProvider.OPENAI))
                )
            }
        }
    }
}
