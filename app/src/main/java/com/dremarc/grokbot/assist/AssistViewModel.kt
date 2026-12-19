package com.dremarc.grokbot.assist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dremarc.grokbot.AppContainer
import com.dremarc.grokbot.domain.model.AppError
import com.dremarc.grokbot.domain.model.ChatException
import com.dremarc.grokbot.domain.model.NewMessage
import com.dremarc.grokbot.domain.model.Role
import com.dremarc.grokbot.domain.model.StreamEvent
import com.dremarc.grokbot.ui.chat.ToolLine
import com.dremarc.grokbot.ui.chat.ToolLines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class AssistUiState(
    val question: String = "",
    val answer: String = "",
    val actions: List<ToolLine> = emptyList(),
    val isAnswering: Boolean = false,
    val error: String? = null,
    /** Conversation where this exchange is saved, to continue it in the app. */
    val conversationId: String? = null,
)

/** A finished answer that the overlay should read aloud. */
data class AssistReply(val id: String, val text: String)

/**
 * Brain of the quick assistant overlay (long press on home). Each question is answered by
 * voice and saved in a normal conversation, so it can be continued in the app.
 */
class AssistViewModel(private val container: AppContainer) : ViewModel() {

    private val state = MutableStateFlow(AssistUiState())
    val uiState: StateFlow<AssistUiState> = state.asStateFlow()

    private val replies = Channel<AssistReply>(Channel.BUFFERED)
    val repliesToSpeak: Flow<AssistReply> = replies.receiveAsFlow()

    private var job: Job? = null

    fun ask(question: String) {
        val text = question.trim()
        if (text.isEmpty() || state.value.isAnswering) return
        val settings = container.settingsRepository.settings.value
        if (settings.apiKey.isBlank()) {
            state.update { it.copy(question = text, error = AppError.MissingApiKey.userMessage) }
            replies.trySend(AssistReply("error", "Primero pega tu API key en los ajustes de Zafiro."))
            return
        }
        state.update { it.copy(question = text, answer = "", actions = emptyList(), isAnswering = true, error = null) }

        job = viewModelScope.launch {
            val conversations = container.conversationRepository
            val conversationId = state.value.conversationId
                ?: conversations.createConversation(title(text)).also { id ->
                    state.update { it.copy(conversationId = id) }
                }
            val history = conversations.getHistory(conversationId)
            conversations.addMessage(NewMessage(conversationId, Role.USER, text, System.currentTimeMillis()))

            val answer = StringBuilder()
            val actions = mutableListOf<ToolLine>()
            var failure: String? = null
            try {
                container.assistantRepository.streamReply(
                    settings = settings,
                    history = history,
                    userText = text,
                    attachments = emptyList(),
                    tools = container.deviceActions.takeIf { settings.deviceActionsEnabled },
                    voiceMode = true,
                ).collect { event ->
                    when (event) {
                        is StreamEvent.TextDelta -> {
                            answer.append(event.text)
                            state.update { it.copy(answer = answer.toString().trim()) }
                        }
                        is StreamEvent.ToolActivity -> {
                            val line = ToolLine(event.label, done = event.result != null, failed = event.isError)
                            val last = actions.lastOrNull()
                            if (line.done && last != null && !last.done && last.label == line.label) {
                                actions[actions.lastIndex] = line
                            } else {
                                actions += line
                            }
                            state.update { it.copy(actions = actions.toList()) }
                        }
                        is StreamEvent.Sources -> Unit
                    }
                }
            } catch (e: ChatException) {
                failure = e.error.userMessage
            } catch (e: IOException) {
                failure = AppError.Network.userMessage
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                failure = AppError.Unknown(e.message ?: "desconocido").userMessage
            } finally {
                withContext(NonCancellable) {
                    val finalText = answer.toString().trim()
                    if (finalText.isNotEmpty() || actions.isNotEmpty()) {
                        runCatching {
                            conversations.addMessage(
                                NewMessage(
                                    conversationId,
                                    Role.ASSISTANT,
                                    ToolLines.format(actions, finalText),
                                    System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                    state.update { it.copy(isAnswering = false, error = failure) }
                    replies.trySend(AssistReply("answer-${System.currentTimeMillis()}", failure ?: finalText))
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    private fun title(text: String): String {
        val clean = text.replace('\n', ' ').trim()
        return if (clean.length > 40) clean.take(40) + "…" else clean
    }
}
