package com.eczadolabi.sync

import android.content.Context
import androidx.room.withTransaction
import com.eczadolabi.data.PhotoStore
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Medicine
import kotlinx.coroutines.runBlocking

/** Eşitlemenin veritabanı tarafı. Ağ iş parçacığında çağrılır. */
class RoomStore(context: Context, private val cabinetId: () -> String) : SyncStore {
    private val db = AppDatabase.get(context)
    private val dao = db.medicines()
    private val photos = PhotoStore(context)
    private val safeName = Regex("""[0-9a-f\-]{36}\.jpg""")

    override fun stamps(): List<Stamp> = runBlocking { dao.all().map { it.stamp() } }

    override fun photos(): Set<String> = runBlocking {
        dao.all().map { it.photo }.filter { it.isNotEmpty() && photos.file(it).isFile }.toSet()
    }

    override fun records(ids: List<String>, withImage: (String) -> Boolean): List<SyncRecord> = runBlocking {
        ids.mapNotNull { dao.find(it) }.map { m ->
            val file = photos.file(m.photo)
            val image = if (!m.deleted && m.photo.isNotEmpty() && withImage(m.photo) && file.isFile) file.readBytes() else null
            SyncRecord(
                m.id, m.name, m.ingredient, m.strength, m.form, m.manufacturer, m.note, m.createdAt,
                m.updatedAt, m.updatedBy, m.version, m.deleted, m.photo, m.expiry, image,
            )
        }
    }

    override fun apply(records: List<SyncRecord>) = runBlocking {
        db.withTransaction {
            for (r in records) {
                if (!r.stamp.isNewerThan(dao.find(r.id)?.stamp())) continue
                // Karşıdan gelen dosya adı klasör dışına çıkamasın.
                val photo = r.photo.takeIf { safeName.matches(it) } ?: ""
                if (photo.isNotEmpty() && r.image != null) photos.write(photo, r.image)
                dao.upsert(
                    Medicine(
                        r.id, cabinetId(), r.name, r.ingredient, r.strength, r.form, r.manufacturer, r.note,
                        r.createdAt, r.updatedAt, r.updatedBy, r.version, r.deleted, photo, r.expiry,
                    )
                )
            }
        }
    }

    private fun Medicine.stamp() = Stamp(id, version, updatedAt, updatedBy)
}
