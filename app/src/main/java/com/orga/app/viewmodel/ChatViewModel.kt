package com.orga.app.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.orga.app.agent.AGENT_SYSTEM_INSTRUCTIONS
import com.orga.app.agent.Calculator
import com.orga.app.agent.SENSITIVE_TOOLS
import com.orga.app.agent.ToolCall
import com.orga.app.agent.describeToolCall
import com.orga.app.agent.parseToolCall
import com.orga.app.data.AppDatabase
import com.orga.app.data.Conversation
import com.orga.app.data.KIND_CHAT
import com.orga.app.data.KIND_ERROR
import com.orga.app.data.KIND_TOOL
import com.orga.app.data.MIGRATION_1_2
import com.orga.app.data.MemoryFact
import com.orga.app.data.Message
import com.orga.app.data.Note
import com.orga.app.files.ProjectEntry
import com.orga.app.files.ProjectFiles
import com.orga.app.memory.MemoryExtractor
import com.orga.app.memory.buildSystemContent
import com.orga.app.network.AiProvider
import com.orga.app.network.ApiMessage
import com.orga.app.network.ApiStatusException
import com.orga.app.network.ChatApi
import com.orga.app.network.GroqRequest
import com.orga.app.network.WebSearchApi
import com.orga.app.network.WebSearchService
import com.orga.app.network.buildAuthHeader
import com.orga.app.network.buildEndpoint
import com.orga.app.network.buildWebContext
import com.orga.app.network.extractApiErrorMessage
import com.orga.app.network.parseSseDelta
import com.orga.app.network.toRawGitHubUrl
import com.orga.app.security.SecureKeyStore
import com.orga.app.templates.AppTemplate
import com.orga.app.templates.TemplateExporter
import com.orga.app.voice.TextSpeaker
import com.orga.app.voice.VoiceInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

const val DEFAULT_MODEL = "llama-3.1-8b-instant"
const val DEFAULT_SYSTEM_PROMPT =
    "Tu es Orga, l'assistant IA d'AXIOMTECH. Réponds en français, de façon claire et concise."
internal const val CONTEXT_LIMIT = 10
private const val MAX_AGENT_STEPS = 6

data class PendingAction(val toolName: String, val label: String)

/** Maps stored chat messages (chronological order) to Groq/OpenAI roles. Pure — unit-tested. */
internal fun toApiHistory(messages: List<Message>): List<ApiMessage> =
    messages.filter { it.kind == KIND_CHAT }
        .map { ApiMessage(if (it.isUser) "user" else "assistant", it.content) }

/** Prepends the (optional) system instruction to the mapped history. Pure — unit-tested. */
internal fun buildApiMessages(messages: List<Message>, systemPrompt: String): List<ApiMessage> {
    val system = systemPrompt.trim()
    val history = toApiHistory(messages)
    return if (system.isEmpty()) history else listOf(ApiMessage("system", system)) + history
}

/** Builds the user-facing French message for an HTTP error. Pure — unit-tested. */
internal fun formatHttpError(code: Int, detail: String?): String {
    val clean = detail?.trim()?.take(200)?.ifBlank { null }
    val base = when (code) {
        401 -> "Clé API invalide (401)."
        403 -> "Accès refusé (403) : clé ou modèle non autorisé."
        404 -> "Modèle ou endpoint introuvable (404) : vérifie le modèle et l'URL dans les réglages."
        429 -> "Limite de requêtes atteinte (429), réessaie dans un instant."
        else -> "Erreur serveur ($code)."
    }
    return if (clean == null) base else "$base $clean"
}

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val db = Room.databaseBuilder(application, AppDatabase::class.java, "orga-db")
        .addMigrations(MIGRATION_1_2)
        .build()
    private val messageDao = db.messageDao()
    private val conversationDao = db.conversationDao()
    private val noteDao = db.noteDao()
    private val memoryDao = db.memoryDao()
    private val prefs = application.getSharedPreferences("orga", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val api: ChatApi = Retrofit.Builder()
        .baseUrl("https://api.groq.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ChatApi::class.java)

    private val webSearchApi: WebSearchApi = Retrofit.Builder()
        .baseUrl("https://example.invalid/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(WebSearchApi::class.java)

    private val web = WebSearchService(client, webSearchApi)

    // ---------- Settings state ----------

    var provider by mutableStateOf(AiProvider.fromId(prefs.getString("provider_id", null)))
        private set

    var apiKey by mutableStateOf(loadSecret(PREF_API_KEY_ENC, legacyKey = "groq_key"))
        private set

    var modelName by mutableStateOf(loadModelFor(provider))
        private set

    var baseUrlOverride by mutableStateOf(prefs.getString("base_url_override", "") ?: "")
        private set

    var systemPrompt by mutableStateOf(
        prefs.getString("system_prompt", DEFAULT_SYSTEM_PROMPT) ?: DEFAULT_SYSTEM_PROMPT
    )
        private set

    var webEnabled by mutableStateOf(prefs.getBoolean("web_enabled", false))
        private set

    var agentEnabled by mutableStateOf(prefs.getBoolean("agent_enabled", false))
        private set

    var readAloud by mutableStateOf(prefs.getBoolean("voice_read_aloud", false))
        private set

    var handsFree by mutableStateOf(prefs.getBoolean("voice_hands_free", false))
        private set

    var voiceLang by mutableStateOf(prefs.getString("voice_lang", "fr-FR") ?: "fr-FR")
        private set

    var themeMode by mutableStateOf(prefs.getString("theme_mode", "system") ?: "system")
        private set

    var linuxUrl by mutableStateOf(prefs.getString("linux_url", "") ?: "")
        private set

    var linuxToken by mutableStateOf(loadSecret(PREF_LINUX_TOKEN_ENC, legacyKey = null))
        private set

    var draftInput by mutableStateOf("")
        private set

    // ---------- Conversation state ----------

    private val _activeConversationId = MutableStateFlow(1L)
    val activeConversationId: StateFlow<Long> = _activeConversationId

    val conversations: StateFlow<List<Conversation>> = conversationDao.getAllConversations()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<Message>> = _activeConversationId
        .flatMapLatest { conversationId -> messageDao.getAllMessages(conversationId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val notes: StateFlow<List<Note>> = noteDao.getAllNotes()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val memories: StateFlow<List<MemoryFact>> = memoryDao.getAllMemories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _statusText = MutableStateFlow<String?>(null)
    val statusText: StateFlow<String?> = _statusText.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingAction?>(null)
    val pendingConfirmation: StateFlow<PendingAction?> = _pendingConfirmation.asStateFlow()

    private var pendingContinuation: kotlinx.coroutines.CancellableContinuation<Boolean>? = null
    private var sendJob: Job? = null

    // ---------- Voice state ----------

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _voiceStatus = MutableStateFlow<String?>(null)
    val voiceStatus: StateFlow<String?> = _voiceStatus.asStateFlow()

    private var autoSendVoice = false
    private var suppressHandsFreeOnce = false
    private var armHandsFreeNext = false

    private val voiceInput = VoiceInput(application)
    private val speaker = TextSpeaker(application)

    val voiceAvailable: Boolean get() = voiceInput.isAvailable

    // ---------- Project files state ----------

    private val _projectTreeUri = MutableStateFlow(prefs.getString("project_tree_uri", "") ?: "")
    val projectTreeUri: StateFlow<String> = _projectTreeUri.asStateFlow()

    private val _projectEntries = MutableStateFlow<List<ProjectEntry>>(emptyList())
    val projectEntries: StateFlow<List<ProjectEntry>> = _projectEntries.asStateFlow()

    private val _projectFolderName = MutableStateFlow<String?>(null)
    val projectFolderName: StateFlow<String?> = _projectFolderName.asStateFlow()

    private val _selectedFileName = MutableStateFlow<String?>(null)
    val selectedFileName: StateFlow<String?> = _selectedFileName.asStateFlow()

    private val _selectedFileContent = MutableStateFlow<String?>(null)
    val selectedFileContent: StateFlow<String?> = _selectedFileContent.asStateFlow()

    private val _selectedFileEditable = MutableStateFlow(false)
    val selectedFileEditable: StateFlow<Boolean> = _selectedFileEditable.asStateFlow()

    private val _fileStatus = MutableStateFlow<String?>(null)
    val fileStatus: StateFlow<String?> = _fileStatus.asStateFlow()

    private var selectedFileUri: String? = null
    private val folderStack = mutableListOf<String>()

    private val _templateStatus = MutableStateFlow<String?>(null)
    val templateStatus: StateFlow<String?> = _templateStatus.asStateFlow()

    private val _exportingTemplateId = MutableStateFlow<String?>(null)
    val exportingTemplateId: StateFlow<String?> = _exportingTemplateId.asStateFlow()

    private val _lastImagePath = MutableStateFlow<String?>(null)
    val lastImagePath: StateFlow<String?> = _lastImagePath.asStateFlow()

    init {
        speaker.setLanguage(voiceLang)
        speaker.onSpeakingChanged = { _isSpeaking.value = it }
        speaker.onDone = {
            val armed = armHandsFreeNext
            armHandsFreeNext = false
            if (suppressHandsFreeOnce) {
                suppressHandsFreeOnce = false
            } else if (handsFree && armed) {
                startListening(autoSend = true)
            }
        }
        voiceInput.onResult = { text ->
            _voiceStatus.value = "Transcrit : « $text »"
            if (autoSendVoice) {
                autoSendVoice = false
                sendMessage(text)
            } else {
                draftInput = text
            }
        }
        voiceInput.onError = { message ->
            _voiceStatus.value = message
            autoSendVoice = false
        }
        voiceInput.onListeningChanged = { listening ->
            _isListening.value = listening
            if (listening) _voiceStatus.value = "Écoute…"
        }
        viewModelScope.launch {
            if (conversationDao.count() == 0) {
                val now = System.currentTimeMillis()
                conversationDao.insert(
                    Conversation(id = 1, title = "Nouvelle discussion", createdAt = now, updatedAt = now)
                )
            }
            val tree = _projectTreeUri.value
            if (tree.isNotBlank()) {
                runCatching { loadFolder(Uri.parse(tree), root = true) }
            }
        }
    }

    override fun onCleared() {
        voiceInput.destroy()
        speaker.shutdown()
        super.onCleared()
    }

    // ---------- Secrets (encrypted, with legacy migration) ----------

    private fun loadSecret(prefKey: String, legacyKey: String?): String {
        val stored = prefs.getString(prefKey, null)
        if (!stored.isNullOrEmpty()) {
            return SecureKeyStore.decrypt(stored) ?: ""
        }
        if (legacyKey != null) {
            val legacy = prefs.getString(legacyKey, "") ?: ""
            if (legacy.isNotBlank()) {
                val encrypted = SecureKeyStore.encrypt(legacy)
                if (encrypted != null) {
                    prefs.edit().putString(prefKey, encrypted).remove(legacyKey).apply()
                }
                return legacy
            }
        }
        return ""
    }

    private fun saveSecret(prefKey: String, value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            prefs.edit().remove(prefKey).apply()
            return
        }
        val encrypted = SecureKeyStore.encrypt(trimmed)
        if (encrypted != null) {
            prefs.edit().putString(prefKey, encrypted).apply()
        }
        // If the Keystore is unavailable we keep the secret in memory only for
        // this session and never write it in plain text.
    }

    private fun loadModelFor(provider: AiProvider): String {
        prefs.getString("model_${provider.id}", null)?.takeIf { it.isNotBlank() }?.let { return it }
        if (provider == AiProvider.GROQ) {
            prefs.getString("groq_model", null)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return provider.defaultModel
    }

    // ---------- Settings setters ----------

    fun updateProvider(newProvider: AiProvider) {
        if (newProvider == provider) return
        prefs.edit().putString("model_${provider.id}", modelName).apply()
        provider = newProvider
        modelName = loadModelFor(newProvider)
        prefs.edit().putString("provider_id", newProvider.id).apply()
    }

    fun saveKey(key: String) {
        apiKey = key.trim()
        saveSecret(PREF_API_KEY_ENC, apiKey)
    }

    fun saveModel(model: String) {
        modelName = model.trim().ifBlank { provider.defaultModel }
        prefs.edit().putString("model_${provider.id}", modelName).apply()
    }

    fun saveBaseUrl(url: String) {
        baseUrlOverride = url.trim()
        prefs.edit().putString("base_url_override", baseUrlOverride).apply()
    }

    /** Empty prompt disables the system instruction. */
    fun saveSystemPrompt(prompt: String) {
        systemPrompt = prompt.trim()
        prefs.edit().putString("system_prompt", systemPrompt).apply()
    }

    fun updateWebEnabled(enabled: Boolean) {
        webEnabled = enabled
        prefs.edit().putBoolean("web_enabled", enabled).apply()
    }

    fun updateAgentEnabled(enabled: Boolean) {
        agentEnabled = enabled
        prefs.edit().putBoolean("agent_enabled", enabled).apply()
    }

    fun updateReadAloud(enabled: Boolean) {
        readAloud = enabled
        prefs.edit().putBoolean("voice_read_aloud", enabled).apply()
        if (!enabled) stopSpeaking()
    }

    fun updateHandsFree(enabled: Boolean) {
        handsFree = enabled
        prefs.edit().putBoolean("voice_hands_free", enabled).apply()
    }

    fun updateVoiceLang(tag: String) {
        voiceLang = tag
        prefs.edit().putString("voice_lang", tag).apply()
        speaker.setLanguage(tag)
    }

    fun updateThemeMode(mode: String) {
        themeMode = mode
        prefs.edit().putString("theme_mode", mode).apply()
    }

    fun saveLinux(url: String, token: String) {
        linuxUrl = url.trim()
        linuxToken = token.trim()
        prefs.edit().putString("linux_url", linuxUrl).apply()
        saveSecret(PREF_LINUX_TOKEN_ENC, linuxToken)
    }

    fun setDraft(text: String) {
        draftInput = text
    }

    fun clearDraft() {
        draftInput = ""
    }

    // ---------- Conversations ----------

    fun newConversation() {
        stopGeneration()
        viewModelScope.launch {
            val id = conversationDao.insert(Conversation())
            _activeConversationId.value = id
        }
    }

    fun selectConversation(id: Long) {
        stopGeneration()
        stopListening()
        _activeConversationId.value = id
    }

    fun deleteConversation(id: Long) {
        if (id == _activeConversationId.value) stopGeneration()
        viewModelScope.launch {
            messageDao.clearConversation(id)
            conversationDao.delete(id)
            if (_activeConversationId.value == id) {
                val recent = conversationDao.getMostRecent()
                _activeConversationId.value = recent?.id ?: conversationDao.insert(Conversation())
            }
        }
    }

    fun clearChat() {
        stopGeneration()
        val conversationId = _activeConversationId.value
        viewModelScope.launch { messageDao.clearConversation(conversationId) }
    }

    // ---------- Voice actions ----------

    fun startListening(autoSend: Boolean) {
        if (!voiceInput.isAvailable) {
            _voiceStatus.value = "Reconnaissance vocale indisponible sur cet appareil."
            return
        }
        autoSendVoice = autoSend
        _voiceStatus.value = "Écoute…"
        voiceInput.start(voiceLang)
    }

    fun stopListening() {
        autoSendVoice = false
        voiceInput.stop()
        _isListening.value = false
    }

    fun setVoiceStatus(message: String?) {
        _voiceStatus.value = message
    }

    fun speakText(text: String, thenListen: Boolean = false) {
        armHandsFreeNext = thenListen
        speaker.speak(text)
    }

    fun stopSpeaking() {
        suppressHandsFreeOnce = true
        speaker.stop()
        _isSpeaking.value = false
    }

    // ---------- Notes & memory ----------

    fun saveNote(existingId: Long?, title: String, body: String) {
        val cleanTitle = title.trim().ifBlank { "Sans titre" }
        val cleanBody = body.trim()
        viewModelScope.launch {
            if (existingId != null) {
                val existing = notes.value.firstOrNull { it.id == existingId }
                if (existing != null) {
                    noteDao.update(existing.copy(title = cleanTitle, body = cleanBody, updatedAt = System.currentTimeMillis()))
                    return@launch
                }
            }
            noteDao.insert(Note(title = cleanTitle, body = cleanBody))
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { noteDao.deleteById(id) }
    }

    fun addMemory(text: String) {
        val clean = text.trim()
        if (clean.isBlank() || MemoryExtractor.containsSecret(clean)) return
        viewModelScope.launch {
            if (memoryDao.countWithText(clean.take(200)) == 0) {
                memoryDao.insert(MemoryFact(text = clean.take(200), conversationId = _activeConversationId.value))
            }
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { memoryDao.deleteById(id) }
    }

    fun clearMemories() {
        viewModelScope.launch { memoryDao.clearAll() }
    }

    // ---------- Project files (SAF) ----------

    fun setProjectTree(uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
        }
        prefs.edit().putString("project_tree_uri", uri.toString()).apply()
        _projectTreeUri.value = uri.toString()
        viewModelScope.launch { loadFolder(uri, root = true) }
    }

    fun forgetProjectFolder() {
        val uriString = _projectTreeUri.value
        if (uriString.isNotBlank()) {
            tableUriRelease(uriString)
        }
        prefs.edit().remove("project_tree_uri").apply()
        _projectTreeUri.value = ""
        _projectEntries.value = emptyList()
        _projectFolderName.value = null
        folderStack.clear()
        clearSelectedFile()
    }

    private fun tableUriRelease(uriString: String) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            getApplication<Application>().contentResolver.releasePersistableUriPermission(Uri.parse(uriString), flags)
        }
    }

    private suspend fun loadFolder(folderUri: Uri, root: Boolean) {
        val entries = withContext(Dispatchers.IO) {
            val rootTree = Uri.parse(_projectTreeUri.value.ifBlank { folderUri.toString() })
            ProjectFiles.listChildren(getApplication(), rootTree, folderUri)
        }
        val uriString = folderUri.toString()
        if (root) {
            folderStack.clear()
        }
        if (folderStack.lastOrNull() != uriString) folderStack.add(uriString)
        _projectEntries.value = entries
        _projectFolderName.value = folderDisplayName(folderUri)
        _fileStatus.value = if (entries.isEmpty()) "Dossier vide." else null
    }

    private fun folderDisplayName(uri: Uri): String {
        val docId = runCatching { android.provider.DocumentsContract.getDocumentId(uri) }
            .recoverCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }
            .getOrDefault(uri.toString())
        return docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Projet" }
    }

    fun openProjectEntry(entry: ProjectEntry) {
        if (entry.isDirectory) {
            viewModelScope.launch { loadFolder(Uri.parse(entry.uri), root = false) }
        } else {
            readProjectFile(entry)
        }
    }

    fun goParentFolder() {
        if (folderStack.size < 2) return
        folderStack.removeAt(folderStack.lastIndex)
        val parent = folderStack.last()
        viewModelScope.launch { loadFolder(Uri.parse(parent), root = false) }
    }

    private fun readProjectFile(entry: ProjectEntry) {
        viewModelScope.launch {
            try {
                _fileStatus.value = "Lecture de ${entry.name}…"
                val text = withContext(Dispatchers.IO) {
                    ProjectFiles.readText(getApplication(), Uri.parse(entry.uri))
                }
                selectedFileUri = entry.uri
                _selectedFileName.value = entry.name
                _selectedFileContent.value = text
                _selectedFileEditable.value = ProjectFiles.isTextEntry(entry.name, entry.mimeType)
                _fileStatus.value = null
            } catch (e: Exception) {
                _fileStatus.value = "Lecture impossible : ${e.message}"
            }
        }
    }

    fun saveSelectedFile(content: String) {
        val uriString = selectedFileUri ?: run {
            _fileStatus.value = "Aucun fichier à enregistrer."
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ProjectFiles.writeText(getApplication(), Uri.parse(uriString), content)
                }
                _selectedFileContent.value = content
                _fileStatus.value = "Fichier enregistré."
            } catch (e: Exception) {
                _fileStatus.value = "Enregistrement impossible : ${e.message}"
            }
        }
    }

    fun createProjectFile(name: String, content: String) {
        val folderUriString = folderStack.lastOrNull() ?: _projectTreeUri.value
        if (folderUriString.isBlank()) {
            _fileStatus.value = "Choisis d'abord un dossier projet."
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ProjectFiles.createFile(getApplication(), Uri.parse(folderUriString), name, content)
                }
                _fileStatus.value = "Fichier créé : $name"
                loadFolder(Uri.parse(folderUriString), root = false)
            } catch (e: Exception) {
                _fileStatus.value = "Création impossible : ${e.message}"
            }
        }
    }

    /** Downloads the template as a .zip in local Downloads (no network, no permission needed). */
    fun downloadTemplateZip(template: AppTemplate) {
        if (_exportingTemplateId.value != null) return
        _exportingTemplateId.value = template.id
        _templateStatus.value = null
        viewModelScope.launch {
            try {
                val location = withContext(Dispatchers.IO) {
                    TemplateExporter.saveZipToDownloads(getApplication(), template)
                }
                _templateStatus.value =
                    "✅ Modèle téléchargé localement : $location (${template.fileCount} fichiers). Dézippe-le pour l'utiliser."
            } catch (e: Exception) {
                _templateStatus.value = "❌ Téléchargement impossible : ${e.message}"
            } finally {
                _exportingTemplateId.value = null
            }
        }
    }

    /** Creates the template files in the SAF project folder (current folder). */
    fun createTemplateInProject(template: AppTemplate) {
        val tree = _projectTreeUri.value
        if (tree.isBlank()) {
            _templateStatus.value =
                "Choisis d'abord un dossier projet dans l'écran 📁 Fichiers, puis réessaie."
            return
        }
        if (_exportingTemplateId.value != null) return
        _exportingTemplateId.value = template.id
        _templateStatus.value = null
        viewModelScope.launch {
            try {
                val parentString = folderStack.lastOrNull() ?: tree
                withContext(Dispatchers.IO) {
                    TemplateExporter.createInProjectFolder(getApplication(), Uri.parse(parentString), template)
                }
                _templateStatus.value =
                    "✅ Modèle créé dans le dossier projet : ${template.id}/ (${template.fileCount} fichiers)."
                loadFolder(Uri.parse(parentString), root = false)
            } catch (e: Exception) {
                _templateStatus.value = "❌ Création impossible (dossier en lecture seule ?) : ${e.message}"
            } finally {
                _exportingTemplateId.value = null
            }
        }
    }

    fun clearTemplateStatus() {
        _templateStatus.value = null
    }

    fun openGitHubFile(url: String) {
        val rawUrl = toRawGitHubUrl(url)
        if (rawUrl == null) {
            _fileStatus.value = "URL GitHub invalide (format …/blob/… attendu)."
            return
        }
        viewModelScope.launch {
            try {
                _fileStatus.value = "Lecture du fichier GitHub…"
                val text = withContext(Dispatchers.IO) { web.readPage(rawUrl, ProjectFiles.MAX_READ_BYTES) }
                selectedFileUri = null
                _selectedFileName.value = rawUrl.substringAfterLast('/')
                _selectedFileContent.value = text
                _selectedFileEditable.value = false
                _fileStatus.value = null
            } catch (e: Exception) {
                _fileStatus.value = "Lecture GitHub impossible : ${e.message}"
            }
        }
    }

    fun clearSelectedFile() {
        selectedFileUri = null
        _selectedFileName.value = null
        _selectedFileContent.value = null
        _selectedFileEditable.value = false
    }

    fun analyzeSelectedFile(question: String = "Analyse ce fichier de mon projet et explique-moi ce qu'il fait, ses points importants et les améliorations possibles :") {
        val name = _selectedFileName.value ?: return
        val content = _selectedFileContent.value ?: return
        sendMessage("$question\n\nFichier : $name\n```\n$content\n```")
    }

    // ---------- Image generation ----------

    fun generateImage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        launchGeneration { conversationId ->
            withContext(Dispatchers.IO) { Unit }
            _statusText.value = "Génération de l'image…"
            val bytes = web.generateImage(clean)
            val path = saveImageBytes(bytes)
            _lastImagePath.value = path
            insertMessage(
                conversationId,
                "🖼️ Image générée pour : $clean",
                isUser = false,
                kind = KIND_TOOL,
                imagePath = path
            )
        }
    }

    private suspend fun saveImageBytes(bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val dir = app.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: app.filesDir
        dir.mkdirs()
        val file = File(dir, "orga-${System.currentTimeMillis()}.jpg")
        file.writeBytes(bytes)
        file.absolutePath
    }

    // ---------- Chat generation (streaming + agent loop) ----------

    fun stopGeneration() {
        sendJob?.cancel()
    }

    fun sendMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        launchGeneration { conversationId ->
            insertMessage(conversationId, clean, isUser = true, kind = KIND_CHAT)
            touchConversationTitle(conversationId, clean)
            persistMemoriesFrom(clean, conversationId)

            if (provider.requiresKey && apiKey.isBlank()) {
                insertMessage(
                    conversationId,
                    "Ajoute d'abord ta clé API pour ${provider.label} (⚙ Réglages).",
                    isUser = false,
                    kind = KIND_ERROR
                )
                return@launchGeneration
            }

            val apiMessages = buildInitialMessages(clean, conversationId)
            val reply = runCompletionLoop(apiMessages, conversationId)
            insertMessage(
                conversationId,
                reply.ifBlank { "Aucune réponse reçue." },
                isUser = false,
                kind = KIND_CHAT
            )
        }
    }

    fun summarizeConversation() {
        launchGeneration { conversationId ->
            val stored = messageDao.getLastChat(conversationId, 30).reversed()
            if (stored.isEmpty()) {
                insertMessage(conversationId, "Aucun message à résumer.", isUser = false, kind = KIND_TOOL)
                return@launchGeneration
            }
            val title = conversations.value.firstOrNull { it.id == conversationId }?.title ?: "discussion"
            val apiMessages = buildApiMessages(
                stored,
                "Tu résumes la conversation en français, en gardant les faits, décisions et tâches en suspens."
            )
            _statusText.value = "Résumé de la discussion…"
            val summary = streamCompletion(apiMessages)
            if (summary.isNotBlank()) {
                val fact = "Résumé de « $title » : ${summary.take(450)}"
                if (memoryDao.countWithText(fact) == 0) {
                    memoryDao.insert(MemoryFact(text = fact, conversationId = conversationId))
                }
                insertMessage(conversationId, "🧠 Résumé enregistré en mémoire :\n\n$summary", isUser = false, kind = KIND_TOOL)
            }
        }
    }

    private fun launchGeneration(block: suspend (conversationId: Long) -> Unit) {
        if (_isLoading.value || sendJob?.isActive == true) return
        _isLoading.value = true
        _streamingText.value = ""
        _statusText.value = null
        val conversationId = _activeConversationId.value
        sendJob = viewModelScope.launch {
            try {
                block(conversationId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiStatusException) {
                insertMessage(
                    conversationId,
                    formatHttpError(e.code, e.detail),
                    isUser = false,
                    kind = KIND_ERROR
                )
            } catch (e: Exception) {
                insertMessage(
                    conversationId,
                    "Erreur réseau : ${e.message ?: "connexion impossible"}",
                    isUser = false,
                    kind = KIND_ERROR
                )
            } finally {
                _isLoading.value = false
                _streamingText.value = ""
                _statusText.value = null
                sendJob = null
            }
        }
    }

    private suspend fun buildInitialMessages(userText: String, conversationId: Long): MutableList<ApiMessage> {
        val memoryFacts = memoryDao.getAllMemoriesList().map { it.text }
        var system = buildSystemContent(systemPrompt, memoryFacts)
        if (agentEnabled) system = "$system\n\n$AGENT_SYSTEM_INSTRUCTIONS"
        val messages = buildApiMessages(
            messageDao.getLastChat(conversationId, CONTEXT_LIMIT).reversed(),
            system
        ).toMutableList()
        if (webEnabled && !agentEnabled) {
            _statusText.value = "Recherche web…"
            runCatching { web.search(userText, voiceLang.substringBefore('-')) }
                .onSuccess { results ->
                    if (results.isNotEmpty()) {
                        messages.add(
                            1.coerceAtMost(messages.size),
                            ApiMessage(
                                "system",
                                "Sources web actuelles (cite-les [1], [2]… dans ta réponse) :\n${buildWebContext(results)}"
                            )
                        )
                    }
                }
            _statusText.value = null
        }
        return messages
    }

    private suspend fun runCompletionLoop(
        initialMessages: MutableList<ApiMessage>,
        conversationId: Long
    ): String {
        var apiMessages = initialMessages
        var steps = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val completion = streamCompletion(apiMessages)
            val call = if (agentEnabled) parseToolCall(completion) else null
            if (call == null) return completion.trim()
            steps++
            if (steps > MAX_AGENT_STEPS) {
                return "Je me suis arrêté après $MAX_AGENT_STEPS étapes d'outils pour éviter une boucle. Dernière sortie :\n${completion.take(500)}"
            }
            insertMessage(conversationId, "🔧 ${describeToolCall(call)}", isUser = false, kind = KIND_TOOL)
            val result = executeToolOrAsk(call)
            val summary = result.replace(Regex("\\s+"), " ").take(240)
            insertMessage(
                conversationId,
                "🔧 ${call.name} : $summary",
                isUser = false,
                kind = KIND_TOOL,
                imagePath = if (call.name == "generate_image") _lastImagePath.value else null
            )
            _streamingText.value = ""
            apiMessages = (apiMessages + ApiMessage("assistant", completion.trim()) +
                ApiMessage("user", "TOOL_RESULT ${call.name}: ${result.take(8000)}")).toMutableList()
        }
    }

    private suspend fun executeToolOrAsk(call: ToolCall): String {
        if (call.name in SENSITIVE_TOOLS) {
            val approved = awaitConfirmation(call)
            if (!approved) return "Action refusée par l'utilisateur : ${call.name} non exécuté."
        }
        return try {
            executeTool(call)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Erreur de l'outil ${call.name} : ${e.message ?: "inconnue"}"
        }
    }

    private suspend fun awaitConfirmation(call: ToolCall): Boolean =
        suspendCancellableCoroutine { continuation ->
            pendingContinuation = continuation
            _pendingConfirmation.value = PendingAction(call.name, describeToolCall(call))
            continuation.invokeOnCancellation {
                _pendingConfirmation.value = null
                pendingContinuation = null
            }
        }

    fun confirmPending(approved: Boolean) {
        val continuation = pendingContinuation ?: return
        pendingContinuation = null
        _pendingConfirmation.value = null
        if (continuation.isActive) continuation.resume(approved)
    }

    private suspend fun streamCompletion(apiMessages: List<ApiMessage>): String {
        val endpoint = buildEndpoint(provider, baseUrlOverride.ifBlank { null })
        val auth = buildAuthHeader(apiKey)
        val request = GroqRequest(
            model = modelName.ifBlank { provider.defaultModel },
            messages = apiMessages,
            stream = true
        )
        val response = withContext(Dispatchers.IO) { api.streamChat(endpoint, auth, request) }
        if (!response.isSuccessful) {
            val body = withContext(Dispatchers.IO) {
                runCatching { response.errorBody()?.string() }.getOrNull()
            }
            throw ApiStatusException(response.code(), extractApiErrorMessage(body))
        }
        val body = response.body() ?: throw java.io.IOException("Réponse vide")
        val output = StringBuilder()
        body.byteStream().bufferedReader().useLines { lines ->
            for (line in lines) {
                currentCoroutineContext().ensureActive()
                val delta = parseSseDelta(line)
                if (delta.isNotEmpty()) {
                    output.append(delta)
                    _streamingText.value = output.toString()
                }
            }
        }
        return output.toString().trim()
    }

    private suspend fun executeTool(call: ToolCall): String {
        val args = call.arguments
        fun arg(vararg names: String): String =
            names.firstNotNullOfOrNull { args[it]?.takeIf { value -> value.isNotBlank() } } ?: ""
        return when (call.name) {
            "search_web" -> {
                val query = arg("query", "q")
                require(query.isNotBlank()) { "Il manque le paramètre query." }
                _statusText.value = "Recherche web : $query"
                val results = web.search(query, voiceLang.substringBefore('-'))
                _statusText.value = null
                if (results.isEmpty()) "Aucun résultat web pour « $query »."
                else buildWebContext(results) + "\n\nCite tes sources [1], [2]… dans ta réponse."
            }
            "read_url" -> {
                val url = arg("url")
                require(url.isNotBlank()) { "Il manque le paramètre url." }
                val target = toRawGitHubUrl(url) ?: url
                web.readPage(target, 6000)
            }
            "calculator" -> {
                val expression = arg("expression", "expr")
                require(expression.isNotBlank()) { "Il manque le paramètre expression." }
                "${expression} = ${Calculator.format(Calculator.evaluate(expression))}"
            }
            "device_info" -> deviceInfo()
            "create_note" -> {
                val title = arg("title", "titre").ifBlank { "Note" }
                val body = arg("body", "contenu", "text")
                val id = noteDao.insert(Note(title = title, body = body))
                "Note créée (#$id) : $title"
            }
            "list_notes" -> {
                val all = noteDao.getAllNotesList()
                if (all.isEmpty()) "Aucune note."
                else all.take(20).joinToString("\n") { "#${it.id} ${it.title} — ${it.body.take(80).replace("\n", " ")}" }
            }
            "delete_note" -> {
                val id = arg("id").toLongOrNull() ?: throw IllegalArgumentException("id de note invalide")
                noteDao.deleteById(id)
                "Note #$id supprimée."
            }
            "generate_image" -> {
                val prompt = arg("prompt")
                require(prompt.isNotBlank()) { "Il manque le paramètre prompt." }
                _statusText.value = "Génération de l'image…"
                val bytes = web.generateImage(prompt)
                val path = saveImageBytes(bytes)
                _lastImagePath.value = path
                _statusText.value = null
                "Image générée pour « $prompt » et affichée dans la discussion."
            }
            "share_text" -> {
                val text = arg("text", "contenu")
                require(text.isNotBlank()) { "Il manque le paramètre text." }
                shareText(text)
                "Fenêtre de partage ouverte avec le texte demandé."
            }
            "list_project_files" -> {
                if (_projectTreeUri.value.isBlank()) "Aucun dossier projet choisi (écran Fichiers)."
                else _projectEntries.value.joinToString("\n") { if (it.isDirectory) "📁 ${it.name}/" else "📄 ${it.name}" }
                    .ifBlank { "Dossier vide." }
            }
            "read_project_file" -> {
                val name = arg("name", "path", "file")
                require(name.isNotBlank()) { "Il manque le paramètre name." }
                val entry = _projectEntries.value.firstOrNull {
                    it.name.equals(name.substringAfterLast('/'), ignoreCase = true)
                } ?: throw IllegalArgumentException("Fichier « $name » introuvable dans le dossier courant.")
                if (entry.isDirectory) throw IllegalArgumentException("« $name » est un dossier.")
                withContext(Dispatchers.IO) {
                    ProjectFiles.readText(getApplication(), Uri.parse(entry.uri), 20_000)
                }
            }
            "write_project_file" -> {
                val name = arg("name", "path", "file")
                val content = args["content"] ?: args["contenu"] ?: ""
                val entry = _projectEntries.value.firstOrNull {
                    it.name.equals(name.substringAfterLast('/'), ignoreCase = true)
                } ?: throw IllegalArgumentException("Fichier « $name » introuvable ; ouvre-le d'abord dans l'écran Fichiers.")
                withContext(Dispatchers.IO) {
                    ProjectFiles.writeText(getApplication(), Uri.parse(entry.uri), content)
                }
                "Fichier ${entry.name} écrit (${content.length} caractères)."
            }
            "linux_run" -> {
                val command = arg("command", "cmd")
                require(command.isNotBlank()) { "Il manque le paramètre command." }
                require(linuxUrl.isNotBlank() && linuxToken.isNotBlank()) {
                    "Pont Linux non configuré (Réglages)."
                }
                _statusText.value = "Exécution sur le PC : $command"
                try {
                    web.runOnLinux(linuxUrl, linuxToken, command)
                } finally {
                    _statusText.value = null
                }
            }
            else -> "Outil inconnu : ${call.name}"
        }
    }

    private fun deviceInfo(): String {
        val app = getApplication<Application>()
        val version = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
        }.getOrDefault("?")
        val batteryIntent = app.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val battery = if (level >= 0 && scale > 0) "${level * 100 / scale}%" else "inconnue"
        val date = DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.MEDIUM).format(Date())
        return """
            |Appareil : ${Build.MANUFACTURER} ${Build.MODEL}
            |Android : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
            |Orga : version $version
            |Date/heure : $date
            |Batterie : $battery
            |Fournisseur IA : ${provider.label} / ${modelName.ifBlank { provider.defaultModel }}
        """.trimMargin()
    }

    private fun shareText(text: String) {
        val app = getApplication<Application>()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(Intent.createChooser(intent, "Partager via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private suspend fun insertMessage(
        conversationId: Long,
        content: String,
        isUser: Boolean,
        kind: String,
        imagePath: String? = null
    ): Long {
        val id = messageDao.insertMessage(
            Message(content = content, isUser = isUser, conversationId = conversationId, kind = kind, imagePath = imagePath)
        )
        conversationDao.touch(conversationId, System.currentTimeMillis())
        return id
    }

    private suspend fun touchConversationTitle(conversationId: Long, firstUserText: String) {
        val current = conversations.value.firstOrNull { it.id == conversationId } ?: return
        if (current.title == "Nouvelle discussion") {
            val title = firstUserText.replace(Regex("\\s+"), " ").trim().take(42)
            if (title.isNotBlank()) conversationDao.updateTitle(conversationId, title)
        }
    }

    private suspend fun persistMemoriesFrom(text: String, conversationId: Long) {
        val facts = MemoryExtractor.extractFacts(text)
        for (fact in facts) {
            if (memoryDao.countWithText(fact) == 0) {
                memoryDao.insert(MemoryFact(text = fact, conversationId = conversationId))
            }
        }
    }

    private companion object {
        const val PREF_API_KEY_ENC = "api_key_enc"
        const val PREF_LINUX_TOKEN_ENC = "linux_token_enc"
    }
}
