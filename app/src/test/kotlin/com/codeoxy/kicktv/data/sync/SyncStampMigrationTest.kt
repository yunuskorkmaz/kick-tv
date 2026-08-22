package com.codeoxy.kicktv.data.sync

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.codeoxy.kicktv.data.favorites.decodeFavorite
import com.codeoxy.kicktv.data.playback.PlaybackPosition
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

private val FAVORITES = stringSetPreferencesKey("favorite_channels")
private val POSITIONS = stringPreferencesKey("playback_positions")

class SyncStampMigrationTest {

    private val json = Json
    private val migration = SyncStampMigration(json) { 5_000L }

    @Test
    fun `a fresh install has nothing to migrate`() = runTest {
        assertEquals(false, migration.shouldMigrate(emptyPreferences()))
    }

    @Test
    fun `favourites written before sync are stamped, not left at the beginning of time`() = runTest {
        val prefs = mutablePreferencesOf(
            FAVORITES to setOf("""{"slug":"elraenn","username":"elraenn","avatarUrl":null}"""),
        )

        assertEquals(true, migration.shouldMigrate(prefs))
        val stored = migration.migrate(prefs)[FAVORITES]!!.map { decodeFavorite(it)!! }

        assertEquals(1, stored.size)
        assertEquals("elraenn", stored.single().slug)
        assertEquals(5_000L, stored.single().updatedAt)
        assertEquals(false, stored.single().deleted)
    }

    @Test
    fun `already stamped favourites are left alone`() = runTest {
        val prefs = mutablePreferencesOf(
            FAVORITES to setOf("""{"slug":"sofia","username":"sofia","updatedAt":42}"""),
        )

        assertEquals(false, migration.shouldMigrate(prefs))
    }

    @Test
    fun `bare millisecond positions become records`() = runTest {
        val prefs = mutablePreferencesOf(POSITIONS to """{"v1":1200000,"v2":60000}""")

        assertEquals(true, migration.shouldMigrate(prefs))
        val migrated = json.decodeFromString(
            MapSerializer(String.serializer(), PlaybackPosition.serializer()),
            migration.migrate(prefs)[POSITIONS]!!,
        )

        assertEquals(
            mapOf(
                "v1" to PlaybackPosition(1_200_000L, updatedAt = 5_000L),
                "v2" to PlaybackPosition(60_000L, updatedAt = 5_000L),
            ),
            migrated,
        )
    }

    @Test
    fun `positions already in the new shape are not migrated again`() = runTest {
        val prefs = mutablePreferencesOf(
            POSITIONS to """{"v1":{"positionMs":1200000,"updatedAt":42,"deleted":false}}""",
        )

        assertEquals(false, migration.shouldMigrate(prefs))
    }
}
