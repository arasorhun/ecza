package com.eczadolabi.data

import androidx.room.withTransaction
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Box
import com.eczadolabi.data.db.Medicine
import java.util.UUID
import kotlinx.coroutines.flow.combine

/** Formdan gelen, henüz kaydedilmemiş bilgiler. Yalnız ad zorunlu. */
data class MedicineDraft(
    val name: String,
    val ingredient: String,
    val strength: String,
    val form: String,
    val manufacturer: String,
    val note: String,
    val boxes: List<BoxDraft>,
    /** Kullanıcının bu formda sildiği kayıtlı kutular. */
    val removed: List<String> = emptyList(),
    val home: String = "",
)

/** İlaç kartı: ilaç ve evdeki kutuları. */
data class Item(val medicine: Medicine, val boxes: List<Box>)

class MedicineRepository(private val db: AppDatabase) {
    private val medicines = db.medicines()
    private val boxes = db.boxes()

    val items = combine(medicines.observeActive(), boxes.observeAll()) { list, all ->
        val byMedicine = all.filterNot { it.deleted }.sortedBy { it.createdAt }.groupBy { it.medicineId }
        list.map { Item(it, byMedicine[it.id].orEmpty()) }
    }

    suspend fun save(id: String?, draft: MedicineDraft, newPhoto: String?, profile: Profile) = db.withTransaction {
        val now = System.currentTimeMillis()
        val old = id?.let { medicines.find(it) }
        val medicineId = old?.id ?: UUID.randomUUID().toString()
        val fresh = Medicine(
            id = medicineId,
            cabinetId = old?.cabinetId ?: profile.cabinetId,
            name = draft.name.trim(),
            ingredient = draft.ingredient.trim(),
            strength = draft.strength.trim(),
            form = draft.form,
            manufacturer = draft.manufacturer.trim(),
            note = draft.note.trim(),
            createdAt = old?.createdAt ?: now,
            updatedAt = now,
            updatedBy = profile.deviceId,
            version = (old?.version ?: 0) + 1,
            deleted = false,
            photo = newPhoto ?: old?.photo ?: "",
            expiry = "",
            home = draft.home,
        )
        // Yalnız kutu değiştiyse ilacın sürümü artmasın; karşı telefondaki düzenlemeyi ezmesin.
        val unchanged = old != null &&
            old == fresh.copy(updatedAt = old.updatedAt, updatedBy = old.updatedBy, version = old.version, expiry = old.expiry)
        if (!unchanged) medicines.upsert(fresh)
        draft.boxes.forEach { saveBox(medicineId, it, now, profile) }
        draft.removed.forEach { removeBox(it, now, profile) }
        medicineId
    }

    /** Dolaptaki ilaca yeni kutu. */
    suspend fun addBoxes(medicineId: String, drafts: List<BoxDraft>, profile: Profile) = db.withTransaction {
        val now = System.currentTimeMillis()
        drafts.forEach { saveBox(medicineId, it.copy(id = ""), now, profile) }
    }

    /** Detay ekranından tek kutunun tarihini değiştirme. */
    suspend fun setBox(medicineId: String, draft: BoxDraft, profile: Profile) = db.withTransaction {
        saveBox(medicineId, draft, System.currentTimeMillis(), profile)
    }

    suspend fun deleteBox(id: String, profile: Profile) = db.withTransaction {
        removeBox(id, System.currentTimeMillis(), profile)
    }

    private suspend fun saveBox(medicineId: String, draft: BoxDraft, now: Long, profile: Profile) {
        val old = draft.id.takeIf { it.isNotEmpty() }?.let { boxes.find(it) }
        // Form açıkken başka telefonda silinen kutu geri gelmesin.
        if (old?.deleted == true) return
        if (old != null && old.expiry == draft.expiry && old.barcode == draft.barcode && old.serial == draft.serial) return
        boxes.upsert(
            Box(
                id = old?.id ?: UUID.randomUUID().toString(),
                medicineId = medicineId,
                expiry = draft.expiry,
                barcode = draft.barcode,
                serial = draft.serial,
                createdAt = old?.createdAt ?: now,
                updatedAt = now,
                updatedBy = profile.deviceId,
                version = (old?.version ?: 0) + 1,
                deleted = false,
            )
        )
    }

    private suspend fun removeBox(id: String, now: Long, profile: Profile) {
        val old = boxes.find(id)?.takeUnless { it.deleted } ?: return
        boxes.upsert(old.copy(deleted = true, updatedAt = now, updatedBy = profile.deviceId, version = old.version + 1))
    }

    suspend fun delete(id: String, profile: Profile) = db.withTransaction {
        val old = medicines.find(id) ?: return@withTransaction
        val now = System.currentTimeMillis()
        medicines.upsert(
            old.copy(deleted = true, updatedAt = now, updatedBy = profile.deviceId, version = old.version + 1)
        )
        boxes.of(id).forEach { removeBox(it.id, now, profile) }
    }
}
