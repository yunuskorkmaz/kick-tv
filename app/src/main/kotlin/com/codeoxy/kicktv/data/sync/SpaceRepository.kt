package com.codeoxy.kicktv.data.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * The space this TV belongs to, if it belongs to one.
 *
 * Sync is opt-in and there is no separate switch: holding a secret is what
 * being in a space means, and forgetting it is what leaving means. With no
 * secret stored, nothing here ever reaches the network.
 *
 * The default server address is the project's own Worker, and it is a
 * setting rather than a constant on purpose — a household that would rather
 * run its own deploys the Worker and points this at it, and the day the
 * project's deployment goes away nobody is stranded
 * (`docs/constraints.md`).
 */
class SpaceRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val isJoined: Flow<Boolean> = dataStore.data.map { it[SECRET] != null }

    val serverUrl: Flow<String> = dataStore.data.map { it[SERVER_URL] ?: DEFAULT_SERVER_URL }

    /** The space id, for showing which space this TV is in. Null when in none. */
    val syncId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[SECRET]?.let { decodeBase64Url(it) }?.let { SpaceCrypto(it).syncId }
    }

    suspend fun crypto(): SpaceCrypto? {
        val stored = dataStore.data.first()[SECRET] ?: return null
        val secret = decodeBase64Url(stored) ?: return null
        return runCatching { SpaceCrypto(secret) }.getOrNull()
    }

    suspend fun currentServerUrl(): String = dataStore.data.first()[SERVER_URL] ?: DEFAULT_SERVER_URL

    suspend fun setServerUrl(url: String) {
        dataStore.edit { prefs ->
            if (url.isBlank()) prefs.remove(SERVER_URL) else prefs[SERVER_URL] = url.trim()
        }
    }

    /** Starts a space here. The secret is generated on this TV and stays on it. */
    suspend fun create(): SpaceCrypto {
        val crypto = SpaceCrypto.random()
        store(crypto)
        return crypto
    }

    /** Adopts the space a pairing package came from. */
    suspend fun adopt(crypto: SpaceCrypto) = store(crypto)

    /**
     * Leaves the space, keeping everything already synced into this TV.
     * Nothing is deleted on the server: the other TVs are still in it.
     */
    suspend fun forget() {
        dataStore.edit { prefs ->
            prefs.remove(SECRET)
            prefs.remove(KNOWN_VERSION)
            prefs.remove(LAST_PUSHED)
        }
    }

    /**
     * Drops what was learned from a server this TV is no longer pointed at.
     * The space secret survives — the household is the same, only the place
     * its blob is kept has moved.
     */
    suspend fun forgetServerState() {
        dataStore.edit { prefs ->
            prefs.remove(KNOWN_VERSION)
            prefs.remove(LAST_PUSHED)
        }
    }

    internal suspend fun knownVersion(): String? = dataStore.data.first()[KNOWN_VERSION]

    internal suspend fun rememberVersion(version: String, pushedFingerprint: String?) {
        dataStore.edit { prefs ->
            prefs[KNOWN_VERSION] = version
            if (pushedFingerprint != null) prefs[LAST_PUSHED] = pushedFingerprint
        }
    }

    internal suspend fun lastPushed(): String? = dataStore.data.first()[LAST_PUSHED]

    private suspend fun store(crypto: SpaceCrypto) {
        dataStore.edit { prefs ->
            prefs[SECRET] = encodeBase64Url(crypto.secretForStorage())
            // A secret that has just arrived knows nothing about the space's
            // history; the next sync reads it from the top.
            prefs.remove(KNOWN_VERSION)
            prefs.remove(LAST_PUSHED)
        }
    }

    private companion object {
        val SECRET = stringPreferencesKey("space_secret")
        val SERVER_URL = stringPreferencesKey("sync_server_url")
        val KNOWN_VERSION = stringPreferencesKey("space_known_version")
        val LAST_PUSHED = stringPreferencesKey("space_last_pushed")
    }
}

const val DEFAULT_SERVER_URL = "https://kick-tv-sync.codeoxy.workers.dev"
