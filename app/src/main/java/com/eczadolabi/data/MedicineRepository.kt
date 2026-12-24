package com.eczadolabi.data

import com.eczadolabi.data.db.Medicine
import com.eczadolabi.data.db.MedicineDao
import java.util.UUID

/** Formdan gelen, henüz kaydedilmemiş bilgiler. Yalnız ad zorunlu. */
data class MedicineDraft(
    val name: String,
    val ingredient: String,
    val strength: String,
    val form: String,
    val manufacturer: String,
    val note: String,
    val expiry: String,
)

class MedicineRepository(private val dao: MedicineDao) {
    val medicines = dao.observeActive()

    suspend fun save(id: String?, draft: MedicineDraft, newPhoto: String?, profile: Profile) {
        val now = System.currentTimeMillis()
        val old = id?.let { dao.find(it) }
        dao.upsert(
            Medicine(
                id = old?.id ?: UUID.randomUUID().toString(),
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
                expiry = draft.expiry.trim(),
            )
        )
    }

    suspend fun delete(id: String, profile: Profile) {
        val old = dao.find(id) ?: return
        dao.upsert(
            old.copy(
                deleted = true, updatedAt = System.currentTimeMillis(),
                updatedBy = profile.deviceId, version = old.version + 1,
            )
        )
    }
}
