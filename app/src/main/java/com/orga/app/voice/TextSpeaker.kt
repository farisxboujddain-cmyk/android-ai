package com.orga.app.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/**
 * Thin wrapper over Android TextToSpeech (system voices, FR/EN/AR depending on
 * installed TTS voices). [onDone] fires when an utterance finishes — used for
 * the hands-free loop.
 */
class TextSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingQueue = ArrayDeque<SpeakRequest>()
    private var languageTag: String = "fr-FR"

    var onDone: (() -> Unit)? = null
    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    private data class SpeakRequest(val text: String, val utteranceId: String)

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                applyLanguage(languageTag)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { onSpeakingChanged?.invoke(true) }
                    override fun onDone(utteranceId: String?) {
                        onSpeakingChanged?.invoke(false)
                        onDone?.invoke()
                    }
                    @Deprecated("Deprecated")
                    override fun onError(utteranceId: String?) {
                        onSpeakingChanged?.invoke(false)
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onSpeakingChanged?.invoke(false)
                    }
                })
                val queued = pendingQueue.toList()
                pendingQueue.clear()
                queued.forEach { speakNow(it.text, it.utteranceId) }
            }
        }
    }

    fun setLanguage(tag: String) {
        languageTag = tag
        if (ready) applyLanguage(tag)
    }

    private fun applyLanguage(tag: String) {
        val locale = Locale.forLanguageTag(tag)
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back to the device default voice rather than failing silently.
            tts?.setLanguage(Locale.getDefault())
        }
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val trimmed = if (clean.length > MAX_CHARS) clean.take(MAX_CHARS) else clean
        val id = "orga-" + UUID.randomUUID().toString()
        if (ready) speakNow(trimmed, id) else pendingQueue.addLast(SpeakRequest(trimmed, id))
    }

    private fun speakNow(text: String, utteranceId: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), utteranceId)
    }

    fun stop() {
        tts?.stop()
        pendingQueue.clear()
        onSpeakingChanged?.invoke(false)
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    private companion object {
        const val MAX_CHARS = 3000
    }
}
