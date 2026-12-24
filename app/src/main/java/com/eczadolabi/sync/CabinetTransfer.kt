package com.eczadolabi.sync

import android.content.Context
import android.util.Base64
import com.eczadolabi.data.PhotoStore
import com.eczadolabi.data.Profile
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Medicine
import org.json.JSONArray
import org.json.JSONObject

/** Katılma anında dolabın tamamını (silindi işaretleri ve resimler dahil) aktarır. */
class CabinetTransfer(context: Context) {
    private val dao = AppDatabase.get(context).medicines()
    private val photos = PhotoStore(context)
    private val safeName = Regex("""[0-9a-f\-]{36}\.jpg""")

    suspend fun export(me: Profile): JSONObject {
        val list = JSONArray()
        dao.all().forEach { m ->
            val item = JSONObject()
                .put("id", m.id).put("name", m.name).put("ingredient", m.ingredient)
                .put("strength", m.strength).put("form", m.form).put("manufacturer", m.manufacturer)
                .put("note", m.note).put("createdAt", m.createdAt).put("updatedAt", m.updatedAt)
                .put("updatedBy", m.updatedBy).put("version", m.version).put("deleted", m.deleted)
                .put("photo", m.photo).put("expiry", m.expiry)
            val file = photos.file(m.photo)
            if (!m.deleted && m.photo.isNotEmpty() && file.isFile) {
                item.put("image", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
            }
            list.put(item)
        }
        return JSONObject().put("cabinetId", me.cabinetId).put("cabinetName", me.cabinetName).put("medicines", list)
    }

    /** Gelen dolabı yazar; görünen ilaç sayısını döner. Yerelde daha yeni olan kayıt korunur. */
    suspend fun import(data: JSONObject): Int {
        val cabinetId = data.getString("cabinetId")
        val list = data.getJSONArray("medicines")
        for (i in 0 until list.length()) {
            val j = list.getJSONObject(i)
            val old = dao.find(j.getString("id"))
            val version = j.getInt("version")
            val updatedAt = j.getLong("updatedAt")
            if (old != null && (old.version > version || (old.version == version && old.updatedAt >= updatedAt))) continue
            val photo = j.getString("photo").takeIf { safeName.matches(it) } ?: ""
            if (photo.isNotEmpty() && j.has("image")) {
                photos.write(photo, Base64.decode(j.getString("image"), Base64.NO_WRAP))
            }
            dao.upsert(
                Medicine(
                    id = j.getString("id"), cabinetId = cabinetId, name = j.getString("name"),
                    ingredient = j.getString("ingredient"), strength = j.getString("strength"),
                    form = j.getString("form"), manufacturer = j.getString("manufacturer"),
                    note = j.getString("note"), createdAt = j.getLong("createdAt"), updatedAt = updatedAt,
                    updatedBy = j.getString("updatedBy"), version = version,
                    deleted = j.getBoolean("deleted"), photo = photo, expiry = j.getString("expiry"),
                )
            )
        }
        // Katılmadan önce bu telefonda eklenenler de ortak dolaba geçer.
        dao.moveAll(cabinetId)
        return dao.all().count { !it.deleted }
    }
}
