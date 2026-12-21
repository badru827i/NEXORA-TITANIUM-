# NEXORA TITANIUM — Universal AI Workspace UX Architecture

Version: 4.0 · Status: design specification + responsive interaction prototype

## Product promise
One workspace, multiple authorized AI providers, one continuous project context. The interface must make provider identity, account identity, memory scope, privacy, and failover state visible. Never imply that Google Sign-In connects a ChatGPT or Claude account: Google identity is app sign-in only; provider access requires each provider's official API/OAuth authorization.

## Product principles
1. Conversation first: launch directly into the active workspace; no unnecessary landing dashboard.
2. Continuity: project transcript, files, instructions, decisions and checkpoints are local-first and provider-neutral.
3. Honest routing: show selected provider/account, routing reason, availability, limits and fallback result.
4. Progressive disclosure: common chat actions stay visible; advanced controls live in contextual panels.
5. Responsive by design: one information architecture, different navigation density and panel behavior per device.
6. Secure by default: tokens in Android Keystore / platform secure storage; never in logs, exported backups, source control or plain preferences.
7. Accessible: semantic labels, keyboard navigation, visible focus, scalable type, contrast, reduced motion and touch targets >=44dp.

## Navigation and information architecture
- Workspace / Chat: conversation, provider selector, composer, attachments, response actions.
- Projects: project list, project instructions, files, knowledge, timeline and checkpoints.
- Accounts: up to five connected provider identities overall; provider-specific account cards, scopes, health and reconnect.
- Models & Routing: Auto Router, preferred provider, account priority, manual override, fallback policy and transparent routing history.
- Memory: current project memory, global memory, saved decisions, exclusions, checkpoints, export/delete controls.
- Tools: MCP servers, discovered tools, permissions, approval history and connection health.
- Files: local project files, imports, previews, source and generated artifacts.
- Terminal Studio: restricted local terminal, command allowlist, execution history, workspace directory and safety explanation.
- Settings: appearance, device layout, privacy, notifications, accessibility, diagnostics and about.

## Core screen inventory
1. Chat — default screen, desktop three-column workspace; mobile single-column with sheets.
2. Project switcher — recent, pinned, search, create project.
3. Account center — five connection slots, provider grouping, status and authorization actions.
4. Provider connection flow — explain official authorization, permission scope, redirect/callback, success, expired and revoked states.
5. Routing rules — auto/manual mode, provider preference, account priority, quota/availability fallback and no-route state.
6. Memory center — project/global tabs, checkpoint timeline, source provenance, edit, pin and delete.
7. Project details — title, instructions, context summary, attached files and activity.
8. MCP tool registry — endpoint, transport, authentication alias, tool list, trust level, approval mode and test.
9. Terminal Studio — command line, output, working directory, allowlist, timeout and clear warning that app UID is not root.
10. File workspace — list/grid, file type, size, source, preview, import/export.
11. Search/history — conversations, projects, messages, filters and date ranges.
12. Settings — appearance, behavior, privacy, storage, accessibility and diagnostics.
13. Empty/loading/error/offline/permission-denied states for every data-driven screen.

## Responsive behavior
### Breakpoints
- Compact phone: 320–599 CSS px. Single column; bottom navigation; composer fixed above safe area; provider and project controls in compact chips; side panels become full-height sheets.
- Large phone / small tablet: 600–839 px. Single content column with optional modal side panel; two-column account cards when space permits.
- Tablet: 840–1199 px. Collapsible left rail; chat centered with max readable width; details panel opens as a right drawer; split view optional in landscape.
- Desktop: 1200–1599 px. Three-pane shell: 248px navigation, flexible chat, 300px context panel; keyboard shortcuts and hover affordances.
- Wide desktop: >=1600 px. Three panes with bounded content widths; extra whitespace, optional activity/inspector panel; never stretch message text edge-to-edge.
- Android window classes: compact <600dp, medium 600–839dp, expanded >=840dp; use WindowSizeClass and adaptive navigation rail/drawer.
- Rotation, split-screen, foldables and resize must preserve current project, draft, scroll position and selected panel.

### Layout rules
- Phone: top app bar + conversation + sticky composer + bottom navigation.
- Tablet: navigation rail + content; details as drawer.
- Desktop: sidebar + conversation + contextual inspector.
- Composer grows to 5–7 lines then scrolls internally; send button remains reachable; keyboard does not cover the draft.
- Respect system insets, display cutouts, gesture navigation, desktop title bars and keyboard.
- Minimum touch target 44x44 CSS px / 48dp Android recommended.
- Avoid horizontal scrolling except intentionally scrollable chip rows and code blocks.

## Visual system — Titanium
- Mood: premium, calm, precise, technical; not a noisy sci-fi HUD.
- Dark default: canvas #0B1020, elevated #121A2B, raised #192338, stroke #26334A, primary #8B7CFF, secondary #52B8FF, success #42D6A0, warning #F5B95C, danger #FF6B7A, text #F4F6FC, muted #A2AEC4.
- Light mode: warm near-white canvas, white surfaces, deep navy text, same semantic accent mapping with accessible contrast.
- Typography: system sans / Roboto on Android; system UI on web; 12/14/16/20/24/32 scale; body line-height 1.45–1.6.
- Radius: 10 small, 14 controls, 18 cards, 24 major surfaces. Spacing scale 4/8/12/16/20/24/32.
- Elevation: subtle borders and restrained shadows; glass blur only for floating overlays, never for all content.
- Motion: 120–220ms standard, 240–320ms panel transition; reduced-motion preference disables nonessential animation.
- Components: buttons (primary/secondary/quiet/destructive), icon buttons, chips, provider badges, account cards, status indicators, message bubbles, markdown blocks, code blocks, tool approval cards, file chips, composer, dialogs, sheets, tabs, segmented controls, toast, skeleton, empty/error states.

## Chat behavior
- Provider selector supports Auto Router and explicitly selected providers.
- Account selector appears only when multiple eligible accounts exist for the chosen provider.
- Each assistant response shows provider + account label, model label when known, and routing badge.
- Retry, regenerate, copy, edit prompt, branch conversation, continue with another provider, thumbs feedback.
- Tool calls are shown as named actions with permission and result; sensitive actions require explicit approval.
- Streaming: cancel, reconnect, partial output recovery and duplicate-send protection.
- Attachments: file picker, image/document preview, upload progress, remove, size/type validation.
- Composer draft persists locally across navigation and process recreation.

## Multi-account and failover logic
- Maximum five provider account connections in total (configurable product cap).
- Provider identity and account identity are separate entities.
- Connection statuses: disconnected, connecting, connected, expired, rate-limited, revoked, error.
- Priority order is user-configurable per provider; Auto Router may choose only eligible authorized accounts.
- Failover triggers only on configured retryable conditions (rate limit, transient network, provider unavailable); do not silently switch on auth, billing, policy or user-permission errors.
- On switch, create a checkpoint with project ID, conversation ID, summary, last messages, files/references, active instructions, tool state and timestamp.
- Handoff prompt is provider-neutral; never claim provider account sessions are shared.
- Show a visible event: “Switched from Provider A / Account label to Provider B / Account label — reason”.
- User can pause, cancel or override automatic routing.
- If no eligible account exists, explain the exact blocker and offer reconnect/manual choice.

## Memory and data model
- Project: id, title, description, instructions, createdAt, updatedAt, pinned.
- Conversation: id, projectId, title, providerPreference, createdAt, updatedAt.
- Message: id, conversationId, role, content, attachments, providerId, accountId, status, timestamp.
- ProviderAccount: id, provider, displayLabel, authState, secureCredentialAlias, priority, lastHealthCheck.
- Checkpoint: id, projectId, conversationId, summary, decisions, activeTasks, files, lastMessageId, createdAt.
- ProjectFile: id, projectId, uri, mimeType, size, source, checksum, createdAt.
- RoutingEvent: id, requestedProvider, selectedProvider, selectedAccount, reason, outcome, timestamp.
- MCPServer: id, endpoint, transport, credentialAlias, trustPolicy, enabled.
- ToolApproval: id, serverId, toolName, inputSummary, decision, timestamp.
- Local-first persistence; schema migrations; encrypted sensitive fields; explicit export/import; delete project removes associated data after confirmation.
- Memory UI distinguishes transcript, user-authored instructions, extracted summaries and inferred suggestions. User can edit/disable inferred memory.

## Privacy and safety UX
- Explain that Google Sign-In is app identity only.
- Explain provider authorization and data sent to each provider before connection.
- Per-provider consent, disconnect/revoke, clear local cache, export and delete account data.
- Never show raw access/refresh tokens. Never log secrets or prompt contents in diagnostics by default.
- MCP tools default to ask-before-run; allow per-tool trust settings and show arguments before execution.
- Terminal is explicitly sandboxed to app UID; no root implication. Command allowlist, timeout, output cap and cancellation.
- Network status and local-only status must be explicit.

## Accessibility and quality gates
- WCAG AA contrast for web text and controls.
- TalkBack / VoiceOver names and logical focus order.
- 200% text scaling without clipping.
- Keyboard: Tab/Shift+Tab, Enter, Escape, Ctrl/Cmd+K search, Ctrl/Cmd+Enter send, Ctrl/Cmd+Shift+P provider switch.
- Reduced motion, high contrast and light/dark themes.
- Test 320px phone, 360/390/430px phones, 600/768/834px tablets, 1024px landscape tablet, 1280/1440/1920px desktop.
- Verify empty, populated, loading, offline, expired auth, rate limit, provider outage, denied permission, tool approval and partial-stream states.
- Performance: avoid rendering entire history at once; paging/virtualization; image previews lazy-loaded; no heavy blur in scrollable surfaces.

## Delivery phases
- P0: adaptive shell, chat screen, project selector, responsive navigation, theme tokens, accessibility.
- P1: provider account center, official provider adapters, secure token vault and health states.
- P2: shared project memory, checkpoint timeline, handoff summaries and failover policy.
- P3: attachments, file workspace, MCP registry and approvals.
- P4: Terminal Studio, keyboard shortcuts, diagnostics, export/import and cross-device sync only if a secure sync service is explicitly chosen.
- Each phase requires unit tests, UI tests at phone/tablet/window sizes, Android lint, debug APK build and manual device validation.

## Important implementation truth
This document and its HTML companion are design artifacts, not proof that provider APIs, account failover, cloud sync, or Figma screens are already implemented. Google Sign-In alone does not grant access to ChatGPT or Claude accounts. Use official provider APIs/OAuth flows and comply with their terms.
