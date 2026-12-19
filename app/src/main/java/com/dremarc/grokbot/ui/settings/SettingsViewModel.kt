package com.dremarc.grokbot.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dremarc.grokbot.BuildConfig
import com.dremarc.grokbot.data.update.AppUpdater
import com.dremarc.grokbot.data.update.ReleaseInfo
import kotlinx.coroutines.launch
import java.io.File
import com.dremarc.grokbot.data.settings.EncryptedSettingsStore
import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.repository.SettingsRepository
import com.dremarc.grokbot.ui.common.UiEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.receiveAsFlow

/** Holds an editable copy of the settings; nothing is persisted until [save]. */
/** Where the "Buscar actualización" flow is. */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateUiState
    /** Android must first allow Zafiro to install apps; the APK is already downloaded. */
    data class NeedsPermission(val release: ReleaseInfo, val apk: File) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apk: File) : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
}

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val updater: AppUpdater? = null,
) : ViewModel() {

    private val updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateStatus: StateFlow<UpdateUiState> = updateState.asStateFlow()
    val currentVersion: String = BuildConfig.VERSION_NAME

    fun checkForUpdate() {
        val updater = updater ?: return
        if (updateState.value is UpdateUiState.Checking || updateState.value is UpdateUiState.Downloading) return
        updateState.value = UpdateUiState.Checking
        viewModelScope.launch {
            updateState.value = when (val result = updater.check()) {
                AppUpdater.Check.UpToDate -> UpdateUiState.UpToDate
                is AppUpdater.Check.Available -> UpdateUiState.Available(result.release)
                is AppUpdater.Check.Failed -> UpdateUiState.Failed(result.message)
            }
        }
    }

    fun downloadAndInstall(release: ReleaseInfo) {
        val updater = updater ?: return
        updateState.value = UpdateUiState.Downloading(release, 0f)
        viewModelScope.launch {
            try {
                val apk = updater.download(release) { progress ->
                    updateState.value = UpdateUiState.Downloading(release, progress)
                }
                installOrAsk(release, apk)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                updateState.value = UpdateUiState.Failed("No se pudo descargar: ${e.message ?: "error"}")
            }
        }
    }

    /** Called again when the user comes back from the "install unknown apps" screen. */
    fun retryInstall() {
        when (val current = updateState.value) {
            is UpdateUiState.NeedsPermission -> installOrAsk(current.release, current.apk, askAgain = false)
            is UpdateUiState.ReadyToInstall -> installOrAsk(current.release, current.apk)
            else -> Unit
        }
    }

    /** On resume: if the user just granted the permission, open the installer now. */
    fun retryInstallIfAllowed() {
        val current = updateState.value
        if (current is UpdateUiState.NeedsPermission && updater?.canInstall() == true) {
            installOrAsk(current.release, current.apk)
        }
    }

    fun openInstallPermission() {
        runCatching { updater?.openInstallPermissionSettings() }
    }

    private fun installOrAsk(release: ReleaseInfo, apk: File, askAgain: Boolean = true) {
        val updater = updater ?: return
        if (updater.canInstall()) {
            updateState.value = UpdateUiState.ReadyToInstall(release, apk)
            runCatching { updater.install(apk) }
                .onFailure { updateState.value = UpdateUiState.Failed("No se pudo abrir el instalador de Android.") }
        } else {
            updateState.value = UpdateUiState.NeedsPermission(release, apk)
            if (askAgain) runCatching { updater.openInstallPermissionSettings() }
        }
    }


    private val editing = MutableStateFlow(settings.settings.value)
    val draft: StateFlow<AppSettings> = editing.asStateFlow()

    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    fun edit(transform: (AppSettings) -> AppSettings) {
        editing.update(transform)
    }

    fun restoreDefaultPrompt() {
        editing.update { it.copy(systemPrompt = AppSettings.DEFAULT_SYSTEM_PROMPT) }
    }

    fun regenerateBridgeToken() {
        val token = EncryptedSettingsStore.newBridgeToken()
        editing.update { it.copy(bridgeToken = token) }
        // Saved at once: the old token must stop working now.
        settings.save(settings.settings.value.copy(bridgeToken = token))
        events.trySend(UiEvent.Message("Clave cambiada. Actualízala en tu laptop."))
    }

    fun save() {
        settings.save(editing.value)
        events.trySend(UiEvent.Message("Ajustes guardados"))
    }
}
