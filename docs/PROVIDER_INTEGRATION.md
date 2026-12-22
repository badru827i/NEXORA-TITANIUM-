# NEXORA TITANIUM — Official Provider Integration

## Supported first-party API adapters

| Provider | API surface | Credential |
|---|---|---|
| OpenAI | Responses API | User-owned OpenAI API key |
| Anthropic | Messages API | User-owned Anthropic API key |
| Google Gemini | Gemini generateContent | User-owned Gemini API key |

The Android client must never scrape consumer web sessions, reuse browser cookies, automate private endpoints, or claim that Google Sign-In grants access to ChatGPT, Claude, or Gemini.

## Important account and billing distinction

- Google Sign-In authenticates the user's NEXORA app identity only.
- OpenAI API billing and limits are separate from ChatGPT Plus/Pro subscriptions.
- Anthropic API access requires a Claude Console credential and is separate from a consumer Claude subscription unless Anthropic explicitly provides an applicable supported entitlement flow.
- Gemini API access requires the appropriate Google AI / Cloud credential and project configuration.
- OAuth is used only where the provider publishes and permits a supported public-client OAuth flow for this app and requested API scope. Do not invent OAuth endpoints or request consumer account passwords.

## Android credential handling

The current client-side implementation encrypts user-entered API credentials using an AES-GCM key generated in Android Keystore. Metadata is stored separately from encrypted credentials. This protects data at rest but cannot make a client-held key impossible to extract from a compromised or instrumented device.

For a multi-user public release, move provider credentials and provider requests behind a trusted backend or use a provider-supported delegated authorization flow. Never place shared provider secrets, client secrets, or service-account private keys in the APK or repository.

## Router rules

1. Route only to accounts with a saved credential and a user-selected model.
2. Do not silently switch accounts on HTTP 401/403, billing, policy, or permission failures.
3. Retry/fail over only for network timeouts, HTTP 408, HTTP 429, and provider 5xx responses, subject to user preference.
4. Record provider, account label, model, outcome, and reason; never record credentials or full sensitive request headers.
5. Keep project context provider-neutral and send only the context the user has chosen to share with the selected provider.

## API references

- OpenAI Responses API: https://developers.openai.com/api/reference/overview
- Anthropic API overview: https://platform.claude.com/docs/en/api/overview
- Gemini API: https://ai.google.dev/api
- Android Keystore: https://developer.android.com/privacy-and-security/keystore
