package com.eczadolabi.ui

import android.app.Application
import android.graphics.Bitmap
import com.eczadolabi.data.PhotoStore
import com.eczadolabi.scan.ScanInfo
import com.eczadolabi.scan.LabelInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eczadolabi.data.BoxDraft
import com.eczadolabi.data.MedicineDraft
import com.eczadolabi.data.MedicineRepository
import com.eczadolabi.data.Profile
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.saveOwners
import java.util.UUID
import com.eczadolabi.data.rememberCapacity
import com.eczadolabi.data.saveStock
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CabinetViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MedicineRepository(AppDatabase.get(app))

    /** null: henüz yükleniyor. */
    val items = repo.items.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val photos = PhotoStore(app)

    /** Kameradan gelen, henüz kaydedilmemiş okuma. */
    var scan: ScanInfo? = null
    var scanPicture: Bitmap? = null

    /** Kameranın kutuda okuduğu adet; kayıt sırasında ilaca yazılır. */
    var capacity = 0

    fun rememberCapacity(medicineId: String, count: Int) {
        val app = getApplication<Application>()
        val deviceId = app.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty()
        viewModelScope.launch { AppDatabase.get(app).rememberCapacity(medicineId, count, deviceId) }
    }

    /** Kutu eklerken okunan lens numarası, kayıtta yoksa yazılır. */
    fun fillStrength(medicineId: String, strength: String) {
        val app = getApplication<Application>()
        val deviceId = app.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty()
        viewModelScope.launch {
            val dao = AppDatabase.get(app).medicines()
            val old = dao.find(medicineId) ?: return@launch
            if (strength.isEmpty() || old.strength.isNotEmpty()) return@launch
            dao.upsert(
                old.copy(strength = strength, updatedAt = System.currentTimeMillis(), updatedBy = deviceId, version = old.version + 1)
            )
        }
    }

    fun clearScan() {
        scan = null
        scanPicture = null
    }

    /** Az önce kutu eklenen ilaç: detayda "kutu dolu mu" diye sorulur. */
    var askFull by mutableStateOf("")

    fun addBoxes(id: String, boxes: List<BoxDraft>, profile: Profile) {
        clearScan()
        askFull = id
        viewModelScope.launch { repo.addBoxes(id, boxes, profile) }
    }

    fun setBox(medicineId: String, box: BoxDraft, profile: Profile) {
        viewModelScope.launch { repo.setBox(medicineId, box, profile) }
    }

    fun deleteBox(id: String, profile: Profile) {
        viewModelScope.launch { repo.deleteBox(id, profile) }
    }

    /** Kamera açılırken bilinen ilaç adı. */
    var scanName = ""
    /** Resmi kullanıcı kendisi çekip onayladı: eskisinin yerine geçer. */
    var scanPictureOwn = false
    /** Okunan eczane etiketi ve ait olduğu ilaç: detayda hatırlatma ekranı dolu açılır. */
    var label by mutableStateOf<LabelInfo?>(null)
    var labelFor by mutableStateOf("")

    fun save(id: String?, draft: MedicineDraft, usePhoto: Boolean, profile: Profile, full: Int = 0, left: Int = -1,
        owners: List<String>? = null, onSaved: (String) -> Unit = {}) {
        val picture = scanPicture.takeIf { usePhoto }
        val found = capacity
        capacity = 0
        clearScan()
        viewModelScope.launch {
            val name = picture?.let { withContext(Dispatchers.IO) { photos.save(it) } }
            val saved = repo.save(id, draft, name, profile)
            if (full > 0) {
                val app = getApplication<Application>()
                val deviceId = app.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty()
                AppDatabase.get(app).saveStock(saved, if (left >= 0) left else full * draft.boxes.size, full, 0, deviceId)
            } else rememberCapacity(saved, found)
            if (owners != null) {
                val app = getApplication<Application>()
                val deviceId = app.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty()
                val db = AppDatabase.get(app)
                // Yeni yazılan ad kişi listesine de girer.
                val known = db.intakes().all().filter { it.medicineId == "" && !it.cancelled }.map { it.person }
                owners.filter { it !in known }.forEach {
                    db.intakes().upsert(Intake("kisi-el-${UUID.randomUUID()}", "", it, System.currentTimeMillis(), false))
                }
                db.saveOwners(saved, owners, deviceId)
            }
            onSaved(saved)
        }
    }

    fun delete(id: String, profile: Profile) = viewModelScope.launch { repo.delete(id, profile) }
}
