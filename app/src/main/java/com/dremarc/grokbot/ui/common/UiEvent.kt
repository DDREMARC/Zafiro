package com.dremarc.grokbot.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

/** One-shot UI messages, shown as snackbars. */
sealed interface UiEvent {
    data class Message(val text: String) : UiEvent

    /** An answer was saved; [spoken] is true when the question came by voice. */
    data class Replied(val messageId: Long, val text: String, val spoken: Boolean) : UiEvent

    /** The request failed; voice mode reads [text] aloud instead of a snackbar only. */
    data class ReplyFailed(val text: String, val spoken: Boolean) : UiEvent
}

/** Builds a ViewModel factory from a lambda, without a DI framework. */
fun <VM : ViewModel> viewModelFactoryOf(build: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = build() as T
    }
