package com.nexora.titanium.ai

/**
 * User-visible provider usage metadata.
 *
 * Quota values are optional because many providers do not expose reliable
 * remaining-quota information to third-party clients. UNKNOWN must never be
 * interpreted as unlimited or free.
 */
enum class ProviderPlanTier { FREE, PAID, UNKNOWN }
enum class ProviderAvailability { AVAILABLE, RATE_LIMITED, UNAVAILABLE, UNKNOWN }

data class ProviderUsageSnapshot(
    val planTier: ProviderPlanTier = ProviderPlanTier.UNKNOWN,
    val availability: ProviderAvailability = ProviderAvailability.UNKNOWN,
    val remainingRequests: Int? = null,
    val resetsAtEpochMillis: Long? = null
) {
    init {
        require(remainingRequests == null || remainingRequests >= 0) {
            "Remaining request count cannot be negative."
        }
    }
}

/**
 * Applies the Free-first preference without inventing quota information.
 * Available free accounts rank first, then accounts with unknown plan status,
 * then paid accounts. Unavailable/rate-limited accounts are excluded from
 * immediate selection; the caller may refresh their status later.
 */
object FreeTierPolicy {
    fun rank(
        accounts: List<ProviderAccount>,
        usage: Map<String, ProviderUsageSnapshot>,
        freeFirst: Boolean = true
    ): List<ProviderAccount> {
        return accounts
            .filter { it.enabled && it.status == ProviderAccountStatus.CONNECTED }
            .filter { account ->
                val availability = usage[account.id]?.availability
                availability != ProviderAvailability.RATE_LIMITED &&
                    availability != ProviderAvailability.UNAVAILABLE
            }
            .sortedWith(
                compareBy<ProviderAccount> {
                    if (!freeFirst) 0 else when (usage[it.id]?.planTier ?: ProviderPlanTier.UNKNOWN) {
                        ProviderPlanTier.FREE -> 0
                        ProviderPlanTier.UNKNOWN -> 1
                        ProviderPlanTier.PAID -> 2
                    }
                }.thenBy { it.priority }.thenBy { it.id }
            )
    }
}
