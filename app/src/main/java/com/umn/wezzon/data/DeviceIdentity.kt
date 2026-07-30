package com.umn.wezzon.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.first

private val Context.deviceIdDataStore by preferencesDataStore(name = "device_identity")
private val DEVICE_ID_KEY = stringPreferencesKey("device_uuid")

/**
 * A UUID generated once per device install (persisted via DataStore), used
 * to uniquely identify this device's BSM stream — independent of the
 * connection routing ID (`sourceId`, e.g. "wezzon-vehicle-01"), which is
 * shared across app runs and isn't meant to distinguish individual devices.
 */
object DeviceIdentity {
    suspend fun getOrCreate(context: Context): String {
        val existing = context.deviceIdDataStore.data.first()[DEVICE_ID_KEY]
        if (existing != null) return existing

        val newId = UUID.randomUUID().toString()
        context.deviceIdDataStore.edit { it[DEVICE_ID_KEY] = newId }
        return newId
    }
}