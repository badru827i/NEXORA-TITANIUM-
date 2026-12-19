# NEXORA TITANIUM

Android multi-provider AI chat workspace for ChatGPT/OpenAI, Claude/Anthropic and Gemini.

## Current MVP
- Native Android app using Kotlin and Jetpack Compose.
- Unified chat interface and provider selector.
- Account connection status screen.
- On-device SQLite chat history shared across provider adapters.
- Automatic project checkpoint snapshots after each chat exchange.
- Restricted local utility terminal (allowlisted commands only).
- Custom MCP endpoint configuration form stored on-device.
- Basic app preferences for memory and future account failover.
- GitHub Actions debug APK workflow.

## Important integration notes
Google OAuth Client ID authenticates a Google identity; it does not authenticate a user to OpenAI or Anthropic. Each provider requires its own supported API/OAuth authorization. Gemini requires its own Google AI authorization and API configuration.

The current UI is a starter MVP. Live provider requests, secure credential storage for provider API tokens, image/file attachments, provider-to-provider checkpoint handoff, live MCP transport/tool discovery, arbitrary shell execution, and automatic failover are not yet implemented. Google identity sign-in uses Android Credential Manager and stores only profile display data locally; it does not store ID tokens or verify them with a backend. The local memory foundation saves chat messages and the latest checkpoint on-device; it does not synchronize with external AI provider accounts. Do not commit API keys, OAuth client secrets, or access tokens to this repository.

## Build
Run `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` with JDK 17 and Android SDK Platform 35 configured. GitHub Actions installs the Android SDK, runs these checks, verifies the debug APK package/signing fingerprint and uploads the APK artifact.


## Google Sign-In setup

Google Sign-In is scaffolded with Android Credential Manager.

1. Create an OAuth 2.0 **Web application** client ID in Google Cloud Console.
2. Configure the Android OAuth client for this app's package name (`com.nexora.titanium`) and signing certificate SHA-1.
3. Keep the Web application client ID in `app/src/main/res/values/strings.xml` under `google_server_client_id`. The Android Credential Manager requests a Google ID token for this Web client ID.
4. Configure the Android OAuth client in Google Cloud Console with package name `com.nexora.titanium` and the SHA-1 fingerprint for the exact signing key used to install the app. For local debug builds, get it from `gradle :app:signingReport`; for release builds, use the release signing certificate.
5. Rebuild the app and test the Google account chooser on a physical Android device with Google Play services.

The Web client ID is an identifier, not a client secret. Never commit a Google client secret, service-account key, private key, or provider API key to this public repository.

**Authentication limitation:** the app obtains a Google ID token in memory and stores only the user's display name/email locally. A trusted backend must verify the ID token before the app treats the user as fully authenticated or protects account data. Google Sign-In does not connect ChatGPT, Claude, or Gemini provider accounts.
