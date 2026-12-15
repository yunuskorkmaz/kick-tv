package com.codeoxy.kicktv.feature.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsRepository
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import com.codeoxy.kicktv.data.sync.SyncScheduler
import com.codeoxy.kicktv.data.videos.Video
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: ChannelsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val clipsRepository: ClipsRepository,
    private val positions: PlaybackPositionsRepository,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<ChannelDetail>>(UiState.Loading)
    val state: StateFlow<UiState<ChannelDetail>> = _state

    // Player overlay reads this so the count stays current without tearing
    // down the playing stream the way a full load() would.
    private val _liveViewerCount = MutableStateFlow<Int?>(null)
    val liveViewerCount: StateFlow<Int?> = _liveViewerCount

    /**
     * The category as of the last poll. Separate from the one in the loaded
     * detail because a broadcaster who moves from one game to another does
     * not restart the stream, so what was read when the player opened stops
     * being true without anything else changing.
     */
    private val _liveCategoryName = MutableStateFlow<String?>(null)
    val liveCategoryName: StateFlow<String?> = _liveCategoryName

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite

    // null while loading; a tab is hidden by staying null forever when the
    // underlying (undocumented) endpoint fails, per the design spec's
    // fail-soft contract for optional profile content — never an error UI.
    private val _clips = MutableStateFlow<List<Clip>?>(null)
    val clips: StateFlow<List<Clip>?> = _clips

    private val _videos = MutableStateFlow<List<Video>?>(null)
    val videos: StateFlow<List<Video>?> = _videos

    /**
     * How far through each recording the viewer got, keyed by uuid, 0..1.
     * This is the only place the resumed position from 0009 is visible: the
     * card draws it as a line under the thumbnail.
     *
     * Combined from the stored positions rather than read once, because this
     * screen is still on the back stack while a recording plays and does not
     * reload on the way back — read once, it would go on saying "not
     * started" about the thing the viewer just watched.
     */
    val watchedFractions: StateFlow<Map<String, Float>> =
        combine(_videos, positions.positions) { videos, stored ->
            videos.orEmpty().mapNotNull { video ->
                val positionMs = stored[video.uuid] ?: return@mapNotNull null
                val durationMs = video.durationSeconds * 1_000L
                if (durationMs <= 0L) return@mapNotNull null
                video.uuid to (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            }.toMap()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private var loadedSlug: String? = null

    /**
     * Entry point for the screen. Coming back from a recording or clip
     * re-enters the composition while this ViewModel (scoped to the back
     * stack entry) still holds the loaded profile; calling [load] again
     * would flip the state to Loading, tear the grid down and throw away the
     * viewer's place in it. A failed load is retried.
     */
    fun ensureLoaded(slug: String) {
        if (loadedSlug == slug && _state.value !is UiState.Error) return
        load(slug)
    }

    /**
     * Profile screen load: one channel request (detail + past broadcasts come
     * in the same payload) running alongside the clips request, rather than a
     * chain of four sequential calls with the channel document fetched twice.
     */
    fun load(slug: String) {
        loadedSlug = slug
        viewModelScope.launch {
            _state.value = UiState.Loading
            _clips.value = null
            _videos.value = null

            val (page, clipsPage) = coroutineScope {
                // Pull in parallel with Kick: the resume bars read local
                // positions, which only update after a merge from the other TVs.
                val sync = async { runCatching { syncScheduler.awaitSync() } }
                val channel = async { repository.getChannelPage(slug) }
                val clips = async { clipsRepository.getChannelClips(slug) }
                sync.await()
                channel.await() to clips.await()
            }

            _state.value = if (page != null) {
                UiState.Success(page.detail)
            } else {
                UiState.Error("Kanal bilgisi yüklenemedi")
            }

            _isFavorite.value = favoritesRepository.favoriteSlugs.first().contains(slug)
            _clips.value = clipsPage?.clips
            // Stays null when the channel request failed, so the tab hides
            // itself rather than claiming the channel has no past broadcasts.
            _videos.value = page?.videos
        }
    }

    /**
     * Live player load: the player needs `playbackUrl` and the overlay's
     * channel info, nothing else. Clips and past broadcasts are profile
     * content, and fetching them here put two extra requests in front of the
     * first video frame.
     */
    fun loadForPlayback(slug: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            val detail = repository.getChannelDetail(slug)
            _state.value = if (detail != null) {
                UiState.Success(detail)
            } else {
                UiState.Error("Kanal bilgisi yüklenemedi")
            }
        }
    }

    /**
     * Polled while the player is open, for the two things about a live stream
     * that change under it: how many people are watching and what it is
     * filed under.
     *
     * It re-reads the whole channel payload, which is wasteful for two
     * fields — but the lightweight livestream endpoint answers 401 to this
     * app, so there is nothing cheaper that works (measured 2026-08-19, see
     * constraints). Since the whole document arrives anyway, reading the
     * category out of it costs nothing extra.
     */
    fun refreshLiveInfo(slug: String, minAgeMs: Long = 0L) {
        // The overlay asks on every open, and someone tapping around opens it
        // repeatedly; a read from a few seconds ago is still the answer.
        val age = System.currentTimeMillis() - lastLiveInfoAt
        if (minAgeMs > 0 && age < minAgeMs) return
        lastLiveInfoAt = System.currentTimeMillis()

        viewModelScope.launch {
            repository.getChannelDetail(slug)?.let {
                _liveViewerCount.value = it.liveViewerCount
                _liveCategoryName.value = it.liveCategoryName
            }
        }
    }

    private var lastLiveInfoAt = 0L

    /**
     * Find out what the other TVs have been watching. The resume bars react
     * through [watchedFractions] once the merge lands; this does not reload
     * the Kick channel payload.
     */
    fun pullSync() {
        viewModelScope.launch {
            runCatching { syncScheduler.awaitSync() }
        }
    }

    fun toggleFavorite(detail: ChannelDetail) {
        viewModelScope.launch {
            try {
                favoritesRepository.toggle(
                    FavoriteChannel(slug = detail.slug, username = detail.username, avatarUrl = detail.avatarUrl),
                )
                _isFavorite.value = !_isFavorite.value
            } catch (e: Exception) {
                // DataStore write failed (disk full, corruption, ...) — leave
                // isFavorite as-is rather than crashing on a local-only write.
                Log.w("ProfileViewModel", "Failed to toggle favorite for ${detail.slug}", e)
            }
        }
    }
}
