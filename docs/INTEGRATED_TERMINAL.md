# NEXORA Integrated Terminal

## Current implementation

The Android app now opens a full-screen terminal surface from the terminal icon in the main top bar.

- Executes commands through Android's `/system/bin/sh` using the app's own UID.
- Uses a private workspace at `files/terminal-workspace`.
- Built-in commands: `help`, `pwd`, `ls`, `cd`, `clear`, and `history`.
- Other commands are passed to the Android shell.
- Runs commands off the UI thread, merges standard output and errors, limits execution to 10 seconds, and truncates displayed output.
- The terminal is local-only; it does not require Firebase, a server, or a network connection.

## Important Android limits

This is an embedded Android shell, not a complete Termux distribution. Android's base system does not guarantee Python, Node.js, Git, compilers, or package managers. Those runtimes need to be bundled or installed through a separately designed, compatible runtime layer before NEXORA can advertise them as supported.

Commands run as the NEXORA app UID, never as root. The built-in `cd` command is restricted to the NEXORA workspace. Other shell commands can still access paths that Android already permits the app UID to read or write. The app cannot bypass Android's sandbox, permissions, or SELinux policy. Do not run commands or scripts from untrusted sources.

## Next engineering stages

1. Add persistent terminal sessions and a proper PTY backend so interactive programs can receive input and resize correctly.
2. Add workspace file browser, editor, import/export, and per-project working directories.
3. Bundle a maintained Python runtime; evaluate Node.js and Git runtimes separately for APK size, ABI coverage, licensing, and security updates.
4. Add command cancellation, process lifecycle cleanup, output streaming, and bounded history persistence.
5. Add an explicit permission/confirmation layer for destructive commands and external-storage access.
6. Add tests for workspace path traversal, command timeout, output truncation, and process cleanup.

## Not implemented yet

- Termux package repository or `pkg` command.
- Python, Node.js, Git, Kotlin compiler, Android SDK, or Gradle toolchain bundled in the APK.
- Root access, unrestricted device filesystem access, or background daemon sessions.
- Interactive PTY features such as full-screen editors, terminal cursor control, and persistent environment variables.
- AI-generated command execution without user review.

The current screen is a first working shell foundation. It must pass Android CI and device testing before it is described as production-ready.
