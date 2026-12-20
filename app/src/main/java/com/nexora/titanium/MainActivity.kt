package com.nexora.titanium

import android.os.Bundle
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.nexora.titanium.auth.AuthRepository
import com.nexora.titanium.auth.GoogleAuthManager
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF090D18)
private val Panel = Color(0xFF151C2D)
private val Violet = Color(0xFF8B7CFF)
private val Muted = Color(0xFF9BA8C3)

data class ChatMessage(val text: String, val fromUser: Boolean)

/** Resolve the hosting Activity through Compose/themed ContextWrapper layers. */
private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        val next = current.baseContext
        if (next === current) break
        current = next
    }
    return current as? Activity
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexoraApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexoraApp() {
    var selectedModel by remember { mutableStateOf("Auto Router") }
    var prompt by remember { mutableStateOf("") }
    var showAccounts by remember { mutableStateOf(false) }
    var showTerminal by remember { mutableStateOf(false) }
    var showMcp by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val settingsPreferences = remember(context) { context.getSharedPreferences("nexora_settings", Context.MODE_PRIVATE) }
    var autoSaveMemory by remember { mutableStateOf(settingsPreferences.getBoolean("auto_save_memory", true)) }
    var autoFailover by remember { mutableStateOf(settingsPreferences.getBoolean("auto_failover", false)) }
    var mcpName by remember { mutableStateOf("") }
    var mcpUrl by remember { mutableStateOf("") }
    var mcpSaved by remember { mutableStateOf(false) }
    var terminalInput by remember { mutableStateOf("") }
    var terminalOutput by remember { mutableStateOf("NEXORA local utility terminal\\nType help to see supported commands.") }
    val googleAuthManager = remember(context) { GoogleAuthManager(context) }
    val authRepository = remember(context) { AuthRepository(context) }
    var googleEmail by remember { mutableStateOf(authRepository.getActiveEmail()) }
    val googleProfiles = remember { mutableStateListOf<AuthRepository.GoogleProfile>().apply { addAll(authRepository.getProfiles()) } }
    var googleAuthMessage by remember { mutableStateOf("No Google profile has been added yet.") }
    var googleBusy by remember { mutableStateOf(false) }
    var chatStatus by remember { mutableStateOf("No AI provider is connected. Connect ChatGPT, Claude or Gemini to enable live responses.") }
    val coroutineScope = rememberCoroutineScope()
    val memoryStore = remember(context) { WorkMemoryStore(context.applicationContext) }
    val projectId = "default-project"
    val messages = remember(memoryStore) { mutableStateListOf<ChatMessage>().apply { addAll(memoryStore.loadMessages(projectId)) } }
    val models = listOf("Auto Router", "ChatGPT", "Claude", "Gemini")

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink, surface = Panel, primary = Violet,
            onBackground = Color.White, onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Ink,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("NEXORA TITANIUM", fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text("MULTI-AI WORKSPACE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showTerminal = true }) { Icon(Icons.Default.Terminal, contentDescription = "Terminal") }
                        IconButton(onClick = { showMcp = true }) { Icon(Icons.Default.Extension, contentDescription = "Custom MCP") }
                        IconButton(onClick = { showAccounts = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Accounts")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink)
                )
            },
            bottomBar = {
                Column(Modifier.background(Ink).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { /* attachment picker planned */ }) {
                            Icon(Icons.Default.AttachFile, null)
                            Spacer(Modifier.width(5.dp))
                            Text("Attach")
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Messages stay on this device", color = Muted, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = prompt, onValueChange = { prompt = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Message your AI team…", color = Muted) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                        IconButton(onClick = {
                            if (prompt.isNotBlank()) {
                                val userText = prompt.trim()
                                messages.add(ChatMessage(userText, true))
                                if (autoSaveMemory) {
                                    memoryStore.saveMessage(projectId, userText, true)
                                    val checkpoint = messages.takeLast(12).joinToString("\\n") { if (it.fromUser) "User: ${it.text}" else "AI: ${it.text}" }
                                    memoryStore.saveCheckpoint(projectId, checkpoint, messages.size)
                                }
                                chatStatus = when (selectedModel) {
                                    "Auto Router" -> "Message saved. Auto Router is waiting for a connected and authorized provider."
                                    else -> "Message saved. $selectedModel is not connected yet; no AI response was generated."
                                }
                                prompt = ""
                            }
                        }) { Icon(Icons.Default.Send, contentDescription = "Send", tint = Violet) }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ACTIVE ENGINE", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text(if (autoSaveMemory) "● SHARED MEMORY • AUTO-SAVE ON" else "● SHARED MEMORY • AUTO-SAVE PAUSED", color = if (autoSaveMemory) Color(0xFF55D6A3) else Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = selectedModel, onValueChange = {}, readOnly = true,
                        label = { Text("Choose AI") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF303B55)
                        )
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        models.forEach { model ->
                            DropdownMenuItem(text = { Text(model) }, onClick = {
                                selectedModel = model; expanded = false
                            })
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (messages.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("N", color = Violet, fontSize = 58.sp, fontWeight = FontWeight.Black)
                        Text("One chat. Multiple AI minds.", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text("ChatGPT  •  Claude  •  Gemini", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(20.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("YOUR AI CONTROL CENTER", color = Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text("Connect provider accounts to start chatting. Auto Router and account failover will activate after secure provider setup.", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text(chatStatus, color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(messages) { msg ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                                Surface(
                                    color = if (msg.fromUser) Color(0xFF29264D) else Panel,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(0.88f)
                                ) { Text(msg.text, Modifier.padding(14.dp), fontSize = 14.sp) }
                            }
                            }
                        }
                    }
                }
            }
        }


        if (showTerminal) {
            AlertDialog(
                onDismissRequest = { showTerminal = false },
                title = { Text("NEXORA Terminal") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Restricted local utility terminal", color = Violet, fontSize = 12.sp)
                        Surface(color = Ink, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(terminalOutput, Modifier.padding(12.dp), color = Color(0xFF9FE8C3), fontSize = 12.sp)
                        }
                        OutlinedTextField(value = terminalInput, onValueChange = { terminalInput = it }, label = { Text("Command") }, singleLine = true)
                        Button(onClick = {
                            val command = terminalInput.trim()
                            val result = when (command) {
                                "help" -> "Supported: help, pwd, ls, date, whoami, clear"
                                "pwd" -> context.filesDir.absolutePath
                                "ls" -> context.filesDir.list()?.joinToString("\\n") ?: "(empty)"
                                "date" -> java.time.LocalDateTime.now().toString()
                                "whoami" -> "Android app sandbox (UID ${android.os.Process.myUid()})"
                                "clear" -> ""
                                else -> "Command not allowed. Utility commands only."
                            }
                            terminalOutput = if (command == "clear") "" else "$ $command\\n$result"
                            terminalInput = ""
                        }, modifier = Modifier.fillMaxWidth()) { Text("Run") }
                        Text("Arbitrary shell execution and device-wide access are disabled for safety.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showTerminal = false }) { Text("Close") } },
                containerColor = Panel
            )
        }

        if (showMcp) {
            AlertDialog(
                onDismissRequest = { showMcp = false },
                title = { Text("Custom MCP Server") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Save a custom MCP endpoint. Live connection and tool discovery are not implemented yet.", color = Muted, fontSize = 12.sp)
                        OutlinedTextField(value = mcpName, onValueChange = { mcpName = it }, label = { Text("Server name") }, singleLine = true)
                        OutlinedTextField(value = mcpUrl, onValueChange = { mcpUrl = it }, label = { Text("MCP endpoint URL") }, singleLine = true)
                        Text(if (mcpSaved) "Configuration saved on this device" else "No custom server saved", color = if (mcpSaved) Color(0xFF55D6A3) else Muted, fontSize = 11.sp)
                        Button(onClick = {
                            if (mcpName.isNotBlank() && (mcpUrl.startsWith("https://") || mcpUrl.startsWith("http://"))) {
                                context.getSharedPreferences("nexora_mcp", android.content.Context.MODE_PRIVATE).edit()
                                    .putString("server_name", mcpName.trim())
                                    .putString("server_url", mcpUrl.trim()).apply()
                                mcpSaved = true
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Save MCP Configuration") }
                        Text("Only add servers you trust. Do not put access tokens in the URL.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showMcp = false }) { Text("Close") } },
                containerColor = Panel
            )
        }

        if (showAccounts) {
            AlertDialog(
                onDismissRequest = { showAccounts = false },
                title = { Text("Connected AI accounts") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Google account profiles", color = Violet, fontWeight = FontWeight.Bold)
                        Text("Google profiles: ${googleProfiles.size}/5", color = if (googleProfiles.isNotEmpty()) Color(0xFF55D6A3) else Muted, fontSize = 13.sp)
                        Text(googleEmail?.let { "Active account: $it" } ?: "No active Google account", color = if (googleEmail != null) Color(0xFF55D6A3) else Muted, fontSize = 12.sp)
                        Text(googleAuthMessage, color = Muted, fontSize = 11.sp)
                        Button(onClick = {
                            val host = context.findActivity()
                            if (googleProfiles.size >= AuthRepository.MAX_GOOGLE_ACCOUNTS) googleAuthMessage = "Maximum 5 accounts reached. Remove one first."
                            else if (host == null) googleAuthMessage = "Activity context unavailable. Reopen Settings and try again."
                            else {
                                googleBusy = true
                                googleAuthMessage = "Opening Google account picker…"
                                coroutineScope.launch {
                                    try {
                                        val session = googleAuthManager.signIn(host)
                                        if (authRepository.saveProfile(session)) {
                                            googleProfiles.clear(); googleProfiles.addAll(authRepository.getProfiles())
                                            googleEmail = authRepository.getActiveEmail()
                                            googleAuthMessage = "Google profile saved. ${googleProfiles.size}/5 profiles. This stores profile details only; backend identity verification is not implemented."
                                        } else googleAuthMessage = "Maximum 5 Google accounts reached. Remove one first."
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        googleAuthMessage = "Google sign-in was cancelled."; throw cancelled
                                    } catch (error: Exception) {
                                        Log.e("NEXORA_AUTH", "Google sign-in failed", error)
                                        googleAuthMessage = when {
                                            error.message.orEmpty().contains("[16] Account reauth failed", ignoreCase = true) ->
                                                "GOOGLE REAUTH FAILED (16). The account picker returned, but Google did not issue a credential. Check: (1) Android OAuth client package = com.nexora.titanium, (2) SHA-1 matches the signing certificate of this installed APK, (3) Web client ID in strings.xml is the Web application client ID, and (4) your account is allowed in OAuth consent-screen test users. Update Google Play services and sign in to that Google account in Android Settings, then retry. NEXORA has not received or saved a login token."
                                            error is androidx.credentials.exceptions.GetCredentialCancellationException ->
                                                "Google sign-in was cancelled or authorization was interrupted. No account was saved. If you did not cancel, check the Android OAuth package/SHA-1 and Web client ID, then retry after resolving any Google account security prompt."
                                            error is androidx.credentials.exceptions.NoCredentialException ->
                                                "No eligible Google credential found. Add a Google account to this device, enable Google sign-in prompts, or use the explicit Google sign-in flow."
                                            else ->
                                                "Google sign-in failed (${error.javaClass.simpleName}): ${error.message ?: "No detail returned"}. No account was saved. Check the OAuth package, signing SHA-1 and Web client ID."
                                        }
                                    } finally { googleBusy = false }
                                }
                            }
                        }, enabled = !googleBusy && googleProfiles.size < AuthRepository.MAX_GOOGLE_ACCOUNTS, modifier = Modifier.fillMaxWidth()) {
                            Text(if (googleBusy) "Connecting…" else "＋ Add Google Account")
                        }
                        Text("SAVED GOOGLE ACCOUNTS", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (googleProfiles.isEmpty()) Text("No Google accounts saved yet.", color = Muted, fontSize = 12.sp)
                        googleProfiles.forEach { profile ->
                            Surface(color = if (profile.email == googleEmail) Color(0xFF29264D) else Ink, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(profile.displayName ?: profile.email, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        if (profile.displayName != null) Text(profile.email, color = Muted, fontSize = 10.sp)
                                        Text(if (profile.email == googleEmail) "ACTIVE" else "SAVED", color = if (profile.email == googleEmail) Color(0xFF55D6A3) else Muted, fontSize = 9.sp)
                                    }
                                    if (profile.email != googleEmail) TextButton(onClick = {
                                        authRepository.setActiveAccount(profile.email); googleEmail = authRepository.getActiveEmail()
                                        googleAuthMessage = "Active profile label switched. This does not re-authenticate Google or switch ChatGPT/Claude/Gemini accounts. Shared project chat remains unchanged."
                                    }) { Text("Use") }
                                    TextButton(onClick = {
                                        authRepository.removeProfile(profile.email); googleProfiles.clear(); googleProfiles.addAll(authRepository.getProfiles())
                                        googleEmail = authRepository.getActiveEmail(); googleAuthMessage = "Profile removed from this device. Project chat remains."
                                    }) { Text("Remove") }
                                }
                            }
                        }
                        Text("Important: these are saved Google profile labels, not five active Google sessions. Switching a profile does not authenticate a provider or change its quota. ChatGPT, Claude and Gemini connections are separate.", color = Muted, fontSize = 12.sp)
                        listOf("OpenAI / ChatGPT", "Anthropic / Claude", "Google / Gemini").forEach {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(it, Modifier.weight(1f))
                                Text("Not connected", color = Muted, fontSize = 11.sp)
                            }
                        }
                        Divider(color = Color(0xFF303B55))
                        Text("APP SETTINGS", color = Violet, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-save shared memory")
                                Text("Keep chat history and checkpoints on this device", color = Muted, fontSize = 10.sp)
                            }
                            Switch(checked = autoSaveMemory, onCheckedChange = {
                                autoSaveMemory = it
                                settingsPreferences.edit().putBoolean("auto_save_memory", it).apply()
                            })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Automatic account failover")
                                Text(if (autoFailover) "Saved ON. Routing remains inactive until provider sign-in and quota checks work." else "Off. Enable after provider connections are configured.", color = Muted, fontSize = 10.sp)
                            }
                            Switch(checked = autoFailover, onCheckedChange = { enabled -> autoFailover = enabled; settingsPreferences.edit().putBoolean("auto_failover", enabled).apply() })
                        }
                        Text("Provider API/OAuth setup is required before live requests. Never paste secrets into a public repository.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showAccounts = false }) { Text("Close") } },
                containerColor = Panel
            )
        }
    }
}
