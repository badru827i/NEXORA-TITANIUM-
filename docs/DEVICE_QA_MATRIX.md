# NEXORA TITANIUM — Device QA Matrix and Implementation Gates

## Audit findings
The previous prototype had inert navigation buttons, toast-only provider/project controls, no five-slot account workflow, and no separate screen states. The revised prototype now includes navigable workspace sections, demo account slots, routing preference toggles, local demo checkpoints, history, project switching, dialogs, keyboard send behavior and explicit no-live-provider labels.

## Responsive matrix
| Target | Width | Navigation | Layout |
|---|---:|---|---|
| Compact phone | 320–599 CSS px | Bottom navigation | Single column, sticky composer |
| Large phone | 600–699 px | Bottom navigation | Single column |
| Small tablet | 700–839 px | Icon rail | Content canvas |
| Tablet | 840–1199 px | Icon rail | Centered content; contextual drawer planned |
| Desktop | 1200–1599 px | Full sidebar | Chat + right inspector |
| Wide desktop | >=1600 px | Full sidebar | Bounded content + wider inspector |

Android production must use actual available window width and WindowSizeClass, not device model checks. Handle rotation, split-screen, foldables, IME insets, cutouts and gesture navigation.

## Screen acceptance criteria
- Chat: empty and populated states; Enter sends, Shift+Enter adds newline; no duplicate sends; composer stays above mobile navigation and keyboard.
- Projects: create/select project; active title updates; project state remains isolated.
- History: empty/populated; content rendered as text, not trusted HTML.
- Files: explain permission and upload states; production uses Storage Access Framework and persisted URI grants.
- Accounts: exactly five slots; add/remove; counter updates; no demo record is represented as authorized.
- Router: manual/automatic and ask-before-switch settings; no fake live failover.
- Memory: checkpoint count and transcript; explicit note that prototype checkpoint is not AI-generated summary.
- MCP: no connected server; approval-first and credential security explained.
- Terminal: no shell execution in prototype; production terminal must be app-sandboxed and allowlisted.
- Settings: reduced motion and local persistence toggles with switch semantics.

## Test viewport list
320x640, 360x800, 390x844, 430x932 portrait; 600x960, 768x1024, 834x1194 portrait and landscape; 1024x768, 1280x800, 1440x900, 1920x1080 desktop. Also test Android multi-window, fold/unfold, IME open, 1.3x and 2.0x text scale, TalkBack, keyboard-only navigation and reduced motion.

## Release gates
1. No horizontal overflow or clipped composer/dialog at target widths.
2. All controls keyboard reachable with visible focus and meaningful accessible labels.
3. Android touch targets >=48dp; web controls >=44 CSS px where practical.
4. Every async state has loading, success, retry and error behavior.
5. Every live AI response identifies provider, account and model when known.
6. Provider switch is never silent; show reason and respect confirmation preference.
7. Secrets never enter browser localStorage, Android preferences, logs, screenshots or Git.
8. No APK-ready claim until Android CI succeeds and artifact is tested on real devices.

## Android implementation plan
- Adaptive navigation: bottom bar for compact, rail for medium, drawer/permanent navigation for expanded.
- ViewModel owns conversation and composer state; drafts survive process recreation.
- Room with migrations for projects, conversations, messages and checkpoints; do not hold unbounded transcript in Compose state.
- Keystore-backed secure credential storage; Google app identity is not provider authorization.
- Use Storage Access Framework for files; do not request broad storage access without need.
- IME-aware composer, edge-to-edge insets, landscape and split-screen tests.
- Compose UI tests across compact/medium/expanded window classes.
- Provider adapters, OAuth/API authorization, retry classification and failover are separate from UI.
- MCP approval, restricted terminal, sync and real file transfer must each have explicit security review.

## Scope truth
This PR improves design docs and browser prototype. It does not yet implement production Android screens, provider clients, provider OAuth, encrypted token vault, live failover, cloud sync, MCP runtime or shell execution.
