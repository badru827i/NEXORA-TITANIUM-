package com.nexora.titanium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

private val TerminalBg = Color(0xFF070B13)
private val TerminalPanel = Color(0xFF111A2A)
private val TerminalGreen = Color(0xFF9FE8C3)
private val TerminalMuted = Color(0xFF91A0BA)
private val TerminalPurple = Color(0xFF9A8CFF)

private data class TerminalLine(val command: String, val output: String, val failed: Boolean = false)

/** Local Android shell UI. Commands run as this app's UID, never as root. */
@Composable
fun NexoraTerminal(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val workspace = remember(context) {
        File(context.filesDir, "terminal-workspace").apply { mkdirs() }.canonicalFile
    }
    var currentDirectory by remember { mutableStateOf(workspace) }
    var command by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(listOf<TerminalLine>()) }
    var history by remember { mutableStateOf(listOf<String>()) }
    val scope = rememberCoroutineScope()

    fun runCommand() {
        val input = command.trim()
        if (input.isEmpty() || running) return
        command = ""
        history = history + input
        if (input == "clear") { lines = emptyList(); return }
        if (input == "help") {
            lines = lines + TerminalLine(input, "NEXORA local shell\nBuilt-ins: help, pwd, ls, cd, clear, history\nOther commands are passed to /system/bin/sh.\nWorkspace: ${workspace.path}\nExamples: mkdir demo | echo Hello | ls -la | cat notes.txt")
            return
        }
        if (input == "history") {
            lines = lines + TerminalLine(input, history.mapIndexed { i, item -> "${i + 1}  $item" }.joinToString("\n"))
            return
        }
        if (input == "pwd") { lines = lines + TerminalLine(input, currentDirectory.path); return }
        if (input == "ls") {
            lines = lines + TerminalLine(input, currentDirectory.list()?.sorted()?.joinToString("\n") ?: "(empty or inaccessible)")
            return
        }
        if (input.startsWith("cd ") || input == "cd") {
            val destination = input.removePrefix("cd").trim().ifEmpty { workspace.path }
            val candidate = try {
                File(if (File(destination).isAbsolute) destination else File(currentDirectory, destination)).canonicalFile
            } catch (_: Exception) { null }
            if (candidate != null && (candidate == workspace || candidate.path.startsWith(workspace.path + File.separator)) && candidate.isDirectory) {
                currentDirectory = candidate
                lines = lines + TerminalLine(input, currentDirectory.path)
            } else lines = lines + TerminalLine(input, "cd: directory not found or outside NEXORA workspace", true)
            return
        }
        running = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val outputFile = File(workspace, ".nexora-terminal-output")
                try {
                    val process = ProcessBuilder("/system/bin/sh", "-c", input)
                        .directory(currentDirectory)
                        .redirectErrorStream(true)
                        .redirectOutput(outputFile)
                        .start()
                    val completed = process.waitFor(10, TimeUnit.SECONDS)
                    if (!completed) {
                        process.destroyForcibly()
                        "Command timed out after 10 seconds."
                    } else {
                        val raw = if (outputFile.exists()) outputFile.readText().take(48_000) else ""
                        val status = process.exitValue()
                        (raw.ifBlank { if (status == 0) "(completed with no output)" else "(no output)" }) +
                            if (status == 0) "" else "\n[exit code $status]"
                    }
                } catch (error: Exception) {
                    "Execution error: ${error.message ?: error.javaClass.simpleName}"
                } finally { runCatching { outputFile.delete() } }
            }
            lines = lines + TerminalLine(input, result, result.startsWith("Execution error") || result.startsWith("Command timed out"))
            running = false
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Surface(Modifier.fillMaxSize(), color = TerminalBg, shape = RoundedCornerShape(0.dp)) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = TerminalPurple)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text("NEXORA TERMINAL", color = Color.White, fontSize = 15.sp)
                        Text("LOCAL ANDROID SHELL • APP SANDBOX", color = TerminalMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White) }
                }
                Spacer(Modifier.height(8.dp))
                Surface(color = TerminalPanel, shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("WORKSPACE", color = TerminalMuted, fontSize = 9.sp)
                        Text(currentDirectory.path, color = TerminalGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(TerminalPanel, RoundedCornerShape(12.dp)).padding(10.dp)
                ) {
                    if (lines.isEmpty()) item {
                        Text("NEXORA local shell ready.\nType 'help' to view commands.", color = TerminalGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                    items(lines) { line ->
                        Text("$ ${line.command}", color = TerminalPurple, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Text(line.output, color = if (line.failed) Color(0xFFFF8E8E) else TerminalGreen, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Spacer(Modifier.height(10.dp))
                    }
                    if (running) item { Text("Running…", color = TerminalMuted, fontSize = 11.sp) }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = command, onValueChange = { command = it }, modifier = Modifier.weight(1f),
                        singleLine = true, placeholder = { Text("Enter command…", color = TerminalMuted) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { runCommand() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = TerminalPurple, unfocusedBorderColor = Color(0xFF34415C),
                            cursorColor = TerminalPurple
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { runCommand() }, enabled = !running && command.isNotBlank()) {
                        Text(if (running) "…" else "RUN")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Commands run as NEXORA's app UID, not root. Built-in cd stays inside the workspace; shell commands can access other paths already readable by the app. Python, Node.js, Git and package managers are not bundled yet.",
                    color = TerminalMuted, fontSize = 9.sp
                )
            }
        }
    }
}
