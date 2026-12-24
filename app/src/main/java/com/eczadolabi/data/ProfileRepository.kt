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
data class Profile(val name: String, val deviceId: String, val cabinetId: String, val cabinetName: String, val admin: Boolean)

class ProfileRepository(private val context: Context) {
    private val nameKey = stringPreferencesKey("name")
    private val idKey = stringPreferencesKey("device_id")
    private val cabinetIdKey = stringPreferencesKey("cabinet_id")
    private val roleKey = stringPreferencesKey("role")
    private val cabinetNameKey = stringPreferencesKey("cabinet_name")

    /** cabinetId boşsa kişi henüz bir aileye katılmamıştır. */
    val profile: Flow<Profile?> = context.dataStore.data.map { p ->
        val name = p[nameKey]
        val id = p[idKey]
        if (name != null && id != null) {
            Profile(name, id, p[cabinetIdKey] ?: "", p[cabinetNameKey] ?: "Ecza Dolabım", p[roleKey] != "member")
        } else null
    }

    suspend fun createProfile(name: String) {
        context.dataStore.edit { p ->
            p[nameKey] = name.trim().take(30)
            if (p[idKey] == null) p[idKey] = UUID.randomUUID().toString()
        }
    }

    /** İlk açılışa dönmek için; cihaz kimliği korunur. */
    suspend fun forgetName() {
        context.dataStore.edit { it.remove(nameKey) }
    }

    /** Profili ve aile dolabını birlikte oluşturur; kuran kişi yöneticidir. */
    suspend fun createCabinet(name: String, cabinetName: String) {
        createProfile(name)
        context.dataStore.edit { p ->
            p[cabinetNameKey] = cabinetName.trim().take(40).ifEmpty { "Ecza Dolabım" }
            p[cabinetIdKey] = UUID.randomUUID().toString()
            p[roleKey] = "admin"
        }
    }

    suspend fun joinCabinet(id: String, cabinetName: String) {
        context.dataStore.edit { p ->
            p[cabinetIdKey] = id
            p[cabinetNameKey] = cabinetName.take(40)
            p[roleKey] = "member"
        }
    }
}
