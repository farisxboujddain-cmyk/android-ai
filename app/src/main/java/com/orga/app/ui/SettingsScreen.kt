package com.orga.app.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.orga.app.data.KIND_CHAT
import com.orga.app.network.AiProvider
import com.orga.app.viewmodel.ChatViewModel
import com.orga.app.voice.VoiceInput

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var confirmClearMemories by remember { mutableStateOf(false) }

    var keyText by remember(viewModel.provider.id, viewModel.apiKey) { mutableStateOf(viewModel.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var modelText by remember(viewModel.provider.id) { mutableStateOf(viewModel.modelName) }
    var baseUrlText by remember { mutableStateOf(viewModel.baseUrlOverride) }
    var systemText by remember { mutableStateOf(viewModel.systemPrompt) }
    var linuxUrlText by remember { mutableStateOf(viewModel.linuxUrl) }
    var linuxTokenText by remember(viewModel.linuxToken) { mutableStateOf(viewModel.linuxToken) }
    var showLinuxToken by remember { mutableStateOf(false) }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Effacer cette discussion ?") },
            text = { Text("Les messages de la discussion actuelle seront supprimés (les autres discussions sont conservées).") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearChat(); confirmClear = false; onBack() }) { Text("Effacer") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annuler") } }
        )
    }
    if (confirmClearMemories) {
        AlertDialog(
            onDismissRequest = { confirmClearMemories = false },
            title = { Text("Tout oublier ?") },
            text = { Text("Toutes les mémoires enregistrées seront supprimées.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearMemories(); confirmClearMemories = false }) { Text("Tout effacer") }
            },
            dismissButton = { TextButton(onClick = { confirmClearMemories = false }) { Text("Annuler") } }
        )
    }

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(title = "Réglages", onBack = onBack)
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard("Apparence") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "Système", "light" to "Clair", "dark" to "Sombre").forEach { (mode, label) ->
                        ElevatedFilterChip(
                            selected = viewModel.themeMode == mode,
                            onClick = { viewModel.updateThemeMode(mode) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            SectionCard("Fournisseur IA") {
                AiProvider.entries.forEach { provider ->
                    Row(
                        Modifier.fillMaxWidth().clickable { viewModel.updateProvider(provider) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = viewModel.provider == provider,
                            onClick = { viewModel.updateProvider(provider) }
                        )
                        Column {
                            Text(provider.label)
                            Text(provider.note, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (viewModel.provider.requiresKey) {
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Clé API ${viewModel.provider.label} (stockée chiffrée)") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showKey = !showKey }) {
                                Text(if (showKey) "Masquer" else "Afficher")
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = { viewModel.saveKey(keyText) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Enregistrer la clé")
                    }
                    Text(
                        "La clé est chiffrée (Android Keystore) et n'est envoyée qu'au fournisseur choisi. Jamais dans le code, jamais en clair.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text("Aucune clé requise pour ${viewModel.provider.label}.")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = modelText,
                    onValueChange = { modelText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Modèle") },
                    supportingText = { Text("Défaut ${viewModel.provider.label} : ${viewModel.provider.defaultModel}") },
                    singleLine = true
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { viewModel.saveModel(modelText) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Enregistrer le modèle")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrlText,
                    onValueChange = { baseUrlText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("URL de base (avancé, optionnel)") },
                    supportingText = { Text("Vide = défaut ${viewModel.provider.defaultBaseUrl}") },
                    singleLine = true
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { viewModel.saveBaseUrl(baseUrlText) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Enregistrer l'URL")
                }
            }

            SectionCard("Instruction système") {
                OutlinedTextField(
                    value = systemText,
                    onValueChange = { systemText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Instruction système (optionnel)") },
                    maxLines = 4
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { viewModel.saveSystemPrompt(systemText) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Enregistrer")
                }
            }

            SectionCard("Capacités") {
                ToggleRow(
                    label = "🌐 Recherche web automatique",
                    description = "Cherche des sources actuelles (DuckDuckGo/Wikipédia, gratuit) et les cite dans les réponses.",
                    checked = viewModel.webEnabled,
                    onCheckedChange = { viewModel.updateWebEnabled(it) }
                )
                ToggleRow(
                    label = "🤖 Mode Agent",
                    description = "Laisse Orga utiliser ses outils (web, calcul, notes, fichiers, PC Linux) avec confirmation pour les actions sensibles.",
                    checked = viewModel.agentEnabled,
                    onCheckedChange = { viewModel.updateAgentEnabled(it) }
                )
            }

            SectionCard("Voix") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceInput.LANGUAGES.forEach { (code, label) ->
                        ElevatedFilterChip(
                            selected = viewModel.voiceLang == code,
                            onClick = { viewModel.updateVoiceLang(code) },
                            label = { Text(label) }
                        )
                    }
                }
                ToggleRow(
                    label = "Lire les réponses à voix haute",
                    checked = viewModel.readAloud,
                    onCheckedChange = { viewModel.updateReadAloud(it) }
                )
                ToggleRow(
                    label = "Mode mains-libres",
                    description = "Après la lecture d'une réponse, l'écoute redémarre automatiquement.",
                    checked = viewModel.handsFree,
                    onCheckedChange = { viewModel.updateHandsFree(it) }
                )
            }

            SectionCard("Pont Linux (ton PC)") {
                Text(
                    "Lance le compagnon sur ton PC : companion/orga_bridge.py (jeton requis). L'URL est celle de ton réseau local ou Tailscale — n'expose jamais le pont directement sur Internet. Chaque commande Linux demande ta confirmation ici.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = linuxUrlText,
                    onValueChange = { linuxUrlText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("URL du pont (ex. http://192.168.1.20:8765)") },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = linuxTokenText,
                    onValueChange = { linuxTokenText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Jeton du pont (chiffré)") },
                    singleLine = true,
                    visualTransformation = if (showLinuxToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showLinuxToken = !showLinuxToken }) {
                            Text(if (showLinuxToken) "Masquer" else "Afficher")
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { viewModel.saveLinux(linuxUrlText, linuxTokenText) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Enregistrer le pont")
                }
                Text(
                    if (viewModel.linuxUrl.isBlank()) "État : non configuré." else "État : configuré (${viewModel.linuxUrl}).",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            SectionCard("Données") {
                Button(
                    onClick = {
                        val visible = viewModel.messages.value.filter { it.kind == KIND_CHAT }
                        if (visible.isNotEmpty()) {
                            val body = visible.joinToString("\n\n") {
                                "${if (it.isUser) "Vous" else "Orga"} : ${it.content}"
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Orga — discussion")
                                putExtra(Intent.EXTRA_TEXT, "Orga — discussion\n\n$body")
                            }
                            context.startActivity(Intent.createChooser(intent, "Partager la discussion"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Partager / exporter la discussion") }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Effacer cette discussion")
                }
                TextButton(onClick = { confirmClearMemories = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Effacer toutes les mémoires")
                }
            }

            Text(
                "Orga · AXIOMTECH — aucune clé n'est intégrée au code. Services gratuits : Groq (limité), modèles :free OpenRouter, DuckDuckGo, Wikipédia, Pollinations.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
