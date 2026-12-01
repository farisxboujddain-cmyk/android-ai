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

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val db = Room.databaseBuilder(application, AppDatabase::class.java, "orga-db").build()
    private val dao = db.messageDao()
    private val prefs = application.getSharedPreferences("orga", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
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

    val messages: StateFlow<List<Message>> = dao.getAllMessages()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    fun saveKey(key: String) {
        apiKey = key.trim()
        prefs.edit().putString("groq_key", apiKey).apply()
    }

    fun clearChat() {
        viewModelScope.launch { dao.clearAll() }
    }

    fun sendMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _isLoading.value) return
        viewModelScope.launch {
            dao.insertMessage(Message(content = clean, isUser = true))
            if (apiKey.isBlank()) {
                dao.insertMessage(
                    Message(content = "Ajoute d'abord ta clé Groq (bouton ⚙ en haut).", isUser = false)
                )
                return@launch
            }
            _isLoading.value = true
            try {
                val history = dao.getLast(10).reversed().map {
                    ApiMessage(if (it.isUser) "user" else "assistant", it.content)
                }
                val response = api.sendChat("Bearer $apiKey", GroqRequest(messages = history))
                val reply = response.choices.firstOrNull()?.message?.content ?: "Aucune réponse reçue."
                dao.insertMessage(Message(content = reply, isUser = false))
            } catch (e: HttpException) {
                val msg = if (e.code() == 401) "Clé API invalide (401)." else "Erreur serveur (${e.code()})."
                dao.insertMessage(Message(content = msg, isUser = false))
            } catch (e: Exception) {
                dao.insertMessage(Message(content = "Erreur réseau : ${e.message}", isUser = false))
            } finally {
                _isLoading.value = false
            }
        }
    }
}