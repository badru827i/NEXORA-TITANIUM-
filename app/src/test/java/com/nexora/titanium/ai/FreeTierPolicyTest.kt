package com.nexora.titanium.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class FreeTierPolicyTest {
    private fun account(id: String, priority: Int = 100) = ProviderAccount(
        id = id,
        provider = AIProvider.GEMINI,
        displayLabel = id,
        status = ProviderAccountStatus.CONNECTED,
        priority = priority
    )

    @Test
    fun freeAccountsRankBeforeUnknownAndPaid() {
        val ranked = FreeTierPolicy.rank(
            listOf(account("paid", 1), account("unknown", 1), account("free", 99)),
            mapOf(
                "paid" to ProviderUsageSnapshot(planTier = ProviderPlanTier.PAID),
                "free" to ProviderUsageSnapshot(planTier = ProviderPlanTier.FREE),
                "unknown" to ProviderUsageSnapshot()
            )
        )
        assertEquals(listOf("free", "unknown", "paid"), ranked.map { it.id })
    }

    @Test
    fun rateLimitedAndUnavailableAccountsAreNotSelected() {
        val ranked = FreeTierPolicy.rank(
            listOf(account("limited"), account("offline"), account("ready")),
            mapOf(
                "limited" to ProviderUsageSnapshot(availability = ProviderAvailability.RATE_LIMITED),
                "offline" to ProviderUsageSnapshot(availability = ProviderAvailability.UNAVAILABLE),
                "ready" to ProviderUsageSnapshot(availability = ProviderAvailability.AVAILABLE)
            )
        )
        assertEquals(listOf("ready"), ranked.map { it.id })
    }

    @Test
    fun unknownQuotaIsNotInvented() {
        val snapshot = ProviderUsageSnapshot()
        assertEquals(null, snapshot.remainingRequests)
        assertEquals(ProviderPlanTier.UNKNOWN, snapshot.planTier)
    }

    @Test
    fun paidPriorityCanBeUsedWhenFreeFirstIsDisabled() {
        val ranked = FreeTierPolicy.rank(
            listOf(account("paid", 1), account("free", 50)),
            mapOf(
                "paid" to ProviderUsageSnapshot(planTier = ProviderPlanTier.PAID),
                "free" to ProviderUsageSnapshot(planTier = ProviderPlanTier.FREE)
            ),
            freeFirst = false
        )
        assertEquals(listOf("paid", "free"), ranked.map { it.id })
    }
}
