# NEXORA TITANIUM — Official Provider Integration

## Supported first-party integrations

| Provider | API surface | Authorization |
|---|---|---|
| OpenAI / ChatGPT | Responses API | Sign in with ChatGPT OAuth for eligible open-source local clients; optional user-owned OpenAI API key |
| Anthropic / Claude | Messages API | User-owned Anthropic API key |
| Google Gemini | Gemini generateContent | User-owned Gemini API key |

NEXORA must never scrape consumer web sessions, reuse browser cookies, automate private endpoints, or request provider account passwords.

## OpenAI: Sign in with ChatGPT

OpenAI documents a token-sharing OAuth flow for eligible open-source and locally hosted apps. NEXORA is developed as an open-source, on-device Android client and uses the documented flow:

1. Generate a stable opaque host ID and fresh state, OIDC nonce and PKCE verifier.
2. Start a loopback callback on 127.0.0.1 using the documented /auth/callback path.
3. Open the system browser at the official OpenAI authorization endpoint with dynamic client registration and the documented ChatGPT plan-use scopes.
4. Validate callback state and the issued client ID.
5. Exchange the authorization code using PKCE; no client secret is used in this public-client flow.
6. Validate the ID-token signature against OpenAI's published JWKS, issuer, audience, expiry, subject and nonce.
7. Require the granted chatgpt.tokens.use.direct scope before enabling ChatGPT plan inference.
8. Encrypt the access token, refresh token, ID token, issued client ID, host ID and scope metadata in the local Android Keystore-backed vault.
9. Refresh expiring tokens and revoke the renewable session when the user removes the account.
10. Call only the public Responses API endpoint with store=false and stream=true; accept success only after response.completed.

The current UI allows the user to choose a model ID. Dynamic account-specific model discovery is a remaining improvement. The ChatGPT plan-use flow does not grant access to the user's ChatGPT conversations or other account context. Usage limits are shared with other apps using that account's ChatGPT plan.

This documented token-sharing flow is intended for eligible open-source/local clients. A paid or remotely hosted product must follow OpenAI's separate eligibility/interest process; do not reuse this flow as a general-purpose OAuth workaround.

## Anthropic and Gemini

- Anthropic API access uses a user-owned Claude Console API key with the official Messages API.
- Gemini API access uses a user-owned Google AI / Cloud API key with the official Gemini API.
- Consumer Claude or Gemini sign-in is not automatically an API entitlement.
- API billing and quotas are provider-specific and separate from consumer subscriptions.

## Google Sign-In

Google Sign-In authenticates the user's NEXORA app identity only. It does not authorize OpenAI, Anthropic or Gemini provider calls.

## Android credential handling

Provider API keys and ChatGPT OAuth token bundles are encrypted at rest using an AES-GCM key generated in Android Keystore. Metadata is stored separately from encrypted credentials. This protects data at rest but cannot make a client-held secret impossible to extract from a compromised, rooted or instrumented device.

A public multi-user deployment should undergo a security review and use a trusted backend or provider-supported delegated authorization where required. Never put shared provider secrets, client secrets, service-account private keys, API keys or access tokens in the APK or repository. Never log authorization headers, tokens, PKCE verifiers, callback URLs containing hints, or prompt contents by default.

## Router rules

1. Route only to accounts with a valid saved credential and a user-selected model.
2. Do not silently switch accounts on HTTP 401/403, billing, policy, or permission failures.
3. Retry/fail over only for network failures, HTTP 408, HTTP 429, provider 5xx, and the documented ChatGPT plan-use limit/unavailable events, subject to user preference.
4. Record provider, account label, model, outcome and reason; never record credentials or full sensitive request headers.
5. Keep project context provider-neutral and send only the context the user has chosen to share with the selected provider.

## Official references

- OpenAI Sign in with ChatGPT overview: https://developers.openai.com/siwc/token-sharing-open-source
- OpenAI registration and sign-in: https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- OpenAI accounts and sessions: https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions
- OpenAI models and inference: https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference
- OpenAI Responses API: https://developers.openai.com/api/reference/overview
- Anthropic API overview: https://platform.claude.com/docs/en/api/overview
- Gemini API: https://ai.google.dev/api
- Android Keystore: https://developer.android.com/privacy-and-security/keystore
