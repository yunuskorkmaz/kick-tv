package com.codeoxy.kicktv.data.sync

import com.codeoxy.kicktv.data.favorites.StoredFavorite
import com.codeoxy.kicktv.data.playback.PlaybackPosition
import kotlinx.serialization.Serializable

/**
 * Everything a household shares between its own TVs, as it looks inside the
 * encrypted blob.
 *
 * Settings are deliberately absent: the quality ceiling belongs to the panel
 * and the network it is plugged into, not to the person.
 *
 * `writtenBy` is the device that last uploaded, so a TV can tell its own
 * write from news. `version` is the payload format, not the space version —
 * an older client that meets a blob it cannot read must leave it alone
 * rather than overwrite it with less.
 */
@Serializable
internal data class SyncPayload(
    val version: Int = FORMAT_VERSION,
    val writtenBy: String,
    val favorites: Map<String, StoredFavorite> = emptyMap(),
    val positions: Map<String, PlaybackPosition> = emptyMap(),
) {
    companion object {
        const val FORMAT_VERSION = 1
    }
}
