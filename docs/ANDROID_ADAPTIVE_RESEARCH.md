# Android Adaptive UI Research Notes — NEXORA TITANIUM

Research basis: official Android Developers adaptive-app guidance and Jetpack Compose adaptive codelab, checked 22 December 2026.

## Key learning: design for the app window, not the phone model
The available app window can change while the same app is running because of rotation, fold/unfold, split-screen, desktop windowing and resizable windows. NEXORA must therefore react to current window width/height classes and preserve workspace state when those classes change. Do not branch on brand or a hard-coded “tablet” device flag.

Official references:
- https://developer.android.com/develop/ui/compose/build-adaptive-apps
- https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes
- https://developer.android.com/develop/adaptive-apps/guides/adaptive-dos-and-donts
- https://codelabs.developers.google.com/jetpack-compose-adaptability

## Recommended Compose architecture
1. Read current adaptive information from the Compose Material 3 Adaptive library, using currentWindowAdaptiveInfo().windowSizeClass.
2. Use NavigationSuiteScaffold so compact windows use a navigation bar and wider windows can use a navigation rail.
3. Use ListDetailPaneScaffold for project/conversation navigation where the list and selected detail should coexist on expanded windows.
4. Use SupportingPaneScaffold for the chat plus contextual inspector pattern on expanded windows; collapse the supporting pane on compact/medium windows.
5. Pass window size class as state to nested composables. Do not let every child independently query device type.
6. Keep the same project, conversation, selected provider, draft, scroll position and panel selection when the window class changes.

## NEXORA layout mapping
- Compact: bottom navigation; single chat pane; project/provider/memory controls as sheets; composer pinned above IME and gesture insets.
- Medium: navigation rail; centered conversation; optional modal inspector; account cards may use two columns only when they remain readable.
- Expanded: permanent navigation drawer/rail, conversation center, supporting context pane. Do not stretch message text across the entire display.
- Large / extra-large: bounded content width, additional inspector space and optional file/project list pane; preserve readable line lengths.
- Landscape phones and foldables: consider both width and height classes. A wide but short window may still require a single-pane layout.

## Interaction and input requirements
- Keyboard, mouse, trackpad and stylus are first-class input methods on tablets and desktop.
- Provide visible focus, Tab order, Enter/Escape behavior and keyboard shortcut discoverability.
- Reposition dialogs and menus so they remain reachable in split-screen and on large displays.
- Never lock orientation or force a fixed aspect ratio as a substitute for responsive layout.

## Implementation caution
The exact Gradle coordinates and versions for Compose Material 3 Adaptive must be selected to match the repository's Compose BOM and Kotlin/Compose plugin. Do not paste an arbitrary version into app/build.gradle.kts without dependency resolution and CI verification.

## Acceptance tests
- Resize an emulator window continuously across compact, medium and expanded thresholds.
- Fold/unfold a foldable emulator while a draft and open project remain active.
- Rotate a phone with keyboard open and verify composer visibility.
- Open split-screen and verify navigation and content remain usable.
- Use keyboard-only navigation and TalkBack.
- Verify no excessive line length, clipped controls, or lost draft/scroll state.
