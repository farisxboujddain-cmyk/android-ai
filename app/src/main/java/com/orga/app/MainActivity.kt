package com.orga.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orga.app.data.Message
import com.orga.app.viewmodel.ChatViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding(),
                    color = MaterialTheme.colorScheme.background
                ) { ChatScreen() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(viewModel: ChatViewModel = viewModel()) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    fun sendCurrent() {
        if (!isLoading && input.isNotBlank()) {
            val text = input
            input = ""
            viewModel.sendMessage(text)
        }
    }

    fun shareChat() {
        if (messages.isEmpty()) return
        val body = messages.joinToString("\n\n") {
            "${if (it.isUser) "Vous" else "Orga"} : ${it.content}"
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Orga — discussion")
            putExtra(Intent.EXTRA_TEXT, "Orga — discussion\n\n$body")
        }
        context.startActivity(Intent.createChooser(sendIntent, "Partager la discussion"))
    }

    LaunchedEffect(messages.size, isLoading) {
        val count = messages.size + if (isLoading) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    if (showSettings) {
        var keyText by remember { mutableStateOf(viewModel.apiKey) }
        var showKey by remember { mutableStateOf(false) }
        var modelText by remember { mutableStateOf(viewModel.modelName) }
        var systemText by remember { mutableStateOf(viewModel.systemPrompt) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Réglages") },
            text = {
                Column {
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("Clé API Groq (gsk_...)") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None
                            else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showKey = !showKey }) {
                                Text(if (showKey) "Masquer" else "Afficher")
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = modelText,
                        onValueChange = { modelText = it },
                        label = { Text("Modèle Groq") },
                        supportingText = { Text("Ex. llama-3.1-8b-instant") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = systemText,
                        onValueChange = { systemText = it },
                        label = { Text("Instruction système (optionnel)") },
                        supportingText = { Text("Vide = aucune instruction. Ex. Réponds brièvement.") },
                        maxLines = 3
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.clearChat(); showSettings = false }) {
                        Text("Effacer la discussion")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveKey(keyText)
                    viewModel.saveModel(modelText)
                    viewModel.saveSystemPrompt(systemText)
                    showSettings = false
                }) {
                    Text("Enregistrer")
                }
            },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Annuler") } }
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Orga") },
            actions = {
                if (messages.isNotEmpty()) {
                    TextButton(onClick = { shareChat() }) { Text("Partager") }
                }
                TextButton(
                    onClick = { showSettings = true },
                    modifier = Modifier.semantics { contentDescription = "Réglages" }
                ) { Text("⚙") }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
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
                        Text("Orga", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Votre assistant IA AXIOMTECH. Ajoutez votre clé Groq via ⚙, puis écrivez votre premier message.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { MessageBubble(it) }
            if (isLoading) {
                item {
                    Text(
                        "Orga réfléchit…",
                        modifier = Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Écris un message…") },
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
fun MessageBubble(message: Message) {
    val color = if (message.isUser) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val shape = if (message.isUser) RoundedCornerShape(16.dp, 16.dp, 0.dp, 16.dp)
    else RoundedCornerShape(16.dp, 16.dp, 16.dp, 0.dp)
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(color = color, shape = shape, modifier = Modifier.widthIn(max = 300.dp)) {
            SelectionContainer {
                Text(
                    text = message.content,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        Text(
            text = remember(message.timestamp) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
            },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}