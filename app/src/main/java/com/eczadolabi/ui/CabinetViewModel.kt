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

    fun clearScan() {
        scan = null
        scanPicture = null
    }

    fun addBoxes(id: String, boxes: List<BoxDraft>, profile: Profile) {
        clearScan()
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

    fun save(id: String?, draft: MedicineDraft, usePhoto: Boolean, profile: Profile, onSaved: (String) -> Unit = {}) {
        val picture = scanPicture.takeIf { usePhoto }
        clearScan()
        viewModelScope.launch {
            val name = picture?.let { withContext(Dispatchers.IO) { photos.save(it) } }
            onSaved(repo.save(id, draft, name, profile))
        }
    }

    fun delete(id: String, profile: Profile) = viewModelScope.launch { repo.delete(id, profile) }
}
