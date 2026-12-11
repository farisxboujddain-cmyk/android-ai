package com.orga.app.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.orga.app.data.AppDatabase
import com.orga.app.data.Message
import com.orga.app.network.ApiMessage
import com.orga.app.network.ChatApi
import com.orga.app.network.GroqRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

const val DEFAULT_MODEL = "llama-3.1-8b-instant"
const val DEFAULT_SYSTEM_PROMPT =
    "Tu es Orga, l'assistant IA d'AXIOMTECH. Réponds en français, de façon claire et concise."
internal const val CONTEXT_LIMIT = 10

/** Maps stored messages (chronological order) to Groq/OpenAI roles. Pure — unit-tested. */
internal fun toApiHistory(messages: List<Message>): List<ApiMessage> =
    messages.map { ApiMessage(if (it.isUser) "user" else "assistant", it.content) }

/** Prepends the (optional) system instruction to the mapped history. Pure — unit-tested. */
internal fun buildApiMessages(messages: List<Message>, systemPrompt: String): List<ApiMessage> {
    val system = systemPrompt.trim()
    val history = toApiHistory(messages)
    return if (system.isEmpty()) history else listOf(ApiMessage("system", system)) + history
}

/** Extracts Groq's error detail (`{"error":{"message":"…"}}`) from a response body. Pure — unit-tested. */
internal fun extractApiErrorMessage(body: String?): String? {
    if (body.isNullOrBlank()) return null
    val match = Regex(""""message"\s*:\s*"((?:\\.|[^"\\])*)"""").find(body) ?: return null
    return match.groupValues[1]
        .replace("\\\"", "\"")
        .replace("\\n", "\n")
        .replace("\\\\", "\\")
        .trim()
        .ifBlank { null }
}

/** Builds the user-facing French message for an HTTP error. Pure — unit-tested. */
internal fun formatHttpError(code: Int, detail: String?): String {
    val clean = detail?.trim()?.take(200)?.ifBlank { null }
    val base = when (code) {
        401 -> "Clé API invalide (401)."
        404 -> "Modèle introuvable (404) : vérifie le nom du modèle dans les réglages."
        429 -> "Limite de requêtes atteinte (429), réessaie dans un instant."
        else -> "Erreur serveur ($code)."
    }
    return if (clean == null) base else "$base $clean"
}

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val db = Room.databaseBuilder(application, AppDatabase::class.java, "orga-db").build()
    private val dao = db.messageDao()
    private val prefs = application.getSharedPreferences("orga", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val api: ChatApi = Retrofit.Builder()
        .baseUrl("https://api.groq.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ChatApi::class.java)

    var apiKey by mutableStateOf(prefs.getString("groq_key", "") ?: "")
        private set

    var modelName by mutableStateOf(prefs.getString("groq_model", DEFAULT_MODEL) ?: DEFAULT_MODEL)
        private set

    var systemPrompt by mutableStateOf(
        prefs.getString("system_prompt", DEFAULT_SYSTEM_PROMPT) ?: DEFAULT_SYSTEM_PROMPT
    )
        private set

    val messages: StateFlow<List<Message>> = dao.getAllMessages()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private var sendJob: Job? = null

    fun saveKey(key: String) {
        apiKey = key.trim()
        prefs.edit().putString("groq_key", apiKey).apply()
    }

    fun saveModel(model: String) {
        modelName = model.trim().ifBlank { DEFAULT_MODEL }
        prefs.edit().putString("groq_model", modelName).apply()
    }

    /** Empty prompt disables the system instruction. */
    fun saveSystemPrompt(prompt: String) {
        systemPrompt = prompt.trim()
        prefs.edit().putString("system_prompt", systemPrompt).apply()
    }

    /** Cancels the in-flight request without inserting an error bubble. */
    fun stopGeneration() {
        sendJob?.cancel()
    }

    fun clearChat() {
        // Cancel first: otherwise the in-flight reply would be inserted after the clear.
        sendJob?.cancel()
        sendJob = null
        _isLoading.value = false
        viewModelScope.launch { dao.clearAll() }
    }

    fun sendMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _isLoading.value || sendJob?.isActive == true) return
        // Set loading synchronously, before launching: prevents a double-send race.
        _isLoading.value = true
        sendJob = viewModelScope.launch {
            try {
                dao.insertMessage(Message(content = clean, isUser = true))
                if (apiKey.isBlank()) {
                    dao.insertMessage(
                        Message(content = "Ajoute d'abord ta clé Groq (bouton ⚙ en haut).", isUser = false)
                    )
                    return@launch
                }
                val history = buildApiMessages(dao.getLast(CONTEXT_LIMIT).reversed(), systemPrompt)
                val response = api.sendChat(
                    "Bearer $apiKey",
                    GroqRequest(model = modelName.ifBlank { DEFAULT_MODEL }, messages = history)
                )
                val reply = response.choices.firstOrNull()?.message?.content?.trim().orEmpty()
                dao.insertMessage(
                    Message(content = reply.ifBlank { "Aucune réponse reçue." }, isUser = false)
                )
            } catch (e: CancellationException) {
                // Stop/clear: propagate, do not insert an error bubble.
                throw e
            } catch (e: HttpException) {
                val detail = extractApiErrorMessage(
                    runCatching { e.response()?.errorBody()?.string() }.getOrNull()
                )
                dao.insertMessage(Message(content = formatHttpError(e.code(), detail), isUser = false))
            } catch (e: Exception) {
                dao.insertMessage(
                    Message(content = "Erreur réseau : ${e.message ?: "connexion impossible"}", isUser = false)
                )
            } finally {
                _isLoading.value = false
                sendJob = null
            }
        }
    }
}
