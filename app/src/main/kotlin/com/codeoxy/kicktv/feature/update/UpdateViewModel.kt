package com.codeoxy.kicktv.feature.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.data.update.ApkInstaller
import com.codeoxy.kicktv.data.update.AvailableUpdate
import com.codeoxy.kicktv.data.update.InstallOutcome
import com.codeoxy.kicktv.data.update.UpdateCheck
import com.codeoxy.kicktv.data.update.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState

    /** Only ever reached from a manual check — a silent launch check returns to [Idle]. */
    data object UpToDate : UpdateUiState

    /**
     * The check itself did not work — no network, or the endpoint refused us.
     * Only ever reached from a manual check, same as [UpToDate]: reporting a
     * failure as "you are up to date" is how an update that existed went
     * unnoticed for a day.
     */
    data object CheckFailed : UpdateUiState

    data class Available(val update: AvailableUpdate) : UpdateUiState

    /** A debug build; there is nothing this could install. */
    data object NotForThisBuild : UpdateUiState
    data class Downloading(val progress: Float) : UpdateUiState

    /** Handed off to the system installer; the prompt is the user's to accept. */
    data object AwaitingConfirmation : UpdateUiState

    data class NeedsPermission(val message: String) : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updateRepository: UpdateRepository,
    private val apkInstaller: ApkInstaller,
) : ViewModel() {

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state

    val installedVersionName: String = updateRepository.installedVersionName

    // Once per process. A dialog that reappears every time the user passes
    // back through Home would be worse than missing a release by one session.
    private var launchCheckDone = false

    fun checkOnLaunch() {
        if (!updateRepository.updatesSupported) return
        if (launchCheckDone) return
        launchCheckDone = true
        startCheck(announceUpToDate = false)
    }

    fun checkNow() = startCheck(announceUpToDate = true)

    fun startDownload() {
        val update = (_state.value as? UpdateUiState.Available)?.update ?: return
        viewModelScope.launch {
            _state.value = UpdateUiState.Downloading(0f)
            val outcome = apkInstaller.downloadAndInstall(update) { progress ->
                _state.value = UpdateUiState.Downloading(progress)
            }
            _state.value = when (outcome) {
                InstallOutcome.HandedToSystem -> UpdateUiState.AwaitingConfirmation
                InstallOutcome.NeedsUnknownSourcesPermission -> UpdateUiState.NeedsPermission(
                    "Kurulum için bu uygulamaya \"bilinmeyen kaynaklardan yükleme\" izni vermen gerekiyor.",
                )
                is InstallOutcome.Failed -> UpdateUiState.Failed("Güncelleme indirilemedi.")
            }
        }
    }

    fun openPermissionSettings() {
        if (!apkInstaller.openUnknownSourcesSettings()) {
            // Stripped TV firmware sometimes has no reachable settings screen
            // for this, so the only honest thing left is to say so.
            _state.value = UpdateUiState.Failed(
                "Bu cihazda izin ekranı açılamadı. Ayarlar > Güvenlik bölümünden bilinmeyen " +
                    "kaynaklara izin verip tekrar dene.",
            )
        }
    }

    fun dismiss() {
        _state.value = UpdateUiState.Idle
    }

    private fun startCheck(announceUpToDate: Boolean) {
        if (_state.value is UpdateUiState.Checking || _state.value is UpdateUiState.Downloading) return
        viewModelScope.launch {
            _state.value = UpdateUiState.Checking
            _state.value = when (val result = updateRepository.checkForUpdate()) {
                is UpdateCheck.Available -> UpdateUiState.Available(result.update)
                UpdateCheck.UpToDate -> if (announceUpToDate) UpdateUiState.UpToDate else UpdateUiState.Idle
                UpdateCheck.Failed -> if (announceUpToDate) UpdateUiState.CheckFailed else UpdateUiState.Idle
                UpdateCheck.NotForThisBuild -> UpdateUiState.NotForThisBuild
            }
        }
    }
}
