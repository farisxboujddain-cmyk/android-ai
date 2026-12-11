package com.orga.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orga.app.data.Conversation
import com.orga.app.ui.ChatScreen
import com.orga.app.ui.DashboardScreen
import com.orga.app.ui.FilesScreen
import com.orga.app.ui.NotesScreen
import com.orga.app.ui.OrgaScreen
import com.orga.app.ui.SettingsScreen
import com.orga.app.ui.TemplatesScreen
import com.orga.app.ui.VoiceScreen
import com.orga.app.ui.formatDateTime
import com.orga.app.viewmodel.ChatViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OrgaApp() }
    }
}

@Composable
fun OrgaApp(viewModel: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val dark = when (viewModel.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (viewModel.themeMode == "system" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        darkColorScheme()
    } else {
        lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize().systemBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            OrgaRoot(viewModel)
        }
    }
}

@Composable
private fun OrgaRoot(viewModel: ChatViewModel) {
    var screen by remember { mutableStateOf(OrgaScreen.Chat) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    var conversationToDelete by remember { mutableStateOf<Conversation?>(null) }

    fun openDrawer() {
        scope.launch { drawerState.open() }
    }
    fun closeDrawer() {
        scope.launch { drawerState.close() }
    }
    fun go(target: OrgaScreen) {
        screen = target
        closeDrawer()
    }

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.confirmPending(false) },
            title = { Text("Confirmer l'action") },
            text = {
                Column {
                    Text("Orga demande ton autorisation pour :")
                    Spacer(Modifier.height(8.dp))
                    Text(action.label, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Action sensible : rien n'est exécuté sans ton accord explicite.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmPending(true) }) { Text("Autoriser") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.confirmPending(false) }) { Text("Refuser") }
            }
        )
    }

    conversationToDelete?.let { conversation ->
        AlertDialog(
            onDismissRequest = { conversationToDelete = null },
            title = { Text("Supprimer la discussion ?") },
            text = { Text("« ${conversation.title} » et tous ses messages seront supprimés définitivement.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteConversation(conversation.id)
                    conversationToDelete = null
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { conversationToDelete = null }) { Text("Annuler") } }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text("🤖 Orga — Jarvis", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Assistant personnel AXIOMTECH",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    DrawerEntry("🏠 Tableau de bord", screen == OrgaScreen.Dashboard) { go(OrgaScreen.Dashboard) }
                    DrawerEntry("💬 Discussion", screen == OrgaScreen.Chat) { go(OrgaScreen.Chat) }
                    DrawerEntry("🎤 Assistant vocal", screen == OrgaScreen.Voice) { go(OrgaScreen.Voice) }
                    DrawerEntry("📝 Notes & mémoire", screen == OrgaScreen.Notes) { go(OrgaScreen.Notes) }
                    DrawerEntry("📁 Fichiers projet", screen == OrgaScreen.Files) { go(OrgaScreen.Files) }
                    DrawerEntry("🧩 Modèles", screen == OrgaScreen.Templates) { go(OrgaScreen.Templates) }
                    DrawerEntry("⚙ Réglages", screen == OrgaScreen.Settings) { go(OrgaScreen.Settings) }

                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        viewModel.newConversation()
                        go(OrgaScreen.Chat)
                    }) { Text("＋ Nouvelle discussion") }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Discussions", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    if (conversations.isEmpty()) {
                        Text(
                            "Aucune discussion.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    conversations.forEach { conversation ->
                        Row(Modifier.fillMaxWidth()) {
                            NavigationDrawerItem(
                                label = {
                                    Column {
                                        Text(
                                            conversation.title,
                                            maxLines = 1,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            formatDateTime(conversation.updatedAt),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                },
                                selected = conversation.id == activeConversationId,
                                onClick = {
                                    viewModel.selectConversation(conversation.id)
                                    go(OrgaScreen.Chat)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { conversationToDelete = conversation }) {
                                Text("🗑")
                            }
                        }
                    }
                }
            }
        }
    ) {
        when (screen) {
            OrgaScreen.Chat -> ChatScreen(
                viewModel = viewModel,
                onMenu = { openDrawer() },
                onOpenSettings = { screen = OrgaScreen.Settings },
                onOpenVoice = { screen = OrgaScreen.Voice }
            )
            OrgaScreen.Dashboard -> DashboardScreen(
                viewModel = viewModel,
                onMenu = { openDrawer() },
                onNavigate = { screen = it },
                onPrompt = { prompt ->
                    viewModel.setDraft(prompt)
                    screen = OrgaScreen.Chat
                }
            )
            OrgaScreen.Voice -> VoiceScreen(
                viewModel = viewModel,
                onBack = { screen = OrgaScreen.Dashboard },
                onGoChat = { screen = OrgaScreen.Chat }
            )
            OrgaScreen.Notes -> NotesScreen(
                viewModel = viewModel,
                onBack = { screen = OrgaScreen.Dashboard },
                onDiscuss = { prompt ->
                    viewModel.setDraft(prompt)
                    screen = OrgaScreen.Chat
                }
            )
            OrgaScreen.Files -> FilesScreen(
                viewModel = viewModel,
                onBack = { screen = OrgaScreen.Dashboard },
                onAnalyzeInChat = { screen = OrgaScreen.Chat }
            )
            OrgaScreen.Templates -> TemplatesScreen(
                viewModel = viewModel,
                onBack = { screen = OrgaScreen.Dashboard }
            )
            OrgaScreen.Settings -> SettingsScreen(
                viewModel = viewModel,
                onBack = { screen = OrgaScreen.Chat }
            )
        }
    }
}

@Composable
private fun DrawerEntry(label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(label = { Text(label) }, selected = selected, onClick = onClick)
}
