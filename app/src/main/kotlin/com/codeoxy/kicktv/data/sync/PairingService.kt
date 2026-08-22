package com.codeoxy.kicktv.data.sync

import android.util.Log
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "PairingService"

/** What to do with what is already on this TV when it joins a space. */
enum class JoinMode {
    /** Keep both copies. The safe answer, and the default. */
    MERGE,

    /** Take the space's copy and drop this TV's. */
    REPLACE,
}

sealed interface JoinResult {
    data object Joined : JoinResult

    /** No such code, or the five minutes ran out, or it was already used. */
    data object NoSuchCode : JoinResult

    /** The code opened nothing — almost always a typo in the last character. */
    data object WrongCode : JoinResult

    data object Failed : JoinResult
}

/**
 * Handing a space from the TV that has it to the TV that does not.
 *
 * The code is generated here and shown on screen; only its hash is sent. The
 * package is sealed with a key derived from the code itself, so the server
 * is carrying something it cannot open — which is the only reason a
 * five-minute, single-use row on someone else's machine is an acceptable
 * place to put a household's secret.
 */
class PairingService @Inject constructor(
    private val space: SpaceRepository,
    private val api: SyncApi,
    private val favorites: FavoritesRepository,
    private val positions: PlaybackPositionsRepository,
) {
    /** Leaves the sealed secret and returns the code to show. Null if it could not. */
    suspend fun offerCode(): String? = try {
        val crypto = space.crypto() ?: space.create()
        val code = newPairingCode()
        // Argon2id is a deliberate second of CPU; on the main thread that is
        // a second of frozen remote control.
        val sealed = withContext(Dispatchers.Default) { crypto.sealForPairing(code) }
        api.offerPairing(space.currentServerUrl(), SpaceCrypto.codeHash(code), sealed)
        code
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not offer a pairing code", e)
        null
    }

    suspend fun join(code: String, mode: JoinMode): JoinResult = try {
        val sealed = api.collectPairing(space.currentServerUrl(), SpaceCrypto.codeHash(code))
        val crypto = sealed?.let {
            withContext(Dispatchers.Default) { SpaceCrypto.openPairing(code, it) }
        }
        when {
            sealed == null -> JoinResult.NoSuchCode
            crypto == null -> JoinResult.WrongCode
            else -> {
                if (mode == JoinMode.REPLACE) {
                    favorites.clearAll()
                    positions.clearAll()
                }
                space.adopt(crypto)
                JoinResult.Joined
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not join a space", e)
        JoinResult.Failed
    }

    /** Whether joining would put two lists together, so the viewer can be asked. */
    suspend fun hasLocalDataToKeep(): Boolean =
        favorites.records().values.any { !it.deleted } || positions.records().values.any { !it.deleted }
}
