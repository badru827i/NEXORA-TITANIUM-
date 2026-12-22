package com.nexora.titanium

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexora.titanium.auth.AuthRepository
import com.nexora.titanium.auth.GoogleAuthManager
import com.nexora.titanium.providers.ProviderAccount
import com.nexora.titanium.providers.ProviderAccountStore
import com.nexora.titanium.providers.ProviderApiClient
import com.nexora.titanium.providers.ProviderApiException
import com.nexora.titanium.providers.ProviderAuthMode
import com.nexora.titanium.providers.ChatGptOAuthManager
import com.nexora.titanium.providers.ProviderType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val Ink = Color(0xFF090D18)
private val Panel = Color(0xFF151C2D)
private val Violet = Color(0xFF8B7CFF)
private val Muted = Color(0xFF9BA8C3)
private val Success = Color(0xFF55D6A3)

data class ChatMessage(val text: String, val fromUser: Boolean)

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
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val googleAuthManager = remember(context) { GoogleAuthManager(context) }
    val authRepository = remember(context) { AuthRepository(context) }
    val memoryStore = remember(context) { WorkMemoryStore(context.applicationContext) }
    val accountStore = remember(context) { ProviderAccountStore(context.applicationContext) }
    val providerClient = remember { ProviderApiClient() }
    val chatGptOAuthManager = remember(context) { ChatGptOAuthManager(context.applicationContext) }

    var selectedModel by remember { mutableStateOf("Auto Router") }
    var prompt by remember { mutableStateOf("") }
    var showAccounts by remember { mutableStateOf(false) }
    var showAddAccount by remember { mutableStateOf(false) }
    var showTerminal by remember { mutableStateOf(false) }
    var showMcp by remember { mutableStateOf(false) }
    var autoSaveMemory by remember { mutableStateOf(true) }
    var autoFailover by remember { mutableStateOf(true) }
    var mcpName by remember { mutableStateOf("") }
    var mcpUrl by remember { mutableStateOf("") }
    var mcpSaved by remember { mutableStateOf(false) }
    var terminalInput by remember { mutableStateOf("") }
    var terminalOutput by remember { mutableStateOf("NEXORA local utility terminal\nType help to see supported commands.") }
    var googleEmail by remember { mutableStateOf(authRepository.getEmail()) }
    var googleAuthMessage by remember { mutableStateOf("Google sign-in is app identity only.") }
    var googleBusy by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    val accounts = remember(accountStore) {
        mutableStateListOf<ProviderAccount>().apply { addAll(accountStore.list()) }
    }
    val projectId = "default-project"
    val messages = remember(memoryStore) {
        mutableStateListOf<ChatMessage>().apply { addAll(memoryStore.loadMessages(projectId)) }
    }

    var selectedProvider by remember { mutableStateOf(ProviderType.OPENAI) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var accountLabel by remember { mutableStateOf("") }
    var accountModel by remember { mutableStateOf("") }
    var providerApiKey by remember { mutableStateOf("") }
    var accountError by remember { mutableStateOf<String?>(null) }
    var accountNotice by remember { mutableStateOf<String?>(null) }
    var chatGptBusy by remember { mutableStateOf(false) }

    fun persistMessage(
        message: ChatMessage,
        providerId: String? = null,
        accountId: String? = null
    ) {
        messages.add(message)
        if (autoSaveMemory) {
            memoryStore.saveMessage(
                projectId, message.text, message.fromUser,
                providerId = providerId, accountId = accountId
            )
        }
    }

    fun sendMessage() {
        val userText = prompt.trim()
        if (userText.isBlank() || isSending) return
        prompt = ""
        val userMessage = ChatMessage(userText, true)
        persistMessage(userMessage)
        isSending = true

        coroutineScope.launch {
            try {
                val eligible = when (selectedModel) {
                    "OpenAI" -> accounts.filter { it.provider == ProviderType.OPENAI }
                    "Anthropic" -> accounts.filter { it.provider == ProviderType.ANTHROPIC }
                    "Gemini" -> accounts.filter { it.provider == ProviderType.GEMINI }
                    else -> accounts.toList()
                }
                if (eligible.isEmpty()) {
                    memoryStore.recordRoutingEvent(
                        projectId, null, selectedModel, null, null,
                        "No eligible connected account", "no_route"
                    )
                    persistMessage(ChatMessage("No connected provider account matches this selection. Open Accounts and connect an official provider account.", false))
                    return@launch
                }

                val candidates = if (autoFailover) eligible else eligible.take(1)
                val projectInstructions = memoryStore.getProjectInstructions(projectId).trim()
                val transcript = buildString {
                    if (projectInstructions.isNotBlank()) {
                        append("Project instructions:\n")
                        append(projectInstructions)
                        append("\n\n")
                    }
                    append("Recent conversation:\n")
                    append(messages.takeLast(16).joinToString("\n\n") {
                        if (it.fromUser) "User: ${it.text}" else "Assistant: ${it.text}"
                    })
                }
                var answer: String? = null
                var lastFailure: Exception? = null
                var usedAccount: ProviderAccount? = null
                var fallbackUsed = false

                for (account in candidates) {
                    try {
                        var credential = accountStore.credential(account.id)
                            ?: throw ProviderApiException("Credential unavailable for ${account.label}. Reconnect this account.")
                        val useChatGptOAuth = account.authMode == ProviderAuthMode.CHATGPT_OAUTH
                        if (useChatGptOAuth) {
                            val refreshed = chatGptOAuthManager.refreshIfNeeded(credential)
                            val refreshedJson = refreshed.toJson()
                            if (refreshedJson != credential) accountStore.updateCredential(account.id, refreshedJson)
                            credential = refreshed.accessToken
                        }
                        answer = providerClient.generate(account, credential, transcript, useChatGptOAuth)
                        usedAccount = account
                        break
                    } catch (error: Exception) {
                        lastFailure = error
                        val retryable = (error as? ProviderApiException)?.retryable == true ||
                            error is java.io.IOException
                        if (!autoFailover || !retryable) throw error
                        fallbackUsed = true
                    }
                }

                if (answer == null) {
                    throw lastFailure ?: ProviderApiException("No provider could complete the request.")
                }
                val source = usedAccount?.let { "${it.provider.title} · ${it.label} · ${it.model}" } ?: "AI provider"
                memoryStore.recordRoutingEvent(
                    projectId, null, selectedModel, usedAccount?.provider?.title,
                    usedAccount?.label,
                    if (fallbackUsed) "Fallback after retryable provider failure" else "Selected by current routing order",
                    "success"
                )
                persistMessage(
                    ChatMessage("$source\n\n$answer", false),
                    usedAccount?.provider?.name,
                    usedAccount?.id
                )
                if (autoSaveMemory) {
                    val checkpoint = messages.takeLast(16).joinToString("\n") {
                        if (it.fromUser) "User: ${it.text}" else "Assistant: ${it.text}"
                    }
                    memoryStore.saveCheckpoint(projectId, checkpoint, messages.size)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = when (error) {
                    is ProviderApiException -> {
                        val status = error.httpCode?.let { " (HTTP $it)" }.orEmpty()
                        "Provider request failed$status: ${error.message ?: "Unknown provider error"}"
                    }
                    is java.io.IOException -> "Network error: check your connection and try again."
                    else -> "Request failed: ${error.message ?: error.javaClass.simpleName}"
                }
                memoryStore.recordRoutingEvent(
                    projectId, null, selectedModel, null, null,
                    message.take(200), "failed"
                )
                persistMessage(ChatMessage(message, false))
            } finally {
                isSending = false
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink,
            surface = Panel,
            primary = Violet,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Ink,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("NEXORA TITANIUM", fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text("OFFICIAL MULTI-AI WORKSPACE", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showTerminal = true }) {
                            Icon(Icons.Default.Terminal, contentDescription = "Terminal")
                        }
                        IconButton(onClick = { showMcp = true }) {
                            Icon(Icons.Default.Extension, contentDescription = "MCP settings")
                        }
                        IconButton(onClick = { showAccounts = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Accounts and settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink)
                )
            },
            bottomBar = {
                Column(Modifier.background(Ink).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isSending) "Contacting provider…" else "Credentials encrypted on this device",
                            color = Muted,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.weight(1f))
                        Text("${accounts.size}/5 ACCOUNTS", color = Violet, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            modifier = Modifier.weight(1f),
                            enabled = !isSending,
                            placeholder = { Text("Message your AI team…", color = Muted) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                        IconButton(onClick = { sendMessage() }, enabled = prompt.isNotBlank() && !isSending) {
                            if (isSending) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = Violet, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Send, contentDescription = "Send", tint = Violet)
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ACTIVE ENGINE", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (accounts.isNotEmpty()) "● ${accounts.size} PROVIDER ACCOUNT(S)" else "● NO PROVIDER CONNECTED",
                        color = if (accounts.isNotEmpty()) Success else Muted,
                        fontSize = 10.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = selectedModel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Choose AI") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Violet,
                            unfocusedBorderColor = Color(0xFF303B55)
                        )
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        listOf("Auto Router", "OpenAI", "Anthropic", "Gemini").forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = { selectedModel = model; expanded = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (messages.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("N", color = Violet, fontSize = 58.sp, fontWeight = FontWeight.Black)
                        Text("One chat. Multiple AI minds.", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text("OpenAI  •  Claude  •  Gemini", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(20.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Panel),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("OFFICIAL PROVIDER CONNECTIONS", color = Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Add your own provider API credential in Accounts. NEXORA sends requests to official provider APIs; Google Sign-In remains separate.",
                                    color = Muted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(messages) { msg ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    color = if (msg.fromUser) Color(0xFF29264D) else Panel,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(0.92f)
                                ) {
                                    Text(msg.text, Modifier.padding(14.dp), fontSize = 14.sp)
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
                        OutlinedTextField(
                            value = terminalInput,
                            onValueChange = { terminalInput = it },
                            label = { Text("Command") },
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                val command = terminalInput.trim()
                                val result = when (command) {
                                    "help" -> "Supported: help, pwd, ls, date, whoami, clear"
                                    "pwd" -> context.filesDir.absolutePath
                                    "ls" -> context.filesDir.list()?.joinToString("\n") ?: "(empty)"
                                    "date" -> java.time.LocalDateTime.now().toString()
                                    "whoami" -> "Android app sandbox (UID ${android.os.Process.myUid()})"
                                    "clear" -> ""
                                    else -> "Command not allowed. Utility commands only."
                                }
                                terminalOutput = if (command == "clear") "" else "$ $command\n$result"
                                terminalInput = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Run") }
                        Text("Arbitrary shell execution and device-wide access are disabled.", color = Muted, fontSize = 11.sp)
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
                        Text("Endpoint configuration is saved locally. Live MCP transport, discovery and tool execution are a separate pending module.", color = Muted, fontSize = 12.sp)
                        OutlinedTextField(value = mcpName, onValueChange = { mcpName = it }, label = { Text("Server name") }, singleLine = true)
                        OutlinedTextField(value = mcpUrl, onValueChange = { mcpUrl = it }, label = { Text("HTTPS MCP endpoint URL") }, singleLine = true)
                        Text(if (mcpSaved) "Configuration saved on this device" else "No custom server saved", color = if (mcpSaved) Success else Muted, fontSize = 11.sp)
                        Button(
                            onClick = {
                                if (mcpName.isNotBlank() && mcpUrl.startsWith("https://")) {
                                    context.getSharedPreferences("nexora_mcp", Context.MODE_PRIVATE).edit()
                                        .putString("server_name", mcpName.trim())
                                        .putString("server_url", mcpUrl.trim()).apply()
                                    mcpSaved = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save MCP Configuration") }
                        Text("Only add servers you trust. Never put access tokens in the URL.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showMcp = false }) { Text("Close") } },
                containerColor = Panel
            )
        }

        if (showAccounts) {
            AlertDialog(
                onDismissRequest = { showAccounts = false },
                title = { Text("Accounts & provider connections") },
                text = {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        accountNotice?.let { Text(it, color = Color(0xFFFFC66D), fontSize = 11.sp) }
                        Text("PROVIDER ACCOUNTS · ${accounts.size}/5", color = Violet, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        if (accounts.isEmpty()) {
                            Text("No provider account connected yet.", color = Muted, fontSize = 13.sp)
                        }
                        accounts.forEach { account ->
                            Card(colors = CardDefaults.cardColors(containerColor = Ink)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(account.label, fontWeight = FontWeight.SemiBold)
                                        Text("${account.provider.title} · ${account.model}", color = Muted, fontSize = 11.sp)
                                        Text(if (account.authMode == ProviderAuthMode.CHATGPT_OAUTH) "ChatGPT plan OAuth" else "Provider API key", color = Success, fontSize = 10.sp)
                                        Text("Credential protected by Android Keystore", color = Muted, fontSize = 10.sp)
                                    }
                                    TextButton(onClick = {
                                        coroutineScope.launch {
                                            var remoteRevoked = true
                                            if (account.authMode == ProviderAuthMode.CHATGPT_OAUTH) {
                                                val sessionJson = accountStore.credential(account.id)
                                                remoteRevoked = sessionJson != null &&
                                                    runCatching { chatGptOAuthManager.revoke(sessionJson) }.getOrDefault(false)
                                            }
                                            accountStore.remove(account.id)
                                            accounts.removeAll { it.id == account.id }
                                            if (!remoteRevoked) {
                                                accountNotice = "Account removed locally. Remote ChatGPT session revocation could not be confirmed; disconnect NEXORA in ChatGPT settings if needed."
                                            } else {
                                                accountNotice = "Provider account disconnected."
                                            }
                                        }
                                    }) { Text("Remove", color = Color(0xFFFF7B86)) }
                                }
                            }
                        }
                        Button(
                            onClick = { showAddAccount = true; accountError = null },
                            enabled = accounts.size < 5,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (accounts.size < 5) "Add provider account" else "Five account limit reached") }

                        Divider(color = Color(0xFF303B55))
                        Text("GOOGLE APP SIGN-IN", color = Violet, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(
                            googleEmail?.let { "Signed in as $it" } ?: "Not signed in",
                            color = if (googleEmail != null) Success else Muted,
                            fontSize = 13.sp
                        )
                        Text(googleAuthMessage, color = Muted, fontSize = 11.sp)
                        Button(
                            onClick = {
                                val host = context.findActivity()
                                if (host == null) {
                                    googleAuthMessage = "Activity context is unavailable."
                                } else {
                                    googleBusy = true
                                    googleAuthMessage = "Opening Google account picker…"
                                    coroutineScope.launch {
                                        try {
                                            val session = googleAuthManager.signIn(host)
                                            authRepository.saveProfile(session)
                                            googleEmail = session.email
                                            googleAuthMessage = "Google app sign-in succeeded. This does not connect AI providers."
                                        } catch (cancelled: CancellationException) {
                                            googleAuthMessage = "Google sign-in cancelled."
                                            throw cancelled
                                        } catch (error: Exception) {
                                            Log.e("NEXORA_AUTH", "Google sign-in failed", error)
                                            googleAuthMessage = "Google sign-in failed: ${error.message ?: error.javaClass.simpleName}"
                                        } finally {
                                            googleBusy = false
                                        }
                                    }
                                }
                            },
                            enabled = !googleBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (googleBusy) "Connecting…" else "Continue with Google") }
                        Text("Google login is only the NEXORA app identity. OpenAI, Anthropic and Gemini require their own provider credentials.", color = Muted, fontSize = 11.sp)

                        Divider(color = Color(0xFF303B55))
                        Text("WORKSPACE SETTINGS", color = Violet, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-save shared memory")
                                Text("Save chat history and checkpoints locally", color = Muted, fontSize = 10.sp)
                            }
                            Switch(checked = autoSaveMemory, onCheckedChange = { autoSaveMemory = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Retry / account failover")
                                Text("Retry only network, rate-limit and server errors", color = Muted, fontSize = 10.sp)
                            }
                            Switch(checked = autoFailover, onCheckedChange = { autoFailover = it })
                        }
                        Text("API usage and billing are separate from consumer ChatGPT or Claude subscriptions. Credentials are encrypted at rest but a compromised device can still expose app-held secrets.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showAccounts = false }) { Text("Close") } },
                containerColor = Panel
            )
        }

        if (showAddAccount) {
            AlertDialog(
                onDismissRequest = { showAddAccount = false; providerApiKey = "" },
                title = { Text("Connect official provider API") },
                text = {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = providerMenuExpanded,
                            onExpandedChange = { providerMenuExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedProvider.title,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Provider") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(providerMenuExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = providerMenuExpanded,
                                onDismissRequest = { providerMenuExpanded = false }
                            ) {
                                ProviderType.entries.forEach { provider ->
                                    DropdownMenuItem(
                                        text = { Text(provider.title) },
                                        onClick = {
                                            selectedProvider = provider
                                            accountModel = provider.defaultModel
                                            providerMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = accountLabel,
                            onValueChange = { accountLabel = it },
                            label = { Text("Account label") },
                            placeholder = { Text("e.g. OpenAI Personal") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = accountModel.ifBlank { selectedProvider.defaultModel },
                            onValueChange = { accountModel = it },
                            label = { Text("Model ID") },
                            singleLine = true
                        )
                        if (selectedProvider == ProviderType.OPENAI) {
                            Button(
                                onClick = {
                                    val host = context.findActivity()
                                    if (host == null) {
                                        accountError = "Could not open the system browser from this screen."
                                    } else {
                                        chatGptBusy = true
                                        accountError = null
                                        coroutineScope.launch {
                                            try {
                                                val session = chatGptOAuthManager.signIn(host)
                                                val account = accountStore.addChatGptOAuth(
                                                    accountLabel.ifBlank { session.email },
                                                    accountModel.ifBlank { "gpt-6.2-sol" },
                                                    session.toJson()
                                                )
                                                accounts.add(account)
                                                accountLabel = ""
                                                accountModel = ""
                                                providerApiKey = ""
                                                showAddAccount = false
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (error: Exception) {
                                                accountError = "ChatGPT sign-in failed: ${error.message ?: error.javaClass.simpleName}"
                                            } finally {
                                                chatGptBusy = false
                                            }
                                        }
                                    }
                                },
                                enabled = !chatGptBusy && accounts.size < 5,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (chatGptBusy) "Waiting for ChatGPT authorization…" else "Continue with ChatGPT (OAuth)") }
                            Text("For eligible open-source local apps. This uses the user's ChatGPT plan through OpenAI's documented OAuth flow; usage limits are shared with other apps.", color = Muted, fontSize = 11.sp)
                            Text("Or connect an OpenAI API key separately:", color = Muted, fontSize = 12.sp)
                        }
                        OutlinedTextField(
                            value = providerApiKey,
                            onValueChange = { providerApiKey = it },
                            label = { Text("Provider API key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        accountError?.let { Text(it, color = Color(0xFFFF7B86), fontSize = 12.sp) }
                        Text("The key is encrypted with Android Keystore and is not written to the repository. For a public multi-user service, use a trusted backend or provider-approved delegated OAuth.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        try {
                            val account = accountStore.add(
                                selectedProvider,
                                accountLabel.ifBlank { selectedProvider.title },
                                accountModel.ifBlank { selectedProvider.defaultModel },
                                providerApiKey
                            )
                            accounts.add(account)
                            accountLabel = ""
                            accountModel = ""
                            providerApiKey = ""
                            accountError = null
                            showAddAccount = false
                        } catch (error: Exception) {
                            accountError = error.message ?: "Could not save provider account."
                        }
                    }) { Text("Save securely") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddAccount = false; providerApiKey = ""; accountError = null }) { Text("Cancel") }
                },
                containerColor = Panel
            )
        }
    }
}
