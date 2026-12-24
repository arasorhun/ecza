package com.eczadolabi.ui

import android.app.Application
import android.graphics.Bitmap
import com.eczadolabi.data.PhotoStore
import com.eczadolabi.scan.ScanInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eczadolabi.data.MedicineDraft
import com.eczadolabi.data.MedicineRepository
import com.eczadolabi.data.Profile
import com.eczadolabi.data.db.AppDatabase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CabinetViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MedicineRepository(AppDatabase.get(app).medicines())

    /** null: henüz yükleniyor. */
    val medicines = repo.medicines.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val photos = PhotoStore(app)

    /** Kameradan gelen, henüz kaydedilmemiş okuma. */
    var scan: ScanInfo? = null
    var scanPicture: Bitmap? = null

    fun clearScan() {
        scan = null
        scanPicture = null
    }

    fun save(id: String?, draft: MedicineDraft, profile: Profile) {
        val picture = scanPicture
        clearScan()
        viewModelScope.launch {
            val name = picture?.let { withContext(Dispatchers.IO) { photos.save(it) } }
            repo.save(id, draft, name, profile)
        }
    }

    fun delete(id: String, profile: Profile) = viewModelScope.launch { repo.delete(id, profile) }
}
