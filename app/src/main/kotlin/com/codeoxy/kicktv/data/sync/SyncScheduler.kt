package com.codeoxy.kicktv.data.sync

import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import com.codeoxy.kicktv.di.SyncScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides when a sync happens, so nothing else has to.
 *
 * This owns an application-scoped coroutine on purpose, which
 * `0009` declined to add for the player's periodic position writes. The
 * reason differs: a push is triggered by a screen going away — the player
 * closing, the favourites screen being left — and a job started in the
 * ViewModel scope that is being cancelled would not survive to send
 * anything.
 *
 * Pushes are debounced. The player writes a position every five seconds
 * while a recording plays; each of those becoming an upload would be absurd.
 */
@Singleton
class SyncScheduler @Inject constructor(
    @SyncScope private val scope: CoroutineScope,
    private val repository: SyncRepository,
    private val favorites: FavoritesRepository,
    private val positions: PlaybackPositionsRepository,
) {
    private val running = Mutex()
    private val _lastOutcome = MutableStateFlow(SyncOutcome.OFF)
    val lastOutcome: StateFlow<SyncOutcome> = _lastOutcome.asStateFlow()

    private var pending: Job? = null
    private var watching = false

    /**
     * Watches the two stores instead of asking every screen that writes to
     * them to remember to call in. One wiring point catches the favourite
     * button in three places, the player's position writes, and whatever
     * writes next year.
     *
     * The first combined emission is the state as it already was, so it is
     * dropped — arriving on a screen is not a change.
     */
    fun start() {
        if (watching) return
        watching = true
        scope.launch {
            combine(favorites.favorites, positions.positions) { _, _ -> Unit }
                .drop(1)
                .collect { syncSoon() }
        }
    }

    /** The app came to the front: find out what the other TVs have been up to. */
    fun syncNow() {
        pending?.cancel()
        pending = scope.launch { runSync() }
    }

    /**
     * Push right now, without the debounce. Runs as its own job instead of
     * through [pending], because the DataStore write that prompts a caller to
     * flush also wakes the store-watcher in [start], which schedules a
     * debounced [syncSoon]; sharing [pending] would let that debounced job
     * cancel this immediate one before it runs. [running] still serialises it
     * with any other sync in flight.
     */
    fun flushNow() {
        scope.launch { runSync() }
    }

    /**
     * Run a full sync round-trip and wait for it. Screens that display data
     * from the other TVs (profile resume bars, the VOD player's start
     * position) call this on open and on a timer while visible — push on the
     * far side is useless if this side never pulls.
     */
    suspend fun awaitSync(): SyncOutcome = running.withLock {
        repository.sync().also { _lastOutcome.value = it }
    }

    /** Something changed here. Send it, once the changes have stopped coming. */
    fun syncSoon(debounceMs: Long = DEBOUNCE_MS) {
        pending?.cancel()
        pending = scope.launch {
            delay(debounceMs)
            runSync()
        }
    }

    private suspend fun runSync() {
        // One at a time: a debounced push landing on top of a foreground
        // pull would have them merging against each other's half-written
        // state.
        running.withLock { _lastOutcome.value = repository.sync() }
    }

    private companion object {
        const val DEBOUNCE_MS = 4_000L
    }
}
