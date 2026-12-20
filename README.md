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

The current UI is a starter MVP. Live provider requests, secure credential storage, Google Sign-In, image/file attachments, provider-to-provider checkpoint handoff, live MCP transport/tool discovery, arbitrary shell execution, and automatic failover are not yet implemented. The local memory foundation now saves chat messages and the latest checkpoint on-device; it does not yet synchronize with external AI provider accounts. Do not commit API keys, OAuth client secrets, or access tokens to this repository.

## Build
Run `gradle assembleDebug` with JDK 17 and Android SDK configured.

## Google Sign-In setup

Google Sign-In is scaffolded with Android Credential Manager.

1. Create an OAuth 2.0 **Web application** client ID in Google Cloud Console.
2. Configure the Android OAuth client for this app's package name (`com.nexora.titanium`) and signing certificate SHA-1.
3. In `app/src/main/res/values/strings.xml`, replace `YOUR_WEB_CLIENT_ID.apps.googleusercontent.com` with the Web application client ID.
4. Rebuild the app and test the Google account chooser on a physical Android device.

The Web client ID is an identifier, not a client secret. Never commit a Google client secret, service-account key, private key, or provider API key to this public repository.

**Authentication limitation:** the app currently obtains a Google ID token and stores only the user's display name/email locally. A trusted backend must verify the ID token before the app treats the user as fully authenticated or protects account data. Google Sign-In does not connect ChatGPT, Claude, or Gemini provider accounts.

## Firebase Hosting for ChatGPT Android App Links

A zero-custom-backend Firebase Hosting scaffold is available. It serves the Android Digital Asset Links file over free Firebase HTTPS hosting; it does not exchange OAuth codes or act as an authentication server.

See [Firebase Hosting + Android App Links setup](docs/FIREBASE_HOSTING_APP_LINKS.md) for project creation, certificate fingerprint generation, deployment, the exact callback path, and the remaining OpenAI OAuth approval requirements.
