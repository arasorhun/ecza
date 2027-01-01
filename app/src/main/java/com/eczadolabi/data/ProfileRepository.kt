package com.eczadolabi.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.eczadolabi.sync.Crypto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore("profile")

/** Yalnızca bu cihazda tutulan profil. */
data class Profile(val name: String, val deviceId: String, val cabinetId: String, val cabinetName: String, val admin: Boolean,
    /** Ailenin gizli anahtarı; eşitleme bununla şifrelenir. Boşsa henüz eşitlenemez. */
    val key: String = "",
)

class ProfileRepository(private val context: Context) {
    private val familyKey = stringPreferencesKey("family_key")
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
            Profile(name, id, p[cabinetIdKey] ?: "", p[cabinetNameKey] ?: "Ecza Dolabım", p[roleKey] != "member", p[familyKey] ?: "")
        } else null
    }

    suspend fun createProfile(name: String) {
        context.dataStore.edit { p ->
            p[nameKey] = personName(name).take(30)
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
            p[familyKey] = Crypto.newKey()
        }
    }

    /** 0.4'ten güncellenen yöneticide anahtar yoktur; ilk davette üretilir. */
    suspend fun ensureKey(): String {
        var result = ""
        context.dataStore.edit { p -> result = p[familyKey] ?: Crypto.newKey().also { p[familyKey] = it } }
        return result
    }

    /** Yeniden kurulum yedeğindeki kimliği bu telefona yazar. */
    suspend fun restore(p: Profile) {
        context.dataStore.edit {
            it[nameKey] = p.name
            it[idKey] = p.deviceId
            it[cabinetIdKey] = p.cabinetId
            it[cabinetNameKey] = p.cabinetName
            it[roleKey] = if (p.admin) "admin" else "member"
            it[familyKey] = p.key
        }
    }

    suspend fun joinCabinet(id: String, cabinetName: String, key: String) {
        context.dataStore.edit { p ->
            p[cabinetIdKey] = id
            p[cabinetNameKey] = cabinetName.take(40)
            p[roleKey] = "member"
            p[familyKey] = key
        }
    }
}
