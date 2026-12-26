package com.codeoxy.kicktv.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.data.sync.JoinMode
import com.codeoxy.kicktv.data.sync.JoinResult
import com.codeoxy.kicktv.data.sync.PairingService
import com.codeoxy.kicktv.data.sync.SpaceRepository
import com.codeoxy.kicktv.data.sync.SyncOutcome
import com.codeoxy.kicktv.data.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the viewer is in the one flow this screen has. */
sealed interface SyncStep {
    data object Overview : SyncStep

    /** [message] says what is being waited for; bare dots read as a blank page. */
    data class Working(val message: String) : SyncStep

    /** A code is on screen, waiting to be typed into the other TV. */
    data class ShowingCode(val code: String) : SyncStep

    data class EnteringCode(val mode: JoinMode) : SyncStep

    /**
     * This TV already has favourites, and joining has to say what becomes of
     * them. Asked before the code is typed, not after, so the answer is not
     * a surprise arriving on top of a success.
     */
    data object ChoosingJoinMode : SyncStep

    /** Typing the server address, for a household running its own Worker. */
    data class EditingServer(val draft: String) : SyncStep

    data class Failed(val message: String) : SyncStep
}

data class SyncUiState(
    val joined: Boolean = false,
    val syncId: String? = null,
    val serverUrl: String = "",
    val outcome: SyncOutcome = SyncOutcome.OFF,
    val step: SyncStep = SyncStep.Overview,
)

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val space: SpaceRepository,
    private val pairing: PairingService,
    private val scheduler: SyncScheduler,
) : ViewModel() {

    private val step = MutableStateFlow<SyncStep>(SyncStep.Overview)

    val state: StateFlow<SyncUiState> =
        combine(space.isJoined, space.syncId, space.serverUrl, scheduler.lastOutcome, step) {
                joined, syncId, url, outcome, currentStep ->
            SyncUiState(joined, syncId, url, outcome, currentStep)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SyncUiState())

    fun createSpace() = working("Alan oluşturuluyor") {
        space.create()
        scheduler.syncNow()
        SyncStep.Overview
    }

    fun addDevice() = working("Kod hazırlanıyor") {
        val code = pairing.offerCode()
        if (code == null) {
            SyncStep.Failed("Kod oluşturulamadı. Sunucuya ulaşılamıyor.")
        } else {
            SyncStep.ShowingCode(code)
        }
    }

    /**
     * Asks what to do with this TV's own list first, and skips the question
     * when there is nothing to lose.
     */
    fun startJoin() = working("Hazırlanıyor") {
        if (pairing.hasLocalDataToKeep()) {
            SyncStep.ChoosingJoinMode
        } else {
            SyncStep.EnteringCode(JoinMode.MERGE)
        }
    }

    fun chooseJoinMode(mode: JoinMode) {
        step.value = SyncStep.EnteringCode(mode)
    }

    fun submitCode(code: String, mode: JoinMode) = working("Alana katılınıyor") {
        when (pairing.join(code, mode)) {
            JoinResult.Joined -> {
                scheduler.syncNow()
                SyncStep.Overview
            }
            JoinResult.NoSuchCode -> SyncStep.Failed("Böyle bir kod yok ya da süresi doldu.")
            JoinResult.WrongCode -> SyncStep.Failed("Kod bu alanı açmadı. Karakterleri kontrol et.")
            JoinResult.Failed -> SyncStep.Failed("Sunucuya ulaşılamadı.")
        }
    }

    fun leaveSpace() = working("Alandan çıkılıyor") {
        space.forget()
        SyncStep.Overview
    }

    fun editServerUrl() {
        viewModelScope.launch { step.value = SyncStep.EditingServer(space.currentServerUrl()) }
    }

    fun setServerUrl(url: String) = working("Kaydediliyor") {
        space.setServerUrl(url)
        // The address decides which space the id belongs to, so anything
        // remembered about the old server is now meaningless.
        space.forgetServerState()
        SyncStep.Overview
    }

    fun syncNow() {
        scheduler.syncNow()
    }

    fun back() {
        step.value = SyncStep.Overview
    }

    suspend fun currentServerUrl(): String = space.serverUrl.first()

    private fun working(message: String, block: suspend () -> SyncStep) {
        step.value = SyncStep.Working(message)
        viewModelScope.launch { step.value = block() }
    }
}
