# Free-tier routing policy

NEXORA uses a Free-first preference, not a promise of unlimited free inference.

## Rules
- Provider usage metadata is optional and must come from a trustworthy provider response or an explicit user setting.
- Unknown plan/usage state remains UNKNOWN. Never display an invented remaining quota.
- When Free-first is enabled, available FREE accounts rank before UNKNOWN accounts, which rank before PAID accounts.
- RATE_LIMITED and UNAVAILABLE accounts are omitted from immediate candidate selection. The application may refresh status or retry later according to provider guidance.
- When Free-first is disabled, account priority and stable account ID determine order.
- ProviderRouter remains responsible for actual request execution and bounded failover; this policy only ranks candidates.
- Local AI should be represented as its own provider adapter when implemented, not as a fabricated cloud quota.

## Current limitation
This policy does not query provider quota endpoints. Provider adapters must populate snapshots only when the provider exposes reliable usage data. Until then, plan tier is UNKNOWN.
