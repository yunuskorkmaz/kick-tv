package com.codeoxy.kicktv.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

private data class Record(
    val value: String,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRecord

private const val DAY_MS = 24 * 60 * 60 * 1000L

class SyncRecordsTest {

    @Test
    fun `a record only one side has is kept`() {
        val merged = mergeByLastWrite(
            local = mapOf("a" to Record("living room", 100)),
            remote = mapOf("b" to Record("kitchen", 100)),
        )

        assertEquals(setOf("a", "b"), merged.keys)
    }

    @Test
    fun `the newer write wins, whichever side it came from`() {
        assertEquals(
            Record("newer", 200),
            mergeByLastWrite(
                local = mapOf("a" to Record("older", 100)),
                remote = mapOf("a" to Record("newer", 200)),
            )["a"],
        )

        assertEquals(
            Record("newer", 200),
            mergeByLastWrite(
                local = mapOf("a" to Record("newer", 200)),
                remote = mapOf("a" to Record("older", 100)),
            )["a"],
        )
    }

    @Test
    fun `an older position does not come back as the larger value`() {
        // Someone rewound on the other TV. Keeping the bigger number would
        // undo that deliberately.
        val merged = mergeByLastWrite(
            local = mapOf("v1" to Record("2h", 100)),
            remote = mapOf("v1" to Record("20m", 200)),
        )

        assertEquals(Record("20m", 200), merged["v1"])
    }

    @Test
    fun `a deletion is not undone by the copy that still has the record`() {
        val merged = mergeByLastWrite(
            local = mapOf("a" to Record("still here", 100)),
            remote = mapOf("a" to Record("", 200, deleted = true)),
        )

        assertEquals(true, merged.getValue("a").deleted)
    }

    @Test
    fun `a deletion loses to a later re-add`() {
        val merged = mergeByLastWrite(
            local = mapOf("a" to Record("added again", 300)),
            remote = mapOf("a" to Record("", 200, deleted = true)),
        )

        assertEquals(Record("added again", 300), merged["a"])
    }

    @Test
    fun `a tie is resolved in favour of the deletion, from either side`() {
        assertEquals(
            true,
            mergeByLastWrite(
                local = mapOf("a" to Record("here", 100)),
                remote = mapOf("a" to Record("", 100, deleted = true)),
            ).getValue("a").deleted,
        )

        assertEquals(
            true,
            mergeByLastWrite(
                local = mapOf("a" to Record("", 100, deleted = true)),
                remote = mapOf("a" to Record("here", 100)),
            ).getValue("a").deleted,
        )
    }

    @Test
    fun `tombstones expire, live records never do`() {
        val now = 200 * DAY_MS
        val records = mapOf(
            "recent" to Record("", now - DAY_MS, deleted = true),
            "ancient" to Record("", now - 100 * DAY_MS, deleted = true),
            "old but alive" to Record("kept", now - 100 * DAY_MS),
        )

        assertEquals(setOf("recent", "old but alive"), pruneTombstones(records, now).keys)
    }
}
