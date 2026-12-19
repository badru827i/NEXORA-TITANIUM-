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
