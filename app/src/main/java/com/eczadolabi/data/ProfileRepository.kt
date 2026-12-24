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
data class Profile(val name: String, val deviceId: String, val cabinetId: String, val cabinetName: String)

class ProfileRepository(private val context: Context) {
    private val nameKey = stringPreferencesKey("name")
    private val idKey = stringPreferencesKey("device_id")
    private val cabinetIdKey = stringPreferencesKey("cabinet_id")
    private val cabinetNameKey = stringPreferencesKey("cabinet_name")

    val profile: Flow<Profile?> = context.dataStore.data.map { p ->
        val name = p[nameKey]
        val id = p[idKey]
        val cabinetId = p[cabinetIdKey]
        if (name != null && id != null && cabinetId != null) {
            Profile(name, id, cabinetId, p[cabinetNameKey] ?: "Ecza Dolabım")
        } else null
    }

    /** Profili ve aile dolabını birlikte oluşturur; kuran kişi yöneticidir. */
    suspend fun createCabinet(name: String, cabinetName: String) {
        context.dataStore.edit { p ->
            p[nameKey] = name.trim().take(30)
            p[cabinetNameKey] = cabinetName.trim().take(40).ifEmpty { "Ecza Dolabım" }
            if (p[idKey] == null) p[idKey] = UUID.randomUUID().toString()
            if (p[cabinetIdKey] == null) p[cabinetIdKey] = UUID.randomUUID().toString()
        }
    }
}
