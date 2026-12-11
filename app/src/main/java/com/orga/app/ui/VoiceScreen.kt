package com.orga.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orga.app.viewmodel.ChatViewModel
import com.orga.app.voice.VoiceInput

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onGoChat: () -> Unit
) {
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val startVoice = rememberVoiceStarter(viewModel)

    val sample = when (viewModel.voiceLang.substringBefore('-')) {
        "en" -> "Hello, I am Orga, your personal AI assistant."
        "ar" -> "مرحباً، أنا أورغا، مساعدك الذكي الشخصي."
        else -> "Bonjour, je suis Orga, ton assistant IA personnel."
    }

    Column(Modifier.fillMaxSize()) {
        OrgaTopBar(title = "Assistant vocal", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isListening) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .size(170.dp)
                    .clickable {
                        if (isListening) viewModel.stopListening() else startVoice(true)
                    }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Text(if (isListening) "⏹" else "🎤", style = MaterialTheme.typography.displayLarge)
                    Text(
                        when {
                            isListening -> "Écoute…"
                            isSpeaking -> "Je parle…"
                            else -> "Touche pour parler"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (!voiceStatus.isNullOrBlank()) {
                Text(
                    voiceStatus ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!viewModel.voiceAvailable) {
                Text(
                    "⚠️ Reconnaissance vocale indisponible sur cet appareil (aucun moteur vocal installé). La synthèse vocale reste utilisable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Text("Langue", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceInput.LANGUAGES.forEach { (code, label) ->
                    ElevatedFilterChip(
                        selected = viewModel.voiceLang == code,
                        onClick = { viewModel.updateVoiceLang(code) },
                        label = { Text(label) }
                    )
                }
            }

            SectionCard("Mode mains-libres") {
                ToggleRow(
                    label = "Lire les réponses à voix haute",
                    checked = viewModel.readAloud,
                    onCheckedChange = { viewModel.updateReadAloud(it) }
                )
                ToggleRow(
                    label = "Conversation mains-libres",
                    description = "Après ma réponse, je réécoute automatiquement. Nécessite la lecture vocale.",
                    checked = viewModel.handsFree,
                    onCheckedChange = { viewModel.updateHandsFree(it) }
                )
            }

            Button(
                onClick = { viewModel.speakText(sample) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("🔊 Tester la voix") }

            if (isSpeaking) {
                TextButton(onClick = { viewModel.stopSpeaking() }) { Text("Arrêter la lecture") }
            }

            TextButton(onClick = onGoChat) { Text("Aller à la discussion") }

            Text(
                "La voix utilise les moteurs Android intégrés : selon les voix installées (Français, English, العربية quand disponibles). Aucune clé API requise.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
