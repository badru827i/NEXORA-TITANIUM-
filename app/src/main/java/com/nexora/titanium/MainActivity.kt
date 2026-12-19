package com.nexora.titanium

import android.os.Bundle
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
    val context = LocalContext.current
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
                                val assistantText = "NEXORA is ready. Connect a provider account in Settings to enable live AI responses."
                                messages.add(ChatMessage(userText, true))
                                memoryStore.saveMessage(projectId, userText, true)
                                messages.add(ChatMessage(assistantText, false))
                                memoryStore.saveMessage(projectId, assistantText, false)
                                val checkpoint = messages.takeLast(12).joinToString("\\n") { if (it.fromUser) "User: ${it.text}" else "AI: ${it.text}" }
                                memoryStore.saveCheckpoint(projectId, checkpoint, messages.size)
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
                    Text("● SHARED MEMORY • AUTO-SAVE", color = Color(0xFF55D6A3), fontSize = 10.sp)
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

        if (showAccounts) {
            AlertDialog(
                onDismissRequest = { showAccounts = false },
                title = { Text("Connected AI accounts") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Google sign-in", color = Violet, fontWeight = FontWeight.Bold)
                        Text("Google OAuth Client ID is used for signing into NEXORA. It does not grant access to ChatGPT or Claude.", color = Muted, fontSize = 12.sp)
                        listOf("OpenAI / ChatGPT", "Anthropic / Claude", "Google / Gemini").forEach {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(it, Modifier.weight(1f))
                                Text("Not connected", color = Muted, fontSize = 11.sp)
                            }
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
