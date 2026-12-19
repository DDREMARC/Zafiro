package com.dremarc.grokbot.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.grokbot.assist.AssistantRole
import com.dremarc.grokbot.ui.common.copyToClipboard
import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.ui.common.UiEvent

private val MODEL_SUGGESTIONS = listOf("claude-sonnet-5-5", "claude-haiku-5-5")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            if (event is UiEvent.Message) snackbarHostState.showSnackbar(event.text)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Anthropic", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = draft.apiKey,
                onValueChange = { value -> viewModel.edit { it.copy(apiKey = value) } },
                label = { Text("API key") },
                placeholder = { Text("sk-ant-…") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showKey) "Ocultar" else "Mostrar",
                        )
                    }
                },
                supportingText = {
                    Text("Se guarda cifrada en este dispositivo. Nunca se incluye en la app.")
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = draft.model,
                onValueChange = { value -> viewModel.edit { it.copy(model = value) } },
                label = { Text("ID del modelo") },
                singleLine = true,
                supportingText = { Text("Por defecto: ${AppSettings.DEFAULT_MODEL}") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                MODEL_SUGGESTIONS.forEach { model ->
                    FilterChip(
                        selected = draft.model == model,
                        onClick = { viewModel.edit { it.copy(model = model) } },
                        label = { Text(model) },
                    )
                }
            }

            OutlinedTextField(
                value = draft.systemPrompt,
                onValueChange = { value -> viewModel.edit { it.copy(systemPrompt = value) } },
                label = { Text("Prompt del sistema (personalidad)") },
                minLines = 4,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = { viewModel.restoreDefaultPrompt() }) {
                Text("Restaurar personalidad por defecto")
            }

            HorizontalDivider()

            SwitchRow(
                title = "Búsqueda web activada por defecto",
                checked = draft.webSearchEnabled,
                onCheckedChange = { value -> viewModel.edit { it.copy(webSearchEnabled = value) } },
            )
            SwitchRow(
                title = "Tema oscuro",
                checked = draft.darkTheme,
                onCheckedChange = { value -> viewModel.edit { it.copy(darkTheme = value) } },
            )

            HorizontalDivider()
            Text("Voz", style = MaterialTheme.typography.titleMedium)
            SwitchRow(
                title = "Leer cada respuesta en voz alta",
                subtitle = "En el modo conversación (icono de auriculares) siempre se leen.",
                checked = draft.autoSpeak,
                onCheckedChange = { value -> viewModel.edit { it.copy(autoSpeak = value) } },
            )

            HorizontalDivider()
            Text("Acciones en el teléfono", style = MaterialTheme.typography.titleMedium)
            SwitchRow(
                title = "Dejar que Zafiro use el teléfono",
                subtitle = "WhatsApp, SMS, música, alarmas, apps, mapa, linterna… Los mensajes nunca se envían solos: tú pulsas enviar.",
                checked = draft.deviceActionsEnabled,
                onCheckedChange = { value -> viewModel.edit { it.copy(deviceActionsEnabled = value) } },
            )
            PermissionRow(
                title = "Leer contactos",
                subtitle = "Para escribir a alguien por su nombre (\"manda un WhatsApp a Ana\").",
                permission = Manifest.permission.READ_CONTACTS,
            )

            HorizontalDivider()
            AssistantSection()

            HorizontalDivider()
            Text("Conexión con Claude Code (MCP)", style = MaterialTheme.typography.titleMedium)
            Text(
                "El servidor MCP de la carpeta mcp/ del proyecto usa esta clave para pedirle acciones a Zafiro " +
                    "desde tu laptop. No la compartas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = draft.bridgeToken,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { copyToClipboard(context, draft.bridgeToken) }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar clave")
                }
            }
            TextButton(onClick = { viewModel.regenerateBridgeToken() }) {
                Text("Cambiar la clave")
            }

            HorizontalDivider()
            UpdateSection(viewModel)

            Button(
                onClick = { viewModel.save() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Guardar")
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, permission: String) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) {
            Text("Activado", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        } else {
            OutlinedButton(onClick = { launcher.launch(permission) }) { Text("Permitir") }
        }
    }
}

/** Explains how to make Zafiro the phone's digital assistant (instead of Gemini). */
@Composable
private fun AssistantSection() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAssistant by remember { mutableStateOf(AssistantRole.isZafiroAssistant(context)) }
    // Re-check when coming back from the system settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) isAssistant = AssistantRole.isZafiroAssistant(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Text("Asistente del teléfono", style = MaterialTheme.typography.titleMedium)
    Text(
        text = if (isAssistant) {
            "Zafiro es tu asistente digital. Mantén pulsado el botón de inicio (o el de encendido, según tu teléfono) para hablarle."
        } else {
            "Pon a Zafiro en lugar de Gemini: en el ajuste que se abre, entra en \"Asistente digital\" (o \"App de asistente\") y elige Z4firo. " +
                "Luego mantén pulsado el botón de inicio para hablarle."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!isAssistant) {
        Button(onClick = { AssistantRole.openSettings(context) }, modifier = Modifier.fillMaxWidth()) {
            Text("Abrir ajustes de asistente")
        }
    }
}

/** "Buscar actualización": checks GitHub, downloads the APK and opens Android's installer. */
@Composable
private fun UpdateSection(viewModel: SettingsViewModel) {
    val state by viewModel.updateStatus.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    // Coming back from "Instalar apps desconocidas": try the install again.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.retryInstallIfAllowed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Text("Actualizaciones", style = MaterialTheme.typography.titleMedium)
    Text(
        "Versión instalada: ${viewModel.currentVersion}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when (val current = state) {
        UpdateUiState.Idle -> Unit
        UpdateUiState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Buscando en GitHub…", modifier = Modifier.padding(start = 10.dp))
        }
        UpdateUiState.UpToDate -> Text("Ya tienes la última versión.", color = MaterialTheme.colorScheme.primary)
        is UpdateUiState.Available -> {
            Text("Hay una versión nueva: ${current.release.version}", style = MaterialTheme.typography.titleSmall)
            if (current.release.notes.isNotBlank()) {
                Text(
                    current.release.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6,
                )
            }
            Button(onClick = { viewModel.downloadAndInstall(current.release) }, modifier = Modifier.fillMaxWidth()) {
                Text("Descargar e instalar")
            }
        }
        is UpdateUiState.Downloading -> {
            Text("Descargando la versión ${current.release.version}…")
            LinearProgressIndicator(progress = { current.progress }, modifier = Modifier.fillMaxWidth())
        }
        is UpdateUiState.NeedsPermission -> {
            Text(
                "Android pide que permitas a Zafiro instalar apps. Activa \"Permitir de esta fuente\" y vuelve aquí.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { viewModel.openInstallPermission() }, modifier = Modifier.fillMaxWidth()) {
                Text("Dar permiso")
            }
        }
        is UpdateUiState.ReadyToInstall -> {
            Text(
                "Confirma en la pantalla de Android. Si dice \"App no instalada\", desinstala Zafiro una vez " +
                    "y vuelve a instalarlo: pasa solo la primera vez que cambia la firma.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { viewModel.retryInstall() }, modifier = Modifier.fillMaxWidth()) {
                Text("Abrir el instalador otra vez")
            }
        }
        is UpdateUiState.Failed -> Text(current.message, color = MaterialTheme.colorScheme.error)
    }
    val busy = state is UpdateUiState.Checking || state is UpdateUiState.Downloading
    if (state !is UpdateUiState.Available) {
        OutlinedButton(onClick = { viewModel.checkForUpdate() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Buscar actualización")
        }
    }
}
