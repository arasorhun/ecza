package com.eczadolabi.sync

import android.content.Context
import androidx.room.withTransaction
import com.eczadolabi.data.PhotoStore
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Box
import com.eczadolabi.data.db.Course
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.db.Medicine
import kotlinx.coroutines.runBlocking

/** Eşitlemenin veritabanı tarafı. Ağ iş parçacığında çağrılır. */
class RoomStore(context: Context, private val cabinetId: () -> String) : SyncStore {
    private val db = AppDatabase.get(context)
    private val dao = db.medicines()
    private val boxes = db.boxes()
    private val intakes = db.intakes()
    private val courses = db.courses()
    private val photos = PhotoStore(context)
    private val safeName = Regex("""[0-9a-f\-]{36}\.jpg""")

    override fun stamps(): List<Stamp> = runBlocking {
        dao.all().map { it.stamp() } + boxes.all().map { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) } +
            intakes.all().map { intakeStamp(it.id, it.takenAt, it.cancelled) } +
            courses.all().map { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) }
    }

    override fun photos(): Set<String> = runBlocking {
        dao.all().map { it.photo }.filter { it.isNotEmpty() && photos.file(it).isFile }.toSet()
    }

    override fun records(ids: List<String>, withImage: (String) -> Boolean): Records = runBlocking {
        val medicines = ids.mapNotNull { dao.find(it) }.map { m ->
            val file = photos.file(m.photo)
            val image = if (!m.deleted && m.photo.isNotEmpty() && withImage(m.photo) && file.isFile) file.readBytes() else null
            SyncRecord(
                m.id, m.name, m.ingredient, m.strength, m.form, m.manufacturer, m.note, m.createdAt,
                m.updatedAt, m.updatedBy, m.version, m.deleted, m.photo, image, m.home,
            )
        }
        val found = ids.mapNotNull { boxes.find(it) }.map { b ->
            BoxRecord(
                b.id, b.medicineId, b.expiry, b.barcode, b.serial, b.createdAt, b.updatedAt,
                b.updatedBy, b.version, b.deleted,
            )
        }
        val taken = ids.mapNotNull { intakes.find(it) }.map { IntakeRecord(it.id, it.medicineId, it.person, it.takenAt, it.cancelled) }
        val plans = ids.mapNotNull { courses.find(it) }.map {
            CourseRecord(it.id, it.medicineId, it.person, it.devices, it.times, it.startDay, it.days, it.ended,
                it.createdAt, it.updatedAt, it.updatedBy, it.version)
        }
        Records(medicines, found, taken, plans)
    }

    override fun apply(records: Records) = runBlocking {
        db.withTransaction {
            for (r in records.medicines) {
                if (!r.stamp.isNewerThan(dao.find(r.id)?.stamp())) continue
                // Karşıdan gelen dosya adı klasör dışına çıkamasın.
                val photo = r.photo.takeIf { safeName.matches(it) } ?: ""
                if (photo.isNotEmpty() && r.image != null) photos.write(photo, r.image)
                dao.upsert(
                    Medicine(
                        r.id, cabinetId(), r.name, r.ingredient, r.strength, r.form, r.manufacturer, r.note,
                        r.createdAt, r.updatedAt, r.updatedBy, r.version, r.deleted, photo, "", r.home.take(30),
                    )
                )
            }
            for (b in records.boxes) {
                val old = boxes.find(b.id)?.let { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) }
                if (!b.stamp.isNewerThan(old)) continue
                boxes.upsert(
                    Box(
                        b.id, b.medicineId, b.expiry, b.barcode, b.serial, b.createdAt, b.updatedAt,
                        b.updatedBy, b.version, b.deleted,
                    )
                )
            }
            for (i in records.intakes) {
                val old = intakes.find(i.id)?.let { intakeStamp(it.id, it.takenAt, it.cancelled) }
                if (!i.stamp.isNewerThan(old)) continue
                intakes.upsert(Intake(i.id, i.medicineId, i.person, i.takenAt, i.cancelled))
            }
            for (c in records.courses) {
                val old = courses.find(c.id)?.let { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) }
                if (!c.stamp.isNewerThan(old)) continue
                courses.upsert(
                    Course(c.id, c.medicineId, c.person, c.devices, c.times, c.startDay, c.days, c.ended,
                        c.createdAt, c.updatedAt, c.updatedBy, c.version)
                )
            }
        }
    }

    private fun Medicine.stamp() = Stamp(id, version, updatedAt, updatedBy)
}
