package com.dremarc.grokbot.assist

import android.content.Intent
import android.os.Bundle
import android.os.RemoteException
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.dremarc.grokbot.data.voice.RecognizerPicker

/**
 * Android requires every digital assistant to also be a speech recognizer, and when Zafiro
 * becomes the assistant the system makes this service the phone's default recognizer.
 * So it does not recognise anything itself: it forwards every request to the phone's
 * real recognizer (usually Google's), and other apps keep their voice input working.
 */
class ZafiroRecognitionService : RecognitionService() {

    private var delegate: SpeechRecognizer? = null

    override fun onStartListening(recognizerIntent: Intent, listener: Callback) {
        delegate?.destroy()
        val target = RecognizerPicker.pick(this)
        if (target == null) {
            safe { listener.error(SpeechRecognizer.ERROR_CLIENT) }
            return
        }
        val recognizer = SpeechRecognizer.createSpeechRecognizer(this, target)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = safe { listener.readyForSpeech(params ?: Bundle()) }
            override fun onBeginningOfSpeech() = safe { listener.beginningOfSpeech() }
            override fun onRmsChanged(rmsdB: Float) = safe { listener.rmsChanged(rmsdB) }
            override fun onBufferReceived(buffer: ByteArray?) = safe { if (buffer != null) listener.bufferReceived(buffer) }
            override fun onEndOfSpeech() = safe { listener.endOfSpeech() }
            override fun onError(error: Int) = safe { listener.error(error) }
            override fun onResults(results: Bundle?) = safe { listener.results(results ?: Bundle()) }
            override fun onPartialResults(partialResults: Bundle?) = safe { listener.partialResults(partialResults ?: Bundle()) }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        delegate = recognizer
        recognizer.startListening(recognizerIntent)
    }

    override fun onStopListening(listener: Callback) {
        delegate?.stopListening()
    }

    override fun onCancel(listener: Callback) {
        delegate?.cancel()
    }

    override fun onDestroy() {
        delegate?.destroy()
        delegate = null
        super.onDestroy()
    }

    /** The caller may have gone away; that is not our problem to crash on. */
    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (e: RemoteException) {
            // Ignored.
        }
    }
}
