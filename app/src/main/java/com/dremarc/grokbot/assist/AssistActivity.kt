package com.dremarc.grokbot.assist

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.grokbot.GrokBotApplication
import com.dremarc.grokbot.MainActivity
import com.dremarc.grokbot.data.voice.VoiceCommand
import com.dremarc.grokbot.data.voice.VoiceCommandParser
import com.dremarc.grokbot.data.voice.VoicePhase
import com.dremarc.grokbot.data.voice.VoiceSession
import com.dremarc.grokbot.ui.chat.components.MarkdownText
import com.dremarc.grokbot.ui.common.viewModelFactoryOf
import com.dremarc.grokbot.ui.components.ZafiroOrb
import com.dremarc.grokbot.ui.theme.GrokBotTheme

/**
 * Quick assistant shown over any app when Zafiro is the phone's digital assistant
 * (long press on home or power, like Gemini). It starts listening right away.
 */
class AssistActivity : ComponentActivity() {

    private val container by lazy { (application as GrokBotApplication).container }
    private val viewModel: AssistViewModel by viewModels { viewModelFactoryOf { AssistViewModel(container) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialQuery = intent?.getStringExtra(EXTRA_QUERY)
        // Consume the query so a later recreate() does not ask it twice.
        intent?.removeExtra(EXTRA_QUERY)
        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
            GrokBotTheme(darkTheme = settings.darkTheme) {
                AssistOverlay(
                    viewModel = viewModel,
                    initialQuery = initialQuery,
                    onDismiss = { finish() },
                    onOpenApp = { conversationId ->
                        container.openConversationRequest.value = conversationId
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        )
                        finish()
                    },
                )
            }
        }
    }

    /** Long press again while open: start over (listen again, or answer the new query). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    companion object {
        const val EXTRA_QUERY = "com.dremarc.grokbot.extra.QUERY"
        const val EXTRA_FROM_SESSION = "com.dremarc.grokbot.extra.FROM_SESSION"
    }
}

@Composable
private fun AssistOverlay(
    viewModel: AssistViewModel,
    initialQuery: String?,
    onDismiss: () -> Unit,
    onOpenApp: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    var voiceError by remember { mutableStateOf<String?>(null) }

    val heardRef = remember { mutableStateOf<(String) -> Unit>({}) }
    val voice = remember {
        VoiceSession(
            context = context.applicationContext,
            scope = scope,
            onHeard = { heardRef.value(it) },
            onError = { voiceError = it },
        )
    }
    val voiceState by voice.state.collectAsStateWithLifecycle()

    SideEffect {
        heardRef.value = { heard ->
            when (val command = VoiceCommandParser.parse(heard)) {
                VoiceCommand.ExitConversation, VoiceCommand.StopSpeaking -> onDismiss()
                VoiceCommand.NewChat -> onOpenApp(null)
                is VoiceCommand.WebSearch -> viewModel.ask(command.query)
                is VoiceCommand.Ask -> if (command.text.isBlank()) voice.idle() else viewModel.ask(command.text)
            }
        }
    }

    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice.listen() else typing = true
    }

    fun listen() {
        voiceError = null
        typing = false
        if (hasMic()) voice.listen() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Open listening (or answer the question that came through the MCP bridge).
    LaunchedEffect(Unit) {
        if (!initialQuery.isNullOrBlank()) viewModel.ask(initialQuery) else listen()
    }

    LaunchedEffect(viewModel) {
        viewModel.repliesToSpeak.collect { reply ->
            // If Zafiro asked something back, keep listening after it speaks.
            voice.setConversation(reply.text.trimEnd().endsWith("?"))
            voice.speak(reply.id, reply.text)
        }
    }

    LaunchedEffect(state.isAnswering) {
        if (state.isAnswering) voice.thinking()
    }

    DisposableEffect(Unit) { onDispose { voice.release() } }

    val phase = when {
        state.isAnswering && voiceState.phase != VoicePhase.Speaking -> VoicePhase.Thinking
        else -> voiceState.phase
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = true,
            enter = fadeIn() + slideInVertically { it / 2 },
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(12.dp)
                    .fillMaxWidth()
                    // Taps inside the card must not dismiss it.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ZafiroOrb(
                            size = 56.dp,
                            phase = phase,
                            level = voiceState.level,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { if (voiceState.phase == VoicePhase.Speaking) voice.stopSpeaking() else listen() },
                            ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (phase) {
                                    VoicePhase.Listening -> "Te escucho…"
                                    VoicePhase.Thinking -> "Pensando…"
                                    VoicePhase.Speaking -> "Zafiro"
                                    VoicePhase.Idle -> "¿En qué te ayudo?"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val subtitle = when {
                                voiceState.phase == VoicePhase.Listening && voiceState.partial.isNotBlank() -> voiceState.partial
                                state.question.isNotBlank() -> state.question
                                else -> "Habla o escribe. Puedo poner música, preparar mensajes, alarmas…"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                            )
                        }
                    }

                    state.actions.forEach { action ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(action.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    val message = state.error ?: voiceError
                    if (state.answer.isNotBlank()) {
                        Box(modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                            MarkdownText(text = state.answer)
                        }
                    } else if (message != null) {
                        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (typing) {
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { typed = it },
                            placeholder = { Text("Escribe tu pregunta") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                viewModel.ask(typed)
                                typed = ""
                            }),
                            trailingIcon = {
                                IconButton(onClick = {
                                    viewModel.ask(typed)
                                    typed = ""
                                }) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar") }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onOpenApp(state.conversationId) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Abrir en Zafiro", modifier = Modifier.padding(start = 6.dp))
                        }
                        Box(modifier = Modifier.weight(1f))
                        IconButton(onClick = { typing = !typing }) {
                            Icon(Icons.Filled.Keyboard, contentDescription = "Escribir")
                        }
                        FilledTonalIconButton(onClick = { listen() }) {
                            Icon(Icons.Filled.Mic, contentDescription = "Hablar")
                        }
                    }
                    if (state.isAnswering) {
                        Text(
                            "Toca fuera para cerrar. Lo que hables queda guardado en tus chats.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
