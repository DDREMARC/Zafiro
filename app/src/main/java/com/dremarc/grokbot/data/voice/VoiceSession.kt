package com.dremarc.grokbot.data.voice

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VoicePhase { Idle, Listening, Thinking, Speaking }

data class VoiceState(
    val phase: VoicePhase = VoicePhase.Idle,
    /** Microphone loudness 0..1 while listening (drives the orb animation). */
    val level: Float = 0f,
    /** What the recogniser has heard so far. */
    val partial: String = "",
    /** Hands-free loop: listen -> answer -> speak -> listen again. */
    val conversation: Boolean = false,
)

/**
 * Glue between speech recognition and text-to-speech for a hands-free conversation.
 * Main thread only. The caller must hold RECORD_AUDIO before calling [listen].
 */
class VoiceSession(
    context: Context,
    private val scope: CoroutineScope,
    private val onHeard: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val speech = SpeechInput(context.applicationContext)
    private val tts = TtsController(context.applicationContext)
    private val stateFlow = MutableStateFlow(VoiceState())
    val state: StateFlow<VoiceState> = stateFlow.asStateFlow()

    /** Id of the message being read aloud, for the per-message stop button. */
    val speakingId: StateFlow<String?> = tts.speakingId

    private var silentTries = 0

    init {
        scope.launch {
            tts.finished.collect {
                if (stateFlow.value.phase == VoicePhase.Speaking) {
                    stateFlow.update { it.copy(phase = VoicePhase.Idle) }
                    if (stateFlow.value.conversation) listen()
                }
            }
        }
    }

    fun isRecognitionAvailable(): Boolean = speech.isAvailable()

    fun setConversation(on: Boolean) {
        silentTries = 0
        stateFlow.update { it.copy(conversation = on) }
        if (!on) {
            speech.stop()
            tts.stop()
            stateFlow.update { it.copy(phase = VoicePhase.Idle, level = 0f, partial = "") }
        }
    }

    fun listen() {
        tts.stop()
        stateFlow.update { it.copy(phase = VoicePhase.Listening, level = 0f, partial = "") }
        speech.start(
            onPartialText = { text -> stateFlow.update { it.copy(partial = text) } },
            onFinalText = { text ->
                silentTries = 0
                stateFlow.update { it.copy(phase = VoicePhase.Thinking, partial = text, level = 0f) }
                onHeard(text)
            },
            onFailure = { message ->
                stateFlow.update { it.copy(phase = VoicePhase.Idle, level = 0f) }
                onError(message)
            },
            onFinished = {
                if (stateFlow.value.phase == VoicePhase.Listening) {
                    stateFlow.update { it.copy(phase = VoicePhase.Idle, level = 0f) }
                }
            },
            onLevel = { level -> stateFlow.update { it.copy(level = level) } },
            onNoSpeech = {
                // In conversation mode give one more chance, then stop listening quietly.
                silentTries++
                if (stateFlow.value.conversation && silentTries < MAX_SILENT_TRIES) {
                    scope.launch { listen() }
                } else {
                    stateFlow.update { it.copy(phase = VoicePhase.Idle, level = 0f, conversation = false) }
                    silentTries = 0
                }
            },
        )
    }

    fun stopListening() {
        speech.stop()
        stateFlow.update { it.copy(phase = VoicePhase.Idle, level = 0f) }
    }

    /** Claude is working on the answer. */
    fun thinking() {
        stateFlow.update { it.copy(phase = VoicePhase.Thinking, level = 0f) }
    }

    fun speak(id: String, text: String) {
        stateFlow.update { it.copy(phase = VoicePhase.Speaking, level = 0f) }
        tts.speak(id, text)
    }

    /** Read one message aloud from its button, outside conversation mode. */
    fun read(messageId: Long, text: String) {
        tts.speak(messageId, text)
    }

    fun stopSpeaking() {
        tts.stop()
        if (stateFlow.value.phase == VoicePhase.Speaking) {
            stateFlow.update { it.copy(phase = VoicePhase.Idle) }
        }
    }

    /** Nothing to say (e.g. the request failed): go back to listening in conversation mode. */
    fun idle() {
        stateFlow.update { it.copy(phase = VoicePhase.Idle, level = 0f) }
        if (stateFlow.value.conversation) listen()
    }

    fun release() {
        speech.release()
        tts.shutdown()
    }

    private companion object {
        const val MAX_SILENT_TRIES = 2
    }
}
