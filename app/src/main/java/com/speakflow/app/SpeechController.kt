package com.speakflow.app

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class SpeechController(
    context: Context,
    initialRate: Float,
    onInitialized: (Boolean) -> Unit,
) {
    private var speechRate = initialRate
    private var initialized = false
    private lateinit var engine: TextToSpeech

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            initialized = status == TextToSpeech.SUCCESS
            if (initialized) {
                val languageResult = engine.setLanguage(Locale.US)
                initialized = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                    languageResult != TextToSpeech.LANG_NOT_SUPPORTED
                if (initialized) engine.setSpeechRate(speechRate)
            }
            onInitialized(initialized)
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate
        if (initialized) engine.setSpeechRate(rate)
    }

    fun setProgressListener(listener: UtteranceProgressListener) {
        engine.setOnUtteranceProgressListener(listener)
    }

    fun speak(text: String, utteranceId: String): Boolean {
        if (!initialized) return false
        val parameters = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, parameters, utteranceId) ==
            TextToSpeech.SUCCESS
    }

    fun stop() {
        engine.stop()
    }

    fun shutdown() {
        engine.stop()
        engine.shutdown()
        initialized = false
    }
}
