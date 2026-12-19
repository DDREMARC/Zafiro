package com.dremarc.grokbot.ui.chat.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.grokbot.data.voice.VoicePhase
import com.dremarc.grokbot.data.voice.VoiceState
import com.dremarc.grokbot.ui.components.ZafiroOrb

/** Bottom panel shown in conversation mode instead of the text composer. */
@Composable
fun VoicePanel(
    state: VoiceState,
    isStreaming: Boolean,
    onTapOrb: () -> Unit,
    onExit: () -> Unit,
) {
    val phase = if (isStreaming && state.phase == VoicePhase.Idle) VoicePhase.Thinking else state.phase
    Surface(
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp),
        ) {
            ZafiroOrb(
                size = 112.dp,
                phase = phase,
                level = state.level,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Hablar ahora",
                    onClick = onTapOrb,
                ),
            )
            Text(
                text = when (phase) {
                    VoicePhase.Listening -> "Te escucho…"
                    VoicePhase.Thinking -> "Pensando…"
                    VoicePhase.Speaking -> "Hablando · toca para interrumpir"
                    VoicePhase.Idle -> "Toca el zafiro para hablar"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = state.partial.ifBlank { "Di \"salir\" para terminar o \"nuevo chat\" para empezar de cero." },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 40.dp),
            )
            OutlinedButton(onClick = onExit) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text("Terminar conversación")
            }
        }
    }
}
