package com.nexora.titanium.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TerminalCommandPolicyTest {
    @Test
    fun acceptsApprovedCommands() {
        assertEquals("help", TerminalCommandPolicy.parse("help").name)
        assertEquals("pwd", TerminalCommandPolicy.parse("pwd").name)
        assertEquals("clear", TerminalCommandPolicy.parse("clear").name)
    }

    @Test
    fun rejectsUnapprovedCommands() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalCommandPolicy.parse("rm")
        }
    }

    @Test
    fun rejectsShellChaining() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalCommandPolicy.parse("ls; whoami")
        }
    }

    @Test
    fun rejectsArguments() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalCommandPolicy.parse("ls /")
        }
    }
}
