package com.codeoxy.kicktv.data.sync

import android.util.Log
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import javax.inject.Inject

private const val TAG = "SyncRepository"

/** What happened, for the one row in Settings that reports it. */
enum class SyncOutcome { OFF, UP_TO_DATE, SYNCED, FAILED }

/**
 * Carries favourites and playback positions between the viewer's own TVs.
 *
 * Optional content, second tier, per `docs/constraints.md`: every failure
 * here is caught, logged and swallowed. Nothing on screen is allowed to
 * break because a sync did not go through — someone who opened the app to
 * watch a stream should never find out that a server was unreachable.
 *
 * The merge happens here rather than on the server because the server has
 * no key. A conflict comes back as 409, which means exactly "someone else
 * wrote first, go and merge".
 */
class SyncRepository @Inject constructor(
    private val space: SpaceRepository,
    private val api: SyncApi,
    private val favorites: FavoritesRepository,
    private val positions: PlaybackPositionsRepository,
    private val deviceIds: DeviceIdRepository,
    private val json: Json,
    /** Lowered in tests; mining twenty bits is a second the suite need not spend. */
    private val powBits: Int = POW_BITS,
) {
    suspend fun sync(): SyncOutcome = try {
        val crypto = space.crypto()
        if (crypto == null) SyncOutcome.OFF else syncWith(crypto)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Sync failed", e)
        SyncOutcome.FAILED
    }

    private suspend fun syncWith(crypto: SpaceCrypto): SyncOutcome {
        val baseUrl = space.currentServerUrl()

        when (val read = api.read(baseUrl, crypto.syncId, space.knownVersion())) {
            is SpaceRead.Blob -> {
                absorb(crypto, read.bytes)
                space.rememberVersion(read.version, pushedFingerprint = null)
                return pushIfChanged(crypto, baseUrl, read.version)
            }

            SpaceRead.Unchanged -> return pushIfChanged(crypto, baseUrl, space.knownVersion())

            // Nothing up there yet: this TV is the one that starts the space.
            SpaceRead.Empty -> return push(crypto, baseUrl, ifMatch = "*")
        }
    }

    /**
     * Folds the other TVs' copy into this one. A payload from a format this
     * build does not know is left alone rather than half-read — and because
     * nothing is pushed after that, the newer client's copy stays intact.
     */
    private suspend fun absorb(crypto: SpaceCrypto, blob: ByteArray) {
        val payload = json.decodeFromString(
            SyncPayload.serializer(),
            String(crypto.decrypt(blob)),
        )
        if (payload.version > SyncPayload.FORMAT_VERSION) {
            throw IllegalStateException("Blob is from a newer client (${payload.version})")
        }
        if (payload.writtenBy == deviceIds.deviceId()) return

        favorites.merge(payload.favorites)
        positions.merge(payload.positions)
    }

    private suspend fun pushIfChanged(
        crypto: SpaceCrypto,
        baseUrl: String,
        ifMatch: String?,
    ): SyncOutcome {
        val payload = localPayload()
        if (fingerprint(payload) == space.lastPushed()) return SyncOutcome.UP_TO_DATE
        return push(crypto, baseUrl, ifMatch ?: "*", payload)
    }

    private suspend fun push(
        crypto: SpaceCrypto,
        baseUrl: String,
        ifMatch: String,
        prepared: SyncPayload? = null,
    ): SyncOutcome {
        val payload = prepared ?: localPayload()
        val blob = crypto.encrypt(json.encodeToString(SyncPayload.serializer(), payload).toByteArray())

        // Proof of work is only asked for when the space does not exist yet,
        // and mining it takes a moment on a weak box — so it is computed
        // only on the write that might need it.
        // A spin loop, so Default rather than IO — and off whichever thread
        // asked for the sync.
        val pow = if (ifMatch == "*") {
            withContext(Dispatchers.Default) { mineProofOfWork(crypto.syncId, powBits) }
        } else {
            null
        }

        return when (val written = api.write(baseUrl, crypto, ifMatch, blob, pow)) {
            is SpaceWrite.Stored -> {
                space.rememberVersion(written.version, fingerprint(payload))
                SyncOutcome.SYNCED
            }

            // Someone wrote between the read and the write. One more round
            // trip, from the top: read, merge, push. If it happens twice the
            // next sync will pick it up — this is not worth a retry loop.
            SpaceWrite.Conflict -> {
                val read = api.read(baseUrl, crypto.syncId, knownVersion = null)
                if (read !is SpaceRead.Blob) return SyncOutcome.FAILED
                absorb(crypto, read.bytes)
                space.rememberVersion(read.version, pushedFingerprint = null)
                val merged = localPayload()
                val mergedBlob = crypto.encrypt(
                    json.encodeToString(SyncPayload.serializer(), merged).toByteArray(),
                )
                when (val retried = api.write(baseUrl, crypto, read.version, mergedBlob)) {
                    is SpaceWrite.Stored -> {
                        space.rememberVersion(retried.version, fingerprint(merged))
                        SyncOutcome.SYNCED
                    }
                    SpaceWrite.Conflict -> SyncOutcome.FAILED
                }
            }
        }
    }

    private suspend fun localPayload() = SyncPayload(
        writtenBy = deviceIds.deviceId(),
        favorites = favorites.records(),
        positions = positions.records(),
    )

    /**
     * Whether there is anything to send. Compared against what was last
     * accepted, so a TV that only ever reads never writes — and the periodic
     * position writes during playback do not each become an upload.
     */
    private fun fingerprint(payload: SyncPayload): String {
        val body = json.encodeToString(SyncPayload.serializer(), payload.copy(writtenBy = ""))
        return MessageDigest.getInstance("SHA-256")
            .digest(body.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}

/** Bits of leading zero the server wants before it will let a space be created. */
internal const val POW_BITS = 20

/**
 * Buys the right to create a space. A second or so on a slow box, once in
 * the life of a household — and enough that filling the server's table with
 * spaces is not free.
 */
internal fun mineProofOfWork(syncId: String, bits: Int = POW_BITS): String {
    val digest = MessageDigest.getInstance("SHA-256")
    var nonce = 0L
    while (true) {
        val hash = digest.digest("$syncId:$nonce".toByteArray())
        if (leadingZeroBits(hash) >= bits) return nonce.toString()
        nonce++
    }
}

private fun leadingZeroBits(hash: ByteArray): Int {
    var bits = 0
    for (byte in hash) {
        val value = byte.toInt() and 0xff
        if (value == 0) {
            bits += 8
            continue
        }
        bits += Integer.numberOfLeadingZeros(value) - 24
        break
    }
    return bits
}
