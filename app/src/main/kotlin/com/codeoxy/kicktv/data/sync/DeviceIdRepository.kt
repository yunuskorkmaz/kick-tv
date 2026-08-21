package com.codeoxy.kicktv.data.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject

/**
 * A name this TV can be recognised by among the viewer's own devices.
 *
 * Random, generated here, and never leaves the device except inside the
 * encrypted blob: it is not an identifier the server can see, and nothing
 * about the hardware goes into it. What it is for is stopping a device from
 * reading back its own write as if it were news from elsewhere.
 */
class DeviceIdRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun deviceId(): String {
        dataStore.data.first()[DEVICE_ID]?.let { return it }
        // Generated inside the edit so two callers racing on first launch
        // still end up agreeing on one id.
        return dataStore.edit { prefs ->
            if (prefs[DEVICE_ID] == null) prefs[DEVICE_ID] = newId()
        }[DEVICE_ID]!!
    }

    private companion object {
        val DEVICE_ID = stringPreferencesKey("device_id")
    }
}
