package com.orga.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orga.app.viewmodel.ChatViewModel
import java.util.Calendar

@Composable
fun DashboardScreen(
    viewModel: ChatViewModel,
    onMenu: () -> Unit,
    onNavigate: (OrgaScreen) -> Unit,
    onPrompt: (String) -> Unit
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val projectTreeUri by viewModel.projectTreeUri.collectAsStateWithLifecycle()
    var showImageDialog by remember { mutableStateOf(false) }

    if (showImageDialog) {
        var imagePrompt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImageDialog = false },
            title = { Text("Générer une image") },
            text = {
                Column {
                    Text("Service gratuit Pollinations (sans clé). La génération peut prendre quelques secondes.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = imagePrompt,
                        onValueChange = { imagePrompt = it },
                        label = { Text("Décris l'image…") },
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.generateImage(imagePrompt)
                        showImageDialog = false
                    },
                    enabled = imagePrompt.isNotBlank()
                ) { Text("Générer") }
            },
            dismissButton = {
                TextButton(onClick = { showImageDialog = false }) { Text("Annuler") }
            }
        )
    }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = if (hour < 12) "Bonjour" else if (hour < 18) "Bon après-midi" else "Bonsoir"

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(title = "Tableau de bord", onMenu = onMenu)
        LazyColumn(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("$greeting 👋", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Ton assistant personnel Jarvis est prêt.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                SectionCard("État") {
                    StatusLine("🤖 Fournisseur", "${viewModel.provider.label} · ${viewModel.modelName}")
                    StatusLine("💬 Discussions", conversations.size.toString())
                    StatusLine("📝 Notes", notes.size.toString())
                    StatusLine("🧠 Mémoires", memories.size.toString())
                    StatusLine("🎤 Voix", viewModel.voiceLang)
                    if (projectTreeUri.isNotBlank()) {
                        StatusLine("📁 Projet", "dossier connecté")
                    }
                }
            }
            item {
                Text("Outils", style = MaterialTheme.typography.titleMedium)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolCard(
                        modifier = Modifier.weight(1f),
                        icon = "🎤",
                        title = "Assistant vocal",
                        subtitle = "Parle, écoute les réponses"
                    ) { onNavigate(OrgaScreen.Voice) }
                    ToolCard(
                        modifier = Modifier.weight(1f),
                        icon = "🖼️",
                        title = "Image IA",
                        subtitle = "Décris, je dessine"
                    ) { showImageDialog = true }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolCard(
                        modifier = Modifier.weight(1f),
                        icon = "📝",
                        title = "Notes",
                        subtitle = "Créer, retrouver, discuter"
                    ) { onNavigate(OrgaScreen.Notes) }
                    ToolCard(
                        modifier = Modifier.weight(1f),
                        icon = "📁",
                        title = "Fichiers projet",
                        subtitle = "Lire et modifier tes fichiers"
                    ) { onNavigate(OrgaScreen.Files) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToggleCard(
                        modifier = Modifier.weight(1f),
                        icon = "🌐",
                        title = "Recherche web",
                        subtitle = "Infos actuelles avec sources",
                        checked = viewModel.webEnabled,
                        onCheckedChange = { viewModel.updateWebEnabled(it) }
                    )
                    ToggleCard(
                        modifier = Modifier.weight(1f),
                        icon = "🤖",
                        title = "Mode Agent",
                        subtitle = "Outils, calculs, PC Linux…",
                        checked = viewModel.agentEnabled,
                        onCheckedChange = { viewModel.updateAgentEnabled(it) }
                    )
                }
            }
            item {
                ToolCard(
                    modifier = Modifier.fillMaxWidth(),
                    icon = "🧩",
                    title = "Modèles d'applications",
                    subtitle = "Bibliothèque locale téléchargeable : Android, web, Python…"
                ) { onNavigate(OrgaScreen.Templates) }
            }
            item {
                ToolCard(
                    modifier = Modifier.fillMaxWidth(),
                    icon = "🖥️",
                    title = "Pont Linux",
                    subtitle = if (viewModel.linuxUrl.isBlank()) "Connecte Orga à ton PC Linux" else "PC : ${viewModel.linuxUrl}"
                ) { onNavigate(OrgaScreen.Settings) }
            }
            item {
                Text("Que puis-je faire pour toi ?", style = MaterialTheme.typography.titleMedium)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Que sais-tu faire ? Explique tes outils.",
                        "Cherche sur le web : les avancées récentes en IA",
                        "Crée une note avec un résumé de mes idées de projet",
                        "Calcule : racine carrée de (144 + 81) puis * 3"
                    ).forEach { prompt ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onPrompt(prompt) }
                        ) {
                            Text(prompt, modifier = Modifier.padding(14.dp))
                        }
                    }
                }
            }
            if (isLoading) {
                item {
                    Text(
                        "⏳ Une génération est en cours dans la discussion…",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ToolCard(
    modifier: Modifier = Modifier,
    icon: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(modifier = modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(icon, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToggleCard(
    modifier: Modifier = Modifier,
    icon: String,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(icon, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
