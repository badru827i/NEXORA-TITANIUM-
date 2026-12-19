# NEXORA TITANIUM — Product and Engineering Specification

## Product objective
NEXORA TITANIUM is an Android-first unified AI workspace. One chat surface can route a request to one of up to five user-authorized provider accounts, while a local project memory keeps conversation history and task checkpoints available across provider changes.

The app is an orchestration client. It does not bypass provider limits, impersonate browser sessions, scrape consumer apps, or transfer one provider's credentials to another. Each provider connection must use an officially supported API or OAuth flow and the user's own entitlement.

## Core product rules
1. One unified chat; provider identity is visible on every assistant response.
2. Up to five AI accounts total across OpenAI, Anthropic and Google.
3. Account selection is deterministic: preferred provider, account priority, then stable ID.
4. Failover is allowed only for retryable rate-limit or temporary-unavailability errors, and only to another account the user has authorized.
5. Invalid/revoked credentials stop the request and ask the user to reconnect; do not silently loop.
6. Shared project memory is local-first and provider-neutral.
7. Before switching provider mid-task, save a checkpoint containing the goal, completed work, decisions, pending work and relevant file references.
8. Provider tokens are encrypted with Android Keystore-backed AES-GCM. Never commit secrets or put tokens in URLs/logs.
9. Google Sign-In authenticates the NEXORA app user; it does not grant ChatGPT, Claude or Gemini API access.
10. MCP tools require explicit server trust and per-tool approval. High-impact actions require confirmation.
11. Terminal execution is deny-by-default. The current utility terminal is not a general shell.
12. Network requests use HTTPS, bounded timeouts, cancellation and redacted diagnostics.

## App modules

### Unified Chat Core
- Streaming message state: queued, sending, streaming, complete, failed, cancelled.
- Provider/model/account attribution per response.
- Retry, stop-generation, copy, regenerate and edit-and-resend.
- Attachments: images, text, PDFs and code files with explicit size/type limits.
- Conversation search and project association.
- User-visible explanation when no provider is connected.

### Account Manager
- Five global account slots.
- Provider, label, authentication method, priority, enabled state and last successful use.
- Add, reconnect, test connection, set preferred, reorder, disable and remove.
- Removing an account also deletes its encrypted credential alias.
- No credential values are displayed after save.

### AI Router
- Inputs: prompt, project ID, preferred provider, selected model, account exclusions and task metadata.
- Candidate filter: enabled + authorized + supported adapter.
- Candidate order: preferred provider, priority, stable account ID.
- Retryable failures: provider rate limit and temporary provider unavailability.
- Non-retryable failures: invalid credentials, policy denial, malformed request, user cancellation.
- Enforce bounded retries and record the attempted account IDs.
- Never claim that failover succeeded until an adapter returns a response.

### Provider adapters
- OpenAI adapter: official API authentication, model listing where supported, streaming and usage/error mapping.
- Anthropic adapter: official API authentication, model selection, streaming and error mapping.
- Gemini adapter: official API authentication, model selection, streaming and error mapping.
- Provider-specific headers, request schemas and token limits stay inside each adapter.
- API keys are user-supplied credentials; optional OAuth only where the provider officially supports the intended app use.

### Shared Project Memory
- Project metadata: title, description, created/updated timestamps.
- Conversation messages: role, provider, model, content, timestamps and attachment references.
- Checkpoints: objective, context summary, completed items, decisions, open questions, next actions and file references.
- Searchable local history and export/import.
- Memory controls: pause, clear project, delete individual conversation and export.
- Never send the full local database to a provider by default; only send the context required for the current request.

### MCP Manager
- Register remote Streamable HTTP or supported SSE endpoints.
- Endpoint metadata stored separately from credentials.
- HTTPS required except explicit localhost development mode.
- Discover tools, show schema and require user approval before first use.
- Per-tool allow/deny, timeout, output size cap and audit trail.
- Tool calls must be visible in the chat timeline.
- Do not auto-run destructive or financial actions.

### Terminal and project workspace
- Current implementation: restricted utility commands only.
- Future shell: isolated project workspace, no unrestricted device shell, explicit command permissions, process timeout, output cap and cancellation.
- Git operations: status, diff, branch, commit and push only after user authorization.
- File access scoped to app-owned project directories or user-selected document URIs.
- Never execute a command received from an AI without showing it and obtaining approval.

### Google app authentication
- Credential Manager obtains Google identity.
- ID token must be verified by a trusted backend before granting server-side identity.
- Store only non-sensitive profile display fields locally.
- Do not embed OAuth client secrets in the APK.
- Google login is separate from provider account authorization.

## UI navigation
- Chat: unified conversation, provider selector, attachment, send and response attribution.
- Projects: project list, checkpoints, files and history.
- Accounts: five account slots, provider connection status and priority.
- Tools: MCP servers, tool approvals and terminal.
- Settings: privacy, memory, model defaults, routing, diagnostics and export.

## Privacy and security
- Android Keystore AES-GCM for local provider credentials.
- Redact authorization headers, tokens and personal file contents from logs.
- Network Security Config blocks cleartext by default.
- Use least-privilege Android permissions.
- App backup excludes credentials and private memory unless the user explicitly enables encrypted export.
- Provide delete-account, delete-project and clear-all-local-data controls.
- Never put API secrets in GitHub Actions logs, source files or repository secrets that are not needed by the build.

## Quality gates
- Unit tests for account cap, ordering, removal and credential cleanup.
- Router tests for preferred provider, priority, rate-limit failover and authorization failure.
- Credential vault tests for encrypt/decrypt, wrong alias, removal and key invalidation behavior.
- MCP tests for HTTPS validation, duplicate endpoints and disabled servers.
- Memory tests for checkpoint save/load and project isolation.
- UI tests for empty state, account settings, send flow and failure messages.
- GitHub Actions: lint, unit tests, debug APK build and artifact upload.
- A green build is not proof of live provider connectivity; test each provider with an authorized account.

## Delivery phases
1. Foundation: contracts, router, account registry and secure credential vault.
2. Provider connectivity: official adapters, model selection, streaming and error mapping.
3. Continuity: project memory, checkpoint handoff and file references.
4. Tools: MCP protocol client, approvals and restricted terminal.
5. Product polish: full Compose UI, accessibility, responsive layouts and diagnostics.
6. Release: CI gates, signing configuration, privacy review and APK release.
