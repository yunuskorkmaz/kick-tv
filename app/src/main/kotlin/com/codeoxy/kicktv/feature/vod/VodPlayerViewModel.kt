package com.codeoxy.kicktv.feature.vod

import androidx.lifecycle.ViewModel
import androidx.media3.datasource.HttpDataSource
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.settings.SettingsRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import com.codeoxy.kicktv.data.sync.SyncScheduler
import com.codeoxy.kicktv.data.videos.VideoSource
import com.codeoxy.kicktv.data.videos.VideoSourceResult
import com.codeoxy.kicktv.data.videos.VideosRepository
import com.codeoxy.kicktv.di.SyncScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VodPlayerViewModel @Inject constructor(
    private val repository: VideosRepository,
    private val positions: PlaybackPositionsRepository,
    val httpDataSourceFactory: HttpDataSource.Factory,
    settingsRepository: SettingsRepository,
    private val syncScheduler: SyncScheduler,
    @SyncScope private val appScope: CoroutineScope,
) : ViewModel() {

    /** Resolution ceiling from Ayarlar; null means "let the player choose". */
    val maxVideoHeight: StateFlow<Int?> = settingsRepository.settings
        .map { it.maxVideoQuality.maxHeight }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)


    private val _state = MutableStateFlow<UiState<VideoSource>>(UiState.Loading)
    val state: StateFlow<UiState<VideoSource>> = _state

    /**
     * Where to start this recording, resolved before the player is built.
     * Zero means the beginning — which is most of the time, since only a long
     * recording left part-way through is worth resuming.
     */
    private val _resumePositionMs = MutableStateFlow(0L)
    val resumePositionMs: StateFlow<Long> = _resumePositionMs

    // Held here rather than in the screen: the player screen leaves composition
    // while the new address loads, and anything remembered there would reset.
    private var refreshedAfterExpiry = false

    fun load(uuid: String) {
        refreshedAfterExpiry = false
        viewModelScope.launch {
            _state.value = UiState.Loading
            // Pull before reading the resume point: the other TV may have
            // pushed while this one was on the profile or in the player queue.
            runCatching { syncScheduler.awaitSync() }
            _resumePositionMs.value = positions.positionFor(uuid)
            _state.value = resolve(uuid)
        }
    }

    /**
     * The master playlist's token ran out mid-session (the player was refused
     * with a 403). Fetches a fresh address and carries on from [positionMs].
     * Allowed once per [load]: a second refusal means something other than an
     * expired token, and the caller should show the error.
     *
     * @return false when the one refresh is already spent.
     */
    fun refreshExpiredSource(uuid: String, positionMs: Long): Boolean {
        if (refreshedAfterExpiry) return false
        refreshedAfterExpiry = true
        viewModelScope.launch {
            _state.value = UiState.Loading
            _resumePositionMs.value = positionMs
            _state.value = resolve(uuid)
        }
        return true
    }

    private suspend fun resolve(uuid: String): UiState<VideoSource> =
        when (val result = repository.getVideoSource(uuid)) {
            is VideoSourceResult.Playable -> UiState.Success(result.source)
            VideoSourceResult.SubscribersOnly -> UiState.Error("Bu yayın abonelere özel")
            VideoSourceResult.Failed -> UiState.Error("Yayın kaydı yüklenemedi")
        }

    /**
     * Written while the recording plays rather than only when the screen
     * closes: the ViewModel's scope dies with the screen, and a save started
     * on the way out is not guaranteed to finish.
     */
    fun rememberPosition(uuid: String, positionMs: Long, durationMs: Long) {
        viewModelScope.launch {
            runCatching { positions.remember(uuid, positionMs, durationMs) }
        }
    }

    fun forgetPosition(uuid: String) {
        viewModelScope.launch {
            runCatching { positions.forget(uuid) }
        }
    }

    /**
     * Persist this position and push it to the other TVs right away, skipping
     * the usual sync debounce. Called at the moments a viewer's place should
     * propagate immediately: pausing, closing the screen, and a coarse
     * checkpoint while a long recording keeps playing.
     *
     * Runs on the application scope, not [viewModelScope]: the close case fires
     * from the screen's `onDispose`, exactly when the ViewModel scope is being
     * cancelled, so a write (and the push after it) started there could be
     * dropped half-done.
     */
    fun syncPositionNow(uuid: String, positionMs: Long, durationMs: Long) {
        appScope.launch {
            runCatching { positions.remember(uuid, positionMs, durationMs) }
            // awaitSync, not flushNow: wait until the upload finishes so a
            // viewer who immediately walks to the other TV does not arrive
            // before the blob landed. The store-watcher's debounced job cannot
            // cancel this — awaitSync takes the same mutex directly.
            runCatching { syncScheduler.awaitSync() }
        }
    }
}
