package com.nexora.titanium.terminal

/**
 * Validation layer for the in-app utility terminal.
 * This intentionally does not invoke /system/bin/sh or execute arbitrary commands.
 * A future project shell must use an explicit sandbox and per-command permissions.
 */
object TerminalCommandPolicy {
    private val allowedCommands = setOf("help", "pwd", "ls", "date", "whoami", "clear")

    data class ParsedCommand(val name: String, val arguments: List<String>)

    fun parse(input: String): ParsedCommand {
        val trimmed = input.trim()
        require(trimmed.isNotEmpty()) { "Enter a command." }
        require(trimmed.length <= 256) { "Command is too long." }
        require(trimmed.none { it in charArrayOf(';', '|', '&', '`', '$', '>', '<', '\\n', '\\r') }) {
            "Shell operators and command chaining are not allowed."
        }
        val parts = trimmed.split(Regex("\\s+"))
        val name = parts.first().lowercase()
        require(name in allowedCommands) { "Command is not in the approved utility allowlist." }
        require(parts.size == 1) { "Arguments are not supported by this utility command." }
        return ParsedCommand(name, emptyList())
    }
}
