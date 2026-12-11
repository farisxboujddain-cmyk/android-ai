package com.orga.app.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.orga.app.data.MemoryFact
import com.orga.app.data.Note
import com.orga.app.viewmodel.ChatViewModel

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onDiscuss: (String) -> Unit
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) } // 0 notes, 1 mémoire
    var search by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var creatingNote by remember { mutableStateOf(false) }
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    var memoryToDelete by remember { mutableStateOf<MemoryFact?>(null) }
    var confirmClearMemories by remember { mutableStateOf(false) }

    if (creatingNote || editingNote != null) {
        NoteEditorDialog(
            initial = editingNote,
            onDismiss = { creatingNote = false; editingNote = null },
            onSave = { title, body ->
                viewModel.saveNote(editingNote?.id, title, body)
                creatingNote = false
                editingNote = null
            }
        )
    }

    noteToDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            title = { Text("Supprimer la note ?") },
            text = { Text("« ${note.title} » sera définitivement supprimée.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteNote(note.id); noteToDelete = null }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { noteToDelete = null }) { Text("Annuler") } }
        )
    }

    memoryToDelete?.let { fact ->
        AlertDialog(
            onDismissRequest = { memoryToDelete = null },
            title = { Text("Oublier ce fait ?") },
            text = { Text(fact.text) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteMemory(fact.id); memoryToDelete = null }) { Text("Oublier") }
            },
            dismissButton = { TextButton(onClick = { memoryToDelete = null }) { Text("Annuler") } }
        )
    }

    if (confirmClearMemories) {
        AlertDialog(
            onDismissRequest = { confirmClearMemories = false },
            title = { Text("Tout oublier ?") },
            text = { Text("Toutes les mémoires seront supprimées.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearMemories(); confirmClearMemories = false }) { Text("Tout effacer") }
            },
            dismissButton = { TextButton(onClick = { confirmClearMemories = false }) { Text("Annuler") } }
        )
    }

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(title = "Notes & mémoire", onBack = onBack)
        FlowRow(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ElevatedFilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("📝 Notes (${notes.size})") })
            ElevatedFilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("🧠 Mémoire (${memories.size})") })
        }

        if (tab == 0) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Rechercher une note…") },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { creatingNote = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("＋ Nouvelle note")
                }
            }
            val filtered = notes.filter {
                search.isBlank() || it.title.contains(search, true) || it.body.contains(search, true)
            }
            if (filtered.isEmpty()) {
                Text(
                    if (notes.isEmpty()) "Aucune note pour le moment. Crée-en une !" else "Aucun résultat.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { note ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(note.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                note.body.take(300),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(formatDateTime(note.updatedAt), style = MaterialTheme.typography.labelSmall)
                            Row {
                                TextButton(onClick = { editingNote = note }) { Text("Modifier") }
                                TextButton(onClick = {
                                    onDiscuss("Travaille sur cette note de mon projet :\n\n${note.title}\n${note.body}")
                                }) { Text("Discuter") }
                                TextButton(onClick = { noteToDelete = note }) { Text("Supprimer") }
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp)) {
                var newFact by remember { mutableStateOf("") }
                Text(
                    "Faits que je retiens (« souviens-toi que… » dans la discussion, ou ajoute-les ici). Les mots de passe et clés API ne sont jamais mémorisés.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newFact,
                    onValueChange = { newFact = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nouveau fait à retenir…") },
                    maxLines = 2
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.addMemory(newFact); newFact = "" },
                        enabled = newFact.isNotBlank()
                    ) { Text("Mémoriser") }
                    if (memories.isNotEmpty()) {
                        TextButton(onClick = { confirmClearMemories = true }) { Text("Tout oublier") }
                    }
                }
            }
            if (memories.isEmpty()) {
                Text(
                    "Aucune mémoire. Dis-moi « souviens-toi que… » ou résume une discussion (🧠) pour que je retienne l'essentiel.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(memories, key = { it.id }) { fact ->
                    Card(Modifier.fillMaxWidth().clickable { memoryToDelete = fact }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(fact.text)
                            Text(
                                formatDateTime(fact.createdAt) + " — touche pour oublier",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    initial: Note?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title ?: "") }
    var body by remember(initial?.id) { mutableStateOf(initial?.body ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nouvelle note" else "Modifier la note") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre") },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Contenu") },
                    maxLines = 8
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, body) }, enabled = body.isNotBlank() || title.isNotBlank()) {
                Text("Enregistrer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
