# NEXORA TITANIUM

Android multi-provider AI workspace for OpenAI, Anthropic Claude and Google Gemini.

## Current development status

The active development branch is `feature/official-provider-engine` (PR #9). It introduces the first live provider API path and account credential storage. It is still a development build, not a production release.

Implemented in this branch:
- Kotlin + Jetpack Compose Android application.
- Google Credential Manager sign-in for NEXORA app identity.
- Official API request adapters for OpenAI Responses, Anthropic Messages and Gemini generateContent.
- Up to five provider account records with user-defined labels and model IDs.
- API credentials encrypted at rest using an AES-GCM key generated in Android Keystore.
- Chat composer calls a selected provider account and stores provider-labelled responses in local SQLite chat history.
- Retryable failure classification for network errors, HTTP 408, HTTP 429 and provider 5xx responses.
- Local restricted utility terminal and local MCP endpoint configuration form.
- GitHub Actions debug APK build.

Still pending:
- Provider-supported delegated OAuth flows where publicly available and approved for this app.
- Production backend / secure token brokerage for multi-user deployments.
- Streaming responses, robust cancellation and retry UX.
- Full project, conversation and checkpoint schema with migrations and data export/delete.
- MCP transport, authentication, tool discovery, permission and approval runtime.
- File/image/document attachments.
- Production adaptive Compose navigation and tablet/foldable/desktop layouts.
- Automated unit, integration and Compose UI tests; physical-device validation.
- Release signing, privacy disclosures and production security review.

## Provider access, OAuth and billing

Google Sign-In authenticates the NEXORA app identity only. It does not connect a ChatGPT, Claude or Gemini consumer account.

The current API adapters use credentials supplied by the user:
- OpenAI API key for the Responses API.
- Anthropic API key for the Messages API.
- Gemini API key for the Gemini API.

API billing, quotas and permissions are separate from consumer ChatGPT Plus/Pro or Claude subscriptions. Do not assume a consumer subscription grants API access.

Do not scrape consumer websites, reuse browser cookies, automate private endpoints, or request provider account passwords. Implement OAuth only when the provider documents and permits an appropriate public-client flow for this application and API scope.

## Credential security

The Android client encrypts API credentials at rest with Android Keystore AES-GCM. This reduces exposure from plain preferences but does not make secrets impossible to extract from a compromised, rooted or instrumented device. A public multi-user deployment should use a trusted backend or provider-supported delegated authorization.

Never commit API keys, OAuth client secrets, service-account private keys or access tokens to this repository. Do not log authorization headers or credentials.

## Build

Run `gradle assembleDebug` with JDK 17 and Android SDK configured.

## Google Sign-In setup

1. Create an OAuth 2.0 **Web application** client ID in Google Cloud Console.
2. Configure the Android OAuth client for package `com.nexora.titanium` and the signing certificate SHA-1.
3. In `app/src/main/res/values/strings.xml`, replace `YOUR_WEB_CLIENT_ID.apps.googleusercontent.com` with the Web application client ID.
4. Rebuild and test the account chooser on a physical Android device.

The Web client ID is an identifier, not a client secret. The app currently stores only the Google display name/email locally. A trusted backend must verify the Google ID token before treating Google identity as a protected server-side session.

## Official API references

- OpenAI: https://developers.openai.com/api/reference/overview
- Anthropic: https://platform.claude.com/docs/en/api/overview
- Gemini: https://ai.google.dev/api
- Android Keystore: https://developer.android.com/privacy-and-security/keystore
