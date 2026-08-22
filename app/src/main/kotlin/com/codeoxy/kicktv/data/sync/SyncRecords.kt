package com.codeoxy.kicktv.data.sync

/**
 * A stored value that knows when it was last written, and whether that last
 * write was a deletion.
 *
 * Both halves exist for the same reason (see
 * `docs/decisions/0010-cihazlar-arasi-senkron.md`): two TVs holding
 * different copies have to be reconciled on the devices themselves, because
 * the server only ever sees ciphertext and cannot merge anything. Without a
 * timestamp there is no way to say which copy is newer. Without a tombstone,
 * a channel un-favourited on one TV looks exactly like one the other TV has
 * simply never seen — so it comes back on the next merge.
 */
interface SyncRecord {
    val updatedAt: Long
    val deleted: Boolean
}

/**
 * Reconciles two devices' copies: per key, the newest write wins.
 *
 * Deliberately not "keep the larger value". For a playback position that
 * would quietly undo a rewind, and being thrown forward in a recording you
 * went back in is worse than losing the position altogether.
 *
 * A tie — the same key written in the same millisecond on both TVs — is
 * resolved in favour of the deletion, so nothing a viewer removed can be
 * resurrected by a coin toss. Two live writes that tie keep the local copy;
 * the devices may disagree until either of them writes again, which is as
 * much as last-write-wins can promise and far more precision than the clocks
 * involved actually have.
 */
fun <K, V : SyncRecord> mergeByLastWrite(local: Map<K, V>, remote: Map<K, V>): Map<K, V> {
    val merged = local.toMutableMap()
    for ((key, incoming) in remote) {
        val mine = merged[key]
        merged[key] = when {
            mine == null -> incoming
            incoming.updatedAt > mine.updatedAt -> incoming
            incoming.updatedAt < mine.updatedAt -> mine
            incoming.deleted -> incoming
            else -> mine
        }
    }
    return merged
}

/**
 * Drops tombstones that have outlived their usefulness.
 *
 * A tombstone only has to survive long enough for every TV in the house to
 * have seen it. Three months covers a set that spends the summer switched
 * off; keeping them forever would mean the blob only ever grows.
 */
fun <K, V : SyncRecord> pruneTombstones(
    records: Map<K, V>,
    now: Long,
    ttlMs: Long = TOMBSTONE_TTL_MS,
): Map<K, V> = records.filterNot { (_, record) ->
    record.deleted && now - record.updatedAt > ttlMs
}

const val TOMBSTONE_TTL_MS = 90L * 24 * 60 * 60 * 1000
