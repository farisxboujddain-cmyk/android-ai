package com.orga.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orga.app.files.ProjectEntry
import com.orga.app.files.ProjectFiles
import com.orga.app.viewmodel.ChatViewModel

@Composable
fun FilesScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onAnalyzeInChat: () -> Unit
) {
    val entries by viewModel.projectEntries.collectAsStateWithLifecycle()
    val folderName by viewModel.projectFolderName.collectAsStateWithLifecycle()
    val treeUri by viewModel.projectTreeUri.collectAsStateWithLifecycle()
    val selectedName by viewModel.selectedFileName.collectAsStateWithLifecycle()
    val selectedContent by viewModel.selectedFileContent.collectAsStateWithLifecycle()
    val selectedEditable by viewModel.selectedFileEditable.collectAsStateWithLifecycle()
    val fileStatus by viewModel.fileStatus.collectAsStateWithLifecycle()

    var githubUrl by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var unsupportedEntry by remember { mutableStateOf<ProjectEntry?>(null) }
    var editText by remember(selectedName, selectedContent) {
        mutableStateOf(selectedContent ?: "")
    }

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.setProjectTree(uri)
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Créer un fichier") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom (ex. idee.txt)") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Contenu") },
                        maxLines = 8
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.createProjectFile(name, content); showCreateDialog = false },
                    enabled = name.isNotBlank()
                ) { Text("Créer") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Annuler") } }
        )
    }

    unsupportedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { unsupportedEntry = null },
            title = { Text("Fichier non texte") },
            text = {
                Text(
                    "« ${entry.name} » n'est pas un fichier texte lisible ici (PDF/images : extraction de texte non disponible dans cette version, sans OCR). Choisis un fichier texte ou code."
                )
            },
            confirmButton = { TextButton(onClick = { unsupportedEntry = null }) { Text("Compris") } }
        )
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Enregistrer les modifications ?") },
            text = { Text("Le fichier « $selectedName » sera écrasé sur l'appareil.") },
            confirmButton = {
                TextButton(onClick = { viewModel.saveSelectedFile(editText); confirmSave = false }) {
                    Text("Enregistrer")
                }
            },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text("Annuler") } }
        )
    }

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(title = "Fichiers projet", onBack = onBack)
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard("Dossier projet (SAF)") {
                Text(
                    "Autorise l'accès à UN dossier de ton choix (lecture/écriture dans ce dossier seulement). Aucune permission de stockage globale n'est demandée.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text("Dossier actuel : ${folderName ?: "(aucun)"}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { folderLauncher.launch(null) }) {
                        Text(if (treeUri.isBlank()) "Choisir un dossier" else "Changer de dossier")
                    }
                    if (treeUri.isNotBlank()) {
                        TextButton(onClick = { viewModel.goParentFolder() }) { Text("⬆ Parent") }
                        TextButton(onClick = { viewModel.forgetProjectFolder() }) { Text("Oublier") }
                    }
                }
            }

            SectionCard("Fichier GitHub") {
                OutlinedTextField(
                    value = githubUrl,
                    onValueChange = { githubUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Lien github.com/…/blob/…") },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.openGitHubFile(githubUrl) },
                    enabled = githubUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Ouvrir le fichier") }
            }

            if (!fileStatus.isNullOrBlank()) {
                Text(fileStatus ?: "", color = MaterialTheme.colorScheme.primary)
            }

            Text("Contenu du dossier", style = MaterialTheme.typography.titleMedium)
            if (treeUri.isBlank()) {
                Text(
                    "Choisis un dossier ci-dessus pour parcourir tes fichiers texte et code.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (entries.isEmpty()) {
                Text("Dossier vide.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    entries.forEach { entry ->
                        Card(
                            Modifier.fillMaxWidth().clickable {
                                if (entry.isDirectory || ProjectFiles.isTextEntry(entry.name, entry.mimeType)) {
                                    viewModel.openProjectEntry(entry)
                                } else {
                                    unsupportedEntry = entry
                                }
                            }
                        ) {
                            Row(Modifier.padding(12.dp)) {
                                Text(
                                    (if (entry.isDirectory) "📁 " else "📄 ") + entry.name,
                                    modifier = Modifier.weight(1f)
                                )
                                if (entry.size >= 0 && !entry.isDirectory) {
                                    Text("${entry.size / 1024} Ko", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = { showCreateDialog = true }) { Text("＋ Créer un fichier ici") }
            }

            val name = selectedName
            val content = selectedContent
            if (name != null && content != null) {
                SectionCard("Fichier : $name") {
                    Text(
                        if (selectedEditable) "Modifiable (enregistré sur l'appareil après confirmation)." else "Lecture seule.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    if (selectedEditable) {
                        OutlinedTextField(
                            value = editText,
                            onValueChange = { editText = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                            maxLines = 20
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { confirmSave = true }) { Text("Enregistrer") }
                            Button(onClick = {
                                viewModel.sendMessage(
                                    "Analyse ce fichier de mon projet et explique-moi ce qu'il fait, ses points importants et les améliorations possibles :\n\nFichier : $name\n```\n$editText\n```"
                                )
                                onAnalyzeInChat()
                            }) { Text("Analyser avec Orga") }
                        }
                    } else {
                        Text(content.take(8000), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            viewModel.analyzeSelectedFile()
                            onAnalyzeInChat()
                        }) { Text("Analyser avec Orga") }
                    }
                    TextButton(onClick = { viewModel.clearSelectedFile() }) { Text("Fermer le fichier") }
                }
            }
        }
    }
}
