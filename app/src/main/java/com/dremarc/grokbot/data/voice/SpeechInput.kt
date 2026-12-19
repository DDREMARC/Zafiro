package com.dremarc.grokbot.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Thin wrapper over Android's [SpeechRecognizer]. Must be used from the main thread.
 * The caller is responsible for requesting RECORD_AUDIO before calling [start].
 */
class SpeechInput(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean =
        RecognizerPicker.pick(context) != null || SpeechRecognizer.isRecognitionAvailable(context)

    fun start(
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onFailure: (String) -> Unit,
        onFinished: () -> Unit,
        onLevel: (Float) -> Unit = {},
        onNoSpeech: (() -> Unit)? = null,
        withLanguage: Boolean = true,
    ) {
        release()
        if (!isAvailable()) {
            onFailure("Reconocimiento de voz no disponible en este dispositivo")
            onFinished()
            return
        }
        // Always talk to the real recognizer: once Zafiro is the assistant, the default one is
        // Zafiro's own forwarding service.
        val target = RecognizerPicker.pick(context)
        val created = if (target != null) {
            SpeechRecognizer.createSpeechRecognizer(context, target)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                // rmsdB goes roughly from -2 (silence) to 10 (loud voice): map it to 0..1.
                onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.firstResult()?.let(onPartialText)
            }

            override fun onResults(results: Bundle?) {
                results?.firstResult()?.let(onFinalText)
                release()
                onFinished()
            }

            override fun onError(error: Int) {
                // Some recognizers reject the explicit language: try once more with their own default.
                if (withLanguage && (error == ERROR_LANGUAGE_NOT_SUPPORTED || error == ERROR_LANGUAGE_UNAVAILABLE)) {
                    release()
                    start(onPartialText, onFinalText, onFailure, onFinished, onLevel, onNoSpeech, withLanguage = false)
                    return
                }
                val silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (silent && onNoSpeech != null) onNoSpeech() else onFailure(errorMessage(error))
                release()
                onFinished()
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            if (withLanguage) putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // Give people a moment to think before the recogniser decides they finished.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_500L)
        }
        recognizer = created
        created.startListening(intent)
    }

    fun stop() {
        recognizer?.stopListening()
        release()
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun Bundle.firstResult(): String? =
        getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private fun errorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se detectó voz"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sin conexión para el reconocimiento de voz"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permiso de micrófono denegado"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El reconocedor de voz está ocupado"
        ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE ->
            "Tu reconocedor de voz no tiene este idioma. Instala el idioma en Ajustes > Voz de Google"
        SpeechRecognizer.ERROR_CLIENT -> "No pude usar el reconocedor de voz. Inténtalo otra vez"
        else -> "Error de reconocimiento de voz ($error)"
    }

    private companion object {
        // SpeechRecognizer constants added in Android 12 (API 31); values are fixed.
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
