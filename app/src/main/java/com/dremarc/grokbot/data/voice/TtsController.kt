package com.dremarc.grokbot.data.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Read-aloud with [TextToSpeech]. [speakingId] holds the id of the text being read (or null),
 * so the UI can show a stop button; [finished] emits that id when reading ends on its own,
 * which conversation mode uses to start listening again.
 */
class TtsController(context: Context) {

    private val speakingIdState = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = speakingIdState.asStateFlow()

    private val finishedEvents = MutableSharedFlow<String>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val finished: SharedFlow<String> = finishedEvents.asSharedFlow()

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, String>? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.language = pickLocale()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) = chunkEnded(utteranceId, error = false)

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = chunkEnded(utteranceId, error = true)
                    override fun onError(utteranceId: String?, errorCode: Int) = chunkEnded(utteranceId, error = true)
                })
                pending?.let { (id, text) ->
                    pending = null
                    speakNow(id, text)
                }
            }
        }
    }

    fun speak(messageId: Long, text: String) = speak(messageId.toString(), text)

    fun speak(id: String, text: String) {
        val clean = TextForSpeech.clean(text)
        if (clean.isBlank()) {
            finishedEvents.tryEmit(id)
            return
        }
        if (!ready) {
            pending = id to clean
            return
        }
        speakNow(id, clean)
    }

    fun setRate(rate: Float) {
        tts?.setSpeechRate(rate.coerceIn(0.5f, 2f))
    }

    fun stop() {
        pending = null
        tts?.stop()
        speakingIdState.value = null
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun speakNow(id: String, text: String) {
        val engine = tts ?: return
        speakingIdState.value = id
        // Long answers are split: engines refuse texts over getMaxSpeechInputLength().
        val chunks = TextForSpeech.chunks(text, maxOf(500, TextToSpeech.getMaxSpeechInputLength() - 100))
        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utterance = if (index == chunks.lastIndex) "$id$LAST" else "$id#$index"
            engine.speak(chunk, mode, null, utterance)
        }
    }

    private fun chunkEnded(utteranceId: String?, error: Boolean) {
        if (utteranceId == null) return
        val isLast = utteranceId.endsWith(LAST)
        if (!isLast && !error) return
        val id = utteranceId.substringBefore('#').removeSuffix(LAST)
        if (speakingIdState.value == id) speakingIdState.value = null
        finishedEvents.tryEmit(id)
    }

    /** Device language when the engine supports it, otherwise Spanish. */
    private fun pickLocale(): Locale {
        val engine = tts ?: return Locale.getDefault()
        val default = Locale.getDefault()
        val ok = engine.isLanguageAvailable(default) >= TextToSpeech.LANG_AVAILABLE
        return if (ok) default else Locale("es", "ES")
    }

    private companion object {
        const val LAST = "#last"
    }
}
