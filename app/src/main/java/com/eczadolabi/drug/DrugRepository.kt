package com.eczadolabi.drug

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

enum class UpdateMode(val label: String) { AUTO("Otomatik güncelle"), ASK("Güncellemeden önce sor"), OFF("Kapalı (elle güncellerim)") }

data class DrugStatus(
    val date: String,
    val count: Int = 0,
    val mode: UpdateMode = UpdateMode.AUTO,
    val busy: Boolean = false,
    /** Sor seçiliyken bekleyen yeni liste. */
    val pending: Release? = null,
    /** Kaynağın düzeni bozuldu; eski liste korunuyor, uygulama güncellemesi gerekli. */
    val broken: String = "",
    val message: String = "",
)

/** Uygulamayla gelen ya da sonradan indirilen ilaç listesi. Kullanıcının ilaç kayıtlarına dokunmaz. */
class DrugRepository private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("drugs", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "ilaclar.tsvz")

    @Volatile var db: DrugDb = DrugDb(emptyList())
        private set

    private val _status = MutableStateFlow(
        DrugStatus(
            date = prefs.getString("date", null) ?: BUNDLED_DATE,
            mode = UpdateMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: UpdateMode.AUTO,
            broken = prefs.getString("broken", "").orEmpty(),
        )
    )
    val status = _status.asStateFlow()

    private val loading = scope.launch {
        // Uygulama güncellemesiyle gelen liste indirilenden yeniyse onu kullan.
        val downloaded = file.isFile && !UpdateRules.isNewer(BUNDLED_DATE, _status.value.date)
        val loaded = (if (downloaded) runCatching { file.inputStream().use(DrugDb::read) }.getOrNull() else null)
            ?: context.assets.open("ilaclar.tsvz").use(DrugDb::read).also {
                prefs.edit().putString("date", BUNDLED_DATE).apply()
                _status.update { s -> s.copy(date = BUNDLED_DATE) }
            }
        db = loaded
        _status.update { it.copy(count = loaded.drugs.size) }
    }

    fun setMode(mode: UpdateMode) {
        prefs.edit().putString("mode", mode.name).apply()
        _status.update { it.copy(mode = mode, pending = null) }
    }

    fun dismissPending() = _status.update { it.copy(pending = null) }

    /** Uygulama açıldığında: iki haftada bir yeni liste var mı diye bakar. */
    fun checkIfDue() {
        if (_status.value.mode == UpdateMode.OFF) return
        if (System.currentTimeMillis() - prefs.getLong("checked", 0) < 14L * 24 * 60 * 60 * 1000) return
        update(manual = false)
    }

    /** manual: kullanıcı düğmeye bastı ya da soruya "evet" dedi. */
    fun update(manual: Boolean = true) {
        if (_status.value.busy) return
        _status.update { it.copy(busy = true, message = "", pending = null) }
        scope.launch {
            var message = ""
            try {
                loading.join()
                val release = UpdateRules.latest(String(download(UpdateRules.PAGE)))
                    ?: throw FormatChanged("Sayfada liste bağlantısı bulunamadı")
                when {
                    !UpdateRules.isNewer(release.date, _status.value.date) -> {
                        clearBroken()
                        message = "Listeniz güncel."
                    }
                    !manual && _status.value.mode == UpdateMode.ASK -> _status.update { it.copy(pending = release) }
                    else -> {
                        install(download(release.url), release.date)
                        message = "İlaç listesi güncellendi."
                    }
                }
                prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
            } catch (e: FormatChanged) {
                markBroken(e.message.orEmpty())
            } catch (e: IOException) {
                // Bağlantı sorunu bozulma sayılmaz; sonra yeniden denenir.
                if (manual) message = "TİTCK'ya bağlanılamadı. İnternet bağlantınızı kontrol edin."
            } catch (e: Exception) {
                markBroken(e.javaClass.simpleName)
            } finally {
                _status.update { it.copy(busy = false, message = message) }
            }
        }
    }

    /** Kullanıcının kendi indirdiği Excel dosyası. */
    fun importFile(uri: Uri) {
        if (_status.value.busy) return
        _status.update { it.copy(busy = true, message = "") }
        scope.launch {
            var message: String
            try {
                loading.join()
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException()
                val today = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(java.util.Date())
                install(bytes, today)
                message = "İlaç listesi dosyadan yüklendi."
            } catch (e: Exception) {
                // Yanlış dosya seçmek kaynağın bozulduğu anlamına gelmez.
                message = "Bu dosya TİTCK ilaç listesi olarak okunamadı. Eski liste korunuyor."
            }
            _status.update { it.copy(busy = false, message = message) }
        }
    }

    /** Önce bütünüyle okunup denetlenir, sonra eskisinin yerine geçer. */
    private fun install(bytes: ByteArray, date: String) {
        val fresh = Xlsx.read(ByteArrayInputStream(bytes))
        if (!UpdateRules.acceptable(fresh.drugs.size, db.drugs.size))
            throw FormatChanged("Yeni listede ürün sayısı çok az (${fresh.drugs.size})")
        val temp = File(context.filesDir, "ilaclar.yeni")
        temp.outputStream().use(fresh::write)
        if (!temp.renameTo(file)) throw IOException("Kaydedilemedi")
        db = fresh
        prefs.edit().putString("date", date).apply()
        clearBroken()
        _status.update { it.copy(date = date, count = fresh.drugs.size) }
    }

    private fun markBroken(reason: String) {
        prefs.edit().putString("broken", reason).putLong("checked", System.currentTimeMillis()).apply()
        _status.update { it.copy(broken = reason) }
    }

    private fun clearBroken() {
        prefs.edit().remove("broken").apply()
        _status.update { it.copy(broken = "") }
    }

    private fun download(address: String): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        try {
            val code = connection.responseCode
            if (code == 404) throw FormatChanged("Sayfa taşınmış (404)")
            if (code != 200 || !connection.url.host.endsWith("titck.gov.tr")) throw IOException("HTTP $code")
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.size > 40 * 1024 * 1024) throw FormatChanged("Dosya beklenenden çok büyük")
            return bytes
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** assets/ilaclar.tsvz'nin kaynağı olan TİTCK listesinin tarihi. */
        const val BUNDLED_DATE = "25.12.2026"

        @Volatile private var instance: DrugRepository? = null

        fun get(context: Context): DrugRepository = instance ?: synchronized(this) {
            instance ?: DrugRepository(context.applicationContext).also { instance = it }
        }
    }
}
