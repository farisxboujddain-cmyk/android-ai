package com.orga.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orga.app.templates.AppTemplate
import com.orga.app.templates.TemplateLibrary
import com.orga.app.templates.TemplateSection
import com.orga.app.viewmodel.ChatViewModel

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit
) {
    val templateStatus by viewModel.templateStatus.collectAsStateWithLifecycle()
    val exportingId by viewModel.exportingTemplateId.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var selectedSectionId by remember { mutableStateOf<String?>(null) }
    var selectedTemplate by remember { mutableStateOf<AppTemplate?>(null) }

    val filtered = remember(query, selectedSectionId) {
        TemplateLibrary.search(query, selectedSectionId)
    }
    val grouped = query.isBlank() && selectedSectionId == null

    selectedTemplate?.let { template ->
        TemplateDetailDialog(
            template = template,
            viewModel = viewModel,
            onDismiss = { selectedTemplate = null }
        )
    }

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(title = "Modèles d'applications", subtitle = "Locaux · gratuits · sur ton appareil", onBack = onBack)

        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("🔍 Rechercher un modèle…") },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElevatedFilterChip(
                    selected = selectedSectionId == null,
                    onClick = { selectedSectionId = null },
                    label = { Text("Tous (${TemplateLibrary.templates.size})") }
                )
                TemplateLibrary.sections.forEach { section ->
                    val count = TemplateLibrary.templates.count { it.sectionId == section.id }
                    ElevatedFilterChip(
                        selected = selectedSectionId == section.id,
                        onClick = { selectedSectionId = if (selectedSectionId == section.id) null else section.id },
                        label = { Text("${section.icon} ${section.label} ($count)") }
                    )
                }
            }
        }

        if (!templateStatus.isNullOrBlank()) {
            Card(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(templateStatus ?: "", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { viewModel.clearTemplateStatus() }) { Text("✕") }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (filtered.isEmpty()) {
            Text(
                "Aucun modèle trouvé pour cette recherche.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (grouped) {
                TemplateLibrary.sections.forEach { section ->
                    val sectionTemplates = filtered.filter { it.sectionId == section.id }
                    if (sectionTemplates.isNotEmpty()) {
                        item(key = "header-${section.id}") {
                            SectionHeader(section)
                        }
                        items(sectionTemplates, key = { it.id }) { template ->
                            TemplateCard(
                                template = template,
                                exporting = exportingId == template.id,
                                onView = { selectedTemplate = template },
                                onDownloadZip = { viewModel.downloadTemplateZip(template) },
                                onCreateInProject = { viewModel.createTemplateInProject(template) }
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { template ->
                    TemplateCard(
                        template = template,
                        exporting = exportingId == template.id,
                        onView = { selectedTemplate = template },
                        onDownloadZip = { viewModel.downloadTemplateZip(template) },
                        onCreateInProject = { viewModel.createTemplateInProject(template) }
                    )
                }
            }
            item {
                Text(
                    "Tous les modèles sont générés localement sur l'appareil (aucun téléchargement réseau) : en .zip dans Téléchargements/OrgaTemplates, ou en fichiers dans ton dossier projet 📁.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(section: TemplateSection) {
    Column(Modifier.padding(top = 10.dp, bottom = 2.dp)) {
        Text("${section.icon} ${section.label}", style = MaterialTheme.typography.titleMedium)
        Text(
            section.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateCard(
    template: AppTemplate,
    exporting: Boolean,
    onView: () -> Unit,
    onDownloadZip: () -> Unit,
    onCreateInProject: () -> Unit
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onView)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(template.icon, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Column(Modifier.weight(1f)) {
                    Text(template.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        template.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "📁 ${template.fileCount} fichiers · ${formatBytes(template.totalBytes)}",
                style = MaterialTheme.typography.labelMedium
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                template.tags.forEach { tag ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            tag,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (exporting) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onView) { Text("👁 Voir") }
                Button(onClick = onDownloadZip, enabled = !exporting) { Text("⬇ ZIP") }
                TextButton(onClick = onCreateInProject, enabled = !exporting) { Text("📁 Projet") }
            }
        }
    }
}

@Composable
private fun TemplateDetailDialog(
    template: AppTemplate,
    viewModel: ChatViewModel,
    onDismiss: () -> Unit
) {
    var selectedPath by remember(template.id) { mutableStateOf(template.files.firstOrNull()?.path ?: "") }
    var copied by remember(selectedPath) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val selectedFile = template.files.firstOrNull { it.path == selectedPath } ?: template.files.firstOrNull()
    val status by viewModel.templateStatus.collectAsStateWithLifecycle()
    val exportingId by viewModel.exportingTemplateId.collectAsStateWithLifecycle()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${template.icon} ${template.title}") },
        text = {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth()
            ) {
                Text(template.description)
                Spacer(Modifier.height(4.dp))
                Text(
                    "📁 ${template.fileCount} fichiers · ${formatBytes(template.totalBytes)} · ${template.tags.joinToString(", ")}",
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(Modifier.height(10.dp))
                Text("Fichiers", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                @OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    template.files.forEach { file ->
                        ElevatedFilterChip(
                            selected = selectedFile?.path == file.path,
                            onClick = { selectedPath = file.path },
                            label = { Text(file.path.substringAfterLast('/')) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (selectedFile != null) {
                    Text(selectedFile.path, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            selectedFile.content,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .heightIn(min = 120.dp, max = 300.dp)
                                .verticalScroll(remember(selectedPath) { ScrollState(0) })
                                .padding(10.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            clipboard.setText(AnnotatedString(selectedFile.content))
                            copied = true
                        }) { Text(if (copied) "Copié ✓" else "Copier le fichier") }
                    }
                }
                if (exportingId == template.id) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (!status.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(status ?: "", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "⬇ ZIP = téléchargé dans Téléchargements/OrgaTemplates. 📁 Projet = créé dans ton dossier projet (écran Fichiers).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.downloadTemplateZip(template) }) { Text("⬇ ZIP") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { viewModel.createTemplateInProject(template) }) { Text("📁 Projet") }
                TextButton(onClick = onDismiss) { Text("Fermer") }
            }
        }
    )
}

private fun formatBytes(bytes: Int): String = when {
    bytes < 1024 -> "$bytes o"
    bytes < 1024 * 1024 -> "${bytes / 1024} Ko"
    else -> String.format(java.util.Locale.US, "%.1f Mo", bytes / (1024.0 * 1024.0))
}
