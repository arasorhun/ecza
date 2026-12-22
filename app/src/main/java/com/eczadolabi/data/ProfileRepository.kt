package com.eczadolabi.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore("profile")

/** Yalnızca bu cihazda tutulan profil. */
data class Profile(val name: String, val deviceId: String)

class ProfileRepository(private val context: Context) {
    private val nameKey = stringPreferencesKey("name")
    private val idKey = stringPreferencesKey("device_id")

    val profile: Flow<Profile?> = context.dataStore.data.map { p ->
        val name = p[nameKey]
        val id = p[idKey]
        if (name != null && id != null) Profile(name, id) else null
    }

    suspend fun save(name: String) {
        context.dataStore.edit { p ->
            p[nameKey] = name.trim().take(30)
            if (p[idKey] == null) p[idKey] = UUID.randomUUID().toString()
        }
    }
}
