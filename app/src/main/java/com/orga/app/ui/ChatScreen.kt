package com.orga.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orga.app.data.KIND_CHAT
import com.orga.app.data.KIND_ERROR
import com.orga.app.data.KIND_TOOL
import com.orga.app.data.Message
import com.orga.app.viewmodel.ChatViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onMenu: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVoice: () -> Unit
) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val statusText by viewModel.statusText.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val webEnabled = viewModel.webEnabled
    val agentEnabled = viewModel.agentEnabled

    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val startVoice = rememberVoiceStarter(viewModel)

    fun sendCurrent() {
        if (!isLoading && input.isNotBlank()) {
            val text = input
            input = ""
            viewModel.sendMessage(text)
        }
    }

    fun shareChat() {
        if (messages.isEmpty()) return
        val visible = messages.filter { it.kind == KIND_CHAT }
        val body = visible.joinToString("\n\n") {
            "${if (it.isUser) "Vous" else "Orga"} : ${it.content}"
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Orga — discussion")
            putExtra(Intent.EXTRA_TEXT, "Orga — discussion\n\n$body")
        }
        context.startActivity(Intent.createChooser(sendIntent, "Partager la discussion"))
    }

    LaunchedEffect(viewModel.draftInput) {
        if (viewModel.draftInput.isNotEmpty()) {
            input = viewModel.draftInput
            viewModel.clearDraft()
        }
    }

    // Read the newest assistant reply aloud when that setting is on.
    var lastSpokenId by remember { mutableStateOf(-1L) }
    var voiceInitDone by remember { mutableStateOf(false) }
    LaunchedEffect(messages) {
        val last = messages.lastOrNull { !it.isUser && it.kind == KIND_CHAT }
        if (last != null) {
            if (!voiceInitDone) {
                lastSpokenId = last.id
                voiceInitDone = true
            } else if (last.id != lastSpokenId) {
                lastSpokenId = last.id
                if (viewModel.readAloud) viewModel.speakText(last.content, thenListen = true)
            }
        }
    }

    val showStreamingBubble = streamingText.isNotBlank()
    LaunchedEffect(messages.size, isLoading, showStreamingBubble) {
        val extra = if (isLoading || showStreamingBubble) 1 else 0
        // +1 for the empty-state item when there are no messages at all.
        val base = if (messages.isEmpty() && !isLoading) 1 else messages.size
        val count = base + extra
        if (count > 0) {
            runCatching { listState.animateScrollToItem(count - 1) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(
            title = "Orga",
            subtitle = "${viewModel.provider.label} · ${viewModel.modelName}",
            onMenu = onMenu,
            actions = {
                TextButton(
                    onClick = { viewModel.summarizeConversation() },
                    enabled = messages.any { it.kind == KIND_CHAT } && !isLoading,
                    modifier = Modifier.semantics { contentDescription = "Résumer et mémoriser la discussion" }
                ) { Text("🧠") }
                if (messages.isNotEmpty()) {
                    TextButton(onClick = { shareChat() }) { Text("Partager") }
                }
                TextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.semantics { contentDescription = "Réglages" }
                ) { Text("⚙") }
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        ) {
            if (messages.isEmpty() && !isLoading) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🤖 Orga", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.padding(vertical = 6.dp))
                        Text(
                            "Ton assistant personnel. Écris, parle (🎤), ou active le mode Agent pour des tâches avec outils.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.padding(vertical = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Que sais-tu faire ?",
                                "Explique-moi quelque chose simplement",
                                "Écris un petit texte inspirant"
                            ).forEach { suggestion ->
                                ElevatedFilterChip(
                                    selected = false,
                                    onClick = { input = suggestion },
                                    label = { Text(suggestion) }
                                )
                            }
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { message ->
                MessageBubble(message, onListen = if (!message.isUser && message.kind == KIND_CHAT) {
                    { viewModel.speakText(message.content) }
                } else null)
            }
            if (showStreamingBubble) {
                item {
                    StreamingBubble(streamingText)
                }
            } else if (isLoading) {
                item {
                    Text(
                        statusText ?: "Orga réfléchit…",
                        modifier = Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (voiceStatus != null) {
            Text(
                voiceStatus ?: "",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        FlowRow(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ElevatedFilterChip(
                selected = webEnabled,
                onClick = { viewModel.updateWebEnabled(!webEnabled) },
                label = { Text("🌐 Web") }
            )
            ElevatedFilterChip(
                selected = agentEnabled,
                onClick = { viewModel.updateAgentEnabled(!agentEnabled) },
                label = { Text("🤖 Agent") }
            )
            ElevatedFilterChip(
                selected = false,
                onClick = onOpenVoice,
                label = { Text("🎤 Vocal") }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    if (isListening) viewModel.stopListening() else startVoice(false)
                },
                modifier = Modifier.semantics { contentDescription = "Entrée vocale" }
            ) {
                Text(if (isListening) "⏹" else "🎤", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(if (isListening) "Écoute en cours…" else "Écris un message…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { sendCurrent() })
            )
            Spacer(Modifier.width(8.dp))
            if (isLoading) {
                Button(
                    onClick = { viewModel.stopGeneration() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) { Text("Arrêter") }
            } else {
                Button(
                    onClick = { sendCurrent() },
                    enabled = input.isNotBlank()
                ) { Text("Envoyer") }
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 0.dp),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = text + " ▍",
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun MessageBubble(message: Message, onListen: (() -> Unit)?) {
    val isTool = message.kind == KIND_TOOL
    val isError = message.kind == KIND_ERROR
    val color = when {
        message.isUser -> MaterialTheme.colorScheme.primaryContainer
        isError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val shape = if (message.isUser) RoundedCornerShape(16.dp, 16.dp, 0.dp, 16.dp)
        else RoundedCornerShape(16.dp, 16.dp, 16.dp, 0.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = if (isTool) 24.dp else 0.dp),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(color = color, shape = shape, modifier = Modifier.widthIn(max = 320.dp)) {
            Column {
                val imagePath = message.imagePath
                if (imagePath != null) {
                    val bitmap = remember(imagePath) {
                        runCatching { BitmapFactory.decodeFile(File(imagePath).absolutePath) }.getOrNull()
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Image générée",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .padding(6.dp)
                        )
                    }
                }
                SelectionContainer {
                    Text(
                        text = message.content,
                        modifier = Modifier.padding(12.dp),
                        style = if (isTool) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatTimeOnly(message.timestamp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onListen != null) {
                TextButton(onClick = onListen) {
                    Text("🔊 Écouter", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun formatTimeOnly(timestamp: Long): String =
    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
