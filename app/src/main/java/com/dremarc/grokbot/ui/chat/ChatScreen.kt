package com.dremarc.grokbot.ui.chat

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.HeadsetOff
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.grokbot.data.voice.SpeechInput
import com.dremarc.grokbot.data.voice.VoiceCommand
import com.dremarc.grokbot.data.voice.VoiceCommandParser
import com.dremarc.grokbot.data.voice.VoicePhase
import com.dremarc.grokbot.data.voice.VoiceSession
import com.dremarc.grokbot.data.voice.VoiceState
import com.dremarc.grokbot.domain.model.Conversation
import com.dremarc.grokbot.domain.model.Role
import com.dremarc.grokbot.ui.chat.components.AssistantMessage
import com.dremarc.grokbot.ui.chat.components.Composer
import com.dremarc.grokbot.ui.chat.components.ConversationDrawer
import com.dremarc.grokbot.ui.chat.components.DeleteDialog
import com.dremarc.grokbot.ui.chat.components.RenameDialog
import com.dremarc.grokbot.ui.chat.components.UserMessage
import com.dremarc.grokbot.ui.chat.components.VoicePanel
import com.dremarc.grokbot.ui.common.UiEvent
import com.dremarc.grokbot.ui.components.ZafiroOrb
import com.dremarc.grokbot.ui.theme.gradientTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    openConversationRequest: MutableStateFlow<String?>,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var listening by remember { mutableStateOf(false) }
    var micLevel by remember { mutableStateOf(0f) }
    var draftBeforeSpeech by remember { mutableStateOf("") }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSavePath by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var deleteTarget by remember { mutableStateOf<Conversation?>(null) }

    // Dictation into the text box (mic button) uses its own recogniser.
    val speech = remember { SpeechInput(context.applicationContext) }

    // Hands-free conversation mode: listen -> answer -> read aloud -> listen again.
    val heardRef = remember { mutableStateOf<(String) -> Unit>({}) }
    val voice = remember {
        VoiceSession(
            context = context.applicationContext,
            scope = scope,
            onHeard = { heard -> heardRef.value(heard) },
            onError = { message -> viewModel.notify(message) },
        )
    }
    val voiceState by voice.state.collectAsStateWithLifecycle()
    val speakingId by voice.speakingId.collectAsStateWithLifecycle()

    fun handleHeard(heard: String) {
        when (val command = VoiceCommandParser.parse(heard)) {
            VoiceCommand.NewChat -> {
                viewModel.newChat()
                voice.speak("cmd", "Listo, empezamos un chat nuevo.")
            }
            VoiceCommand.StopSpeaking -> voice.idle()
            VoiceCommand.ExitConversation -> {
                voice.speak("bye", "Hasta luego.")
                voice.setConversation(false)
            }
            is VoiceCommand.WebSearch -> {
                voice.thinking()
                viewModel.sendText(command.query, spoken = true, webSearch = true)
            }
            is VoiceCommand.Ask -> {
                if (command.text.isBlank()) {
                    voice.idle()
                } else {
                    voice.thinking()
                    viewModel.sendText(command.text, spoken = true)
                }
            }
        }
    }

    // VoiceSession is created once, so route its callback through the latest handler.
    SideEffect { heardRef.value = ::handleHeard }

    DisposableEffect(Unit) {
        onDispose {
            speech.release()
            voice.release()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.Replied -> when {
                    // Conversation mode: read it and then listen again.
                    voice.state.value.conversation -> voice.speak(event.messageId.toString(), event.text)
                    // "Leer respuestas en voz alta" setting.
                    viewModel.uiState.value.autoSpeak -> voice.read(event.messageId, event.text)
                }
                is UiEvent.ReplyFailed -> {
                    if (voice.state.value.conversation) voice.speak("error", event.text)
                }
            }
        }
    }

    // The assistant overlay can ask the chat to open the conversation it just created.
    LaunchedEffect(openConversationRequest) {
        openConversationRequest.collect { id ->
            if (id != null) {
                viewModel.selectConversation(id)
                openConversationRequest.value = null
            }
        }
    }

    // Keep the newest content visible while streaming unless the user scrolled far up.
    LaunchedEffect(state.messages.size, state.streamingText?.length, state.isGeneratingImage, state.toolActivity.size) {
        if (listState.firstVisibleItemIndex < 3) listState.animateScrollToItem(0)
    }

    // Speech-to-text: the recognised text is appended to whatever was typed before.
    fun startListening() {
        val base = state.draft
        draftBeforeSpeech = if (base.isBlank()) "" else base.trimEnd() + " "
        listening = true
        speech.start(
            onPartialText = { viewModel.onDraftChange(draftBeforeSpeech + it) },
            onFinalText = { viewModel.onDraftChange(draftBeforeSpeech + it) },
            onFailure = { message ->
                listening = false
                viewModel.notify(message)
            },
            onFinished = {
                listening = false
                micLevel = 0f
            },
            onLevel = { micLevel = it },
        )
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    var micPermissionFor by remember { mutableStateOf(MicUse.Dictation) }

    fun startConversation() {
        voice.setConversation(true)
        voice.listen()
    }

    val requestMicPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        when {
            !granted -> viewModel.notify("Permiso de micrófono denegado")
            micPermissionFor == MicUse.Conversation -> startConversation()
            else -> startListening()
        }
    }

    fun onMicClick() {
        if (listening) {
            speech.stop()
            listening = false
            micLevel = 0f
            return
        }
        if (!speech.isAvailable()) {
            viewModel.notify("Reconocimiento de voz no disponible en este dispositivo")
            return
        }
        if (hasMicPermission()) {
            startListening()
        } else {
            micPermissionFor = MicUse.Dictation
            requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleConversation() {
        if (voiceState.conversation) {
            voice.setConversation(false)
            return
        }
        if (!voice.isRecognitionAvailable()) {
            viewModel.notify("Reconocimiento de voz no disponible en este dispositivo")
            return
        }
        if (listening) {
            speech.stop()
            listening = false
        }
        if (hasMicPermission()) {
            startConversation()
        } else {
            micPermissionFor = MicUse.Conversation
            requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.addAttachment(uri.toString())
    }
    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addAttachment(uri.toString())
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        if (saved && uri != null) viewModel.addAttachment(uri.toString())
    }
    val saveImage = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg"),
    ) { uri ->
        val path = pendingSavePath
        if (uri != null && path != null) viewModel.exportImage(path, uri.toString())
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "photo-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraUri = uri
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            viewModel.notify("No hay ninguna aplicación de cámara disponible")
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ConversationDrawer(
                conversations = state.conversations,
                activeId = state.activeConversationId,
                onNewChat = {
                    viewModel.newChat()
                    scope.launch { drawerState.close() }
                },
                onSelect = { id ->
                    viewModel.selectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onRename = { renameTarget = it },
                onDelete = { deleteTarget = it },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
            )
        },
    ) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        if (state.activeConversationId == null) {
                            Text(
                                text = "Zafiro",
                                style = gradientTitle(MaterialTheme.typography.titleLarge),
                            )
                        } else {
                            Text(
                                text = state.activeTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Abrir conversaciones")
                        }
                    },
                    actions = {
                        IconButton(onClick = { toggleConversation() }) {
                            Icon(
                                imageVector = if (voiceState.conversation) Icons.Filled.HeadsetOff else Icons.Filled.Headset,
                                contentDescription = if (voiceState.conversation) {
                                    "Salir del modo conversación"
                                } else {
                                    "Modo conversación por voz"
                                },
                                tint = if (voiceState.conversation) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                        IconButton(onClick = { viewModel.newChat() }) {
                            Icon(Icons.Filled.EditNote, contentDescription = "Nuevo chat")
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                AnimatedContent(
                    targetState = voiceState.conversation,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 3 }) togetherWith (fadeOut() + slideOutVertically { it / 3 })
                    },
                    label = "bottom",
                ) { conversation ->
                    if (conversation) {
                        VoicePanel(
                            state = voiceState,
                            isStreaming = state.isStreaming,
                            onTapOrb = {
                                // Interrupt Zafiro and speak right away.
                                if (voiceState.phase == VoicePhase.Listening) voice.stopListening() else voice.listen()
                            },
                            onExit = { voice.setConversation(false) },
                        )
                    } else {
                        Composer(
                            draft = state.draft,
                            onDraftChange = viewModel::onDraftChange,
                            attachments = state.attachments,
                            onRemoveAttachment = viewModel::removeAttachment,
                            webSearchEnabled = state.webSearchEnabled,
                            onToggleWebSearch = viewModel::setWebSearch,
                            isStreaming = state.isStreaming,
                            isGeneratingImage = state.isGeneratingImage,
                            isListening = listening,
                            micLevel = micLevel,
                            onAttachGallery = {
                                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onAttachCamera = { launchCamera() },
                            onAttachDocument = {
                                pickDocument.launch(arrayOf("application/pdf", "text/*", "application/json"))
                            },
                            onMicClick = { onMicClick() },
                            onConversationClick = { toggleConversation() },
                            onImageClick = { viewModel.onImageButton() },
                            onSend = { viewModel.send() },
                            onStop = { viewModel.stopGeneration() },
                        )
                    }
                }
            },
        ) { padding ->
            val streamingText = state.streamingText
            if (state.messages.isEmpty() && streamingText == null && !state.isGeneratingImage) {
                EmptyState(
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    voiceState = voiceState,
                    hasApiKey = state.hasApiKey,
                    onOpenSettings = onOpenSettings,
                    onSuggestion = { suggestion ->
                        viewModel.sendText(suggestion.prompt, webSearch = suggestion.webSearch)
                    },
                )
            } else {
                // reverseLayout keeps the newest item anchored at the bottom.
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (state.isGeneratingImage) {
                        item(key = "generating-image") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ZafiroOrb(size = 28.dp, phase = VoicePhase.Thinking)
                                Text("Generando imagen…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (streamingText != null) {
                        item(key = "streaming") {
                            AssistantMessage(
                                text = streamingText,
                                sources = state.streamingSources,
                                imagePath = null,
                                isStreaming = true,
                                isSpeaking = false,
                                toolActivity = state.toolActivity,
                                onSpeak = {},
                                onStopSpeaking = {},
                                onSaveImage = {},
                            )
                        }
                    }
                    items(state.messages.asReversed(), key = { it.id }) { message ->
                        if (message.role == Role.USER) {
                            UserMessage(text = message.text, attachments = message.attachments)
                        } else {
                            AssistantMessage(
                                text = message.text,
                                sources = message.sources,
                                imagePath = message.imagePath,
                                isStreaming = false,
                                isSpeaking = speakingId == message.id.toString(),
                                onSpeak = { voice.read(message.id, message.text) },
                                onStopSpeaking = { voice.stopSpeaking() },
                                onSaveImage = { path ->
                                    pendingSavePath = path
                                    saveImage.launch("zafiro-${message.id}.jpg")
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        RenameDialog(
            initialTitle = target.title,
            onConfirm = { newTitle ->
                viewModel.renameConversation(target.id, newTitle)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { target ->
        DeleteDialog(
            title = target.title,
            onConfirm = {
                viewModel.deleteConversation(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

private enum class MicUse { Dictation, Conversation }

/** Starter ideas on the empty screen; [webSearch] turns search on for that question. */
private data class Suggestion(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val webSearch: Boolean = false,
)

private val SUGGESTIONS = listOf(
    Suggestion(
        "Pon música",
        "para concentrarme",
        "Pon música lo-fi para concentrarme",
        Icons.Filled.MusicNote,
    ),
    Suggestion(
        "Escribe un WhatsApp",
        "y lo dejo listo para enviar",
        "Ayúdame a escribir un WhatsApp para avisar que llego 10 minutos tarde",
        Icons.AutoMirrored.Filled.Chat,
    ),
    Suggestion(
        "Pon una alarma",
        "mañana a las 7:00",
        "Pon una alarma mañana a las 7:00 que diga 'Arriba'",
        Icons.Filled.Alarm,
    ),
    Suggestion(
        "Noticias de hoy",
        "con búsqueda web",
        "¿Cuáles son las noticias de tecnología más importantes de hoy?",
        Icons.Filled.Public,
        webSearch = true,
    ),
)

@Composable
private fun EmptyState(
    modifier: Modifier,
    voiceState: VoiceState,
    hasApiKey: Boolean,
    onOpenSettings: () -> Unit,
    onSuggestion: (Suggestion) -> Unit,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ZafiroOrb(size = 120.dp, phase = voiceState.phase, level = voiceState.level)
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = greeting(),
            style = gradientTitle(MaterialTheme.typography.headlineMedium),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Pregúntame lo que quieras o pídeme algo en tu teléfono: música, mensajes, alarmas, apps…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(28.dp))
        if (!hasApiKey) {
            SetupCard(onOpenSettings = onOpenSettings)
            Spacer(modifier = Modifier.height(20.dp))
        }
        SUGGESTIONS.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { suggestion ->
                    SuggestionCard(
                        suggestion = suggestion,
                        onClick = { onSuggestion(suggestion) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/** Shown on the first run, until an API key is saved in Ajustes. */
@Composable
private fun SetupCard(onOpenSettings: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Para empezar, añade tu API key de Anthropic",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Empieza por \"sk-ant-\". Se guarda cifrada en este teléfono.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onOpenSettings) {
                Text("Abrir Ajustes")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestionCard(
    suggestion: Suggestion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 96.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = suggestion.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(suggestion.title, style = MaterialTheme.typography.titleSmall)
            Text(
                suggestion.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun greeting(): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}
