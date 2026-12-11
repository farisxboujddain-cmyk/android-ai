package com.orga.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Thin wrapper over Android SpeechRecognizer (on-device/Google recognizer,
 * supports fr-FR / en-US / ar-EG depending on the device's installed voices).
 * Must be created and used from the main thread.
 */
class VoiceInput(context: Context) {
    private val appContext = context.applicationContext
    private val recognizer: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } else null

    var onResult: ((String) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onListeningChanged: ((Boolean) -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var destroyed = false

    val isAvailable: Boolean get() = recognizer != null

    init {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onListeningChanged?.invoke(true) }
            override fun onBeginningOfSpeech() { onListeningChanged?.invoke(true) }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { onListeningChanged?.invoke(false) }
            override fun onError(error: Int) {
                onListeningChanged?.invoke(false)
                onError?.invoke(errorMessage(error))
            }
            override fun onResults(results: Bundle?) {
                onListeningChanged?.invoke(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                if (text.isNotBlank()) onResult?.invoke(text)
                else onError?.invoke("Aucun texte reconnu, réessaie.")
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    fun start(languageTag: String) {
        val target = recognizer ?: run {
            onError?.invoke("Reconnaissance vocale indisponible sur cet appareil.")
            return
        }
        if (destroyed) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        mainHandler.post {
            runCatching {
                target.cancel()
                target.startListening(intent)
            }.onFailure { onError?.invoke("Démarrage vocal impossible : ${it.message}") }
        }
    }

    fun stop() {
        mainHandler.post { runCatching { recognizer?.stopListening() } }
        onListeningChanged?.invoke(false)
    }

    fun destroy() {
        destroyed = true
        mainHandler.post { runCatching { recognizer?.destroy() } }
    }

    companion object {
        fun errorMessage(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Délai réseau dépassé pour la voix."
            SpeechRecognizer.ERROR_NETWORK -> "Erreur réseau (voix)."
            SpeechRecognizer.ERROR_AUDIO -> "Erreur audio (micro)."
            SpeechRecognizer.ERROR_SERVER -> "Erreur du serveur vocal."
            SpeechRecognizer.ERROR_CLIENT -> "Erreur de reconnaissance vocale."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Aucune parole détectée."
            SpeechRecognizer.ERROR_NO_MATCH -> "Je n'ai pas compris, réessaie."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Reconnaissance vocale occupée."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission micro refusée."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Langue vocale non supportée sur cet appareil."
            else -> "Erreur vocale ($error)."
        }

        /** Language options offered in the UI (code, label). */
        val LANGUAGES = listOf(
            "fr-FR" to "Français",
            "en-US" to "English",
            "ar-EG" to "العربية"
        )
    }
}
