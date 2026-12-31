package com.eczadolabi.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eczadolabi.course.Schedule
import com.eczadolabi.data.HOME_MARK
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Course
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.personName
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch

/** Lensin ne zaman takıldığı ve ne zaman değiştirileceği. */
@Composable
fun LensSection(medicineId: String, userName: String) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val intakes by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val deviceId = remember { context.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty() }
    var editing by remember { mutableStateOf<Course?>(null) }
    var adding by remember { mutableStateOf(false) }
    val notification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val today = LocalDate.now().toEpochDay()

    fun save(course: Course, inserted: Boolean) {
        scope.launch {
            val now = System.currentTimeMillis()
            db.courses().upsert(course.copy(updatedAt = now, updatedBy = deviceId, version = course.version + 1))
            // Geçmişe yalnız bugün takılan yazılır; eski tarih girmek bir takma sayılmaz.
            if (inserted && course.startDay == today) {
                db.intakes().upsert(Intake(UUID.randomUUID().toString(), course.medicineId, course.person, now, false))
            }
        }
    }

    courses.filter { it.medicineId == medicineId && !it.ended && Schedule.isLens(it.days) }.forEach { course ->
        val change = course.startDay - course.days
        val left = change - today
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("👁 ${course.person}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Takıldı: ${day(course.startDay)} · ${today - course.startDay} gündür")
                Text(
                    when {
                        left > 0 -> "Değiştirme: ${day(change)} ($left gün kaldı)"
                        left == 0L -> "Bugün değiştirilmeli"
                        else -> "Değiştirme günü ${-left} gün geçti"
                    },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = if (left > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
                BigButton("Yeni lens taktım") { if (course.startDay != today) save(course.copy(startDay = today), true) }
                BigOutlinedButton("Düzenle") { editing = course }
                BigOutlinedButton("Takibi bırak") { save(course.copy(ended = true), false) }
            }
        }
    }
    // Henüz takip yoksa bu, ekrandaki en belirgin düğme olsun.
    if (courses.none { it.medicineId == medicineId && !it.ended && Schedule.isLens(it.days) }) {
        BigButton("👁 Lensi ne zaman taktınız?") { adding = true }
    } else BigOutlinedButton("👁 Başka biri için takip ekle") { adding = true }

    if (adding || editing != null) {
        val records = intakes.filter { !it.cancelled && it.medicineId != HOME_MARK }
        LensDialog(editing, medicineId, personName(userName), deviceId, records, { adding = false; editing = null }) {
            save(it, editing == null)
            adding = false
            editing = null
            if (Build.VERSION.SDK_INT >= 33) notification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LensDialog(
    existing: Course?, medicineId: String, me: String, deviceId: String, records: List<Intake>,
    onClose: () -> Unit, onSave: (Course) -> Unit,
) {
    val today = remember { LocalDate.now().toEpochDay() }
    val people = (listOf(me) + records.map { personName(it.person) }).distinct()
    var person by remember { mutableStateOf(existing?.person ?: me) }
    var period by remember { mutableStateOf(existing?.let { -it.days } ?: 30) }
    var start by remember { mutableStateOf(existing?.startDay ?: today) }
    var alsoMe by remember { mutableStateOf(existing?.devices?.split(",")?.contains(deviceId) ?: false) }
    // Kişinin kendi telefonu varsa hatırlatma orada çalar.
    val own = if (person == me) deviceId else records.firstOrNull {
        it.medicineId.isEmpty() && it.id.startsWith("kisi-") && !it.id.startsWith("kisi-el-") && personName(it.person) == person
    }?.id?.removePrefix("kisi-")
    val devices = listOfNotNull(own ?: deviceId, deviceId.takeIf { alsoMe }).distinct()

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Lens takibi", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Kimin lensi?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { FilterChip(person == it, { person = it }, { Text(it) }, Modifier.height(48.dp)) }
                }
                Text("Ne kadar kullanılır?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(14 to "2 haftalık", 30 to "Aylık", 90 to "3 aylık").forEach { (value, name) ->
                        FilterChip(period == value, { period = value }, { Text(name) }, Modifier.height(48.dp))
                    }
                }
                Text("Taktığınız gün (parmağınızla çevirin)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                DrumFrame(Modifier.fillMaxWidth()) {
                    Drum(
                        day(start - 1), day(start), if (start < today) day(start + 1) else "",
                        { start = (start + it).coerceIn(minOf(today - 120, start), today) }, {}, Modifier.fillMaxWidth(),
                    )
                }
                if (own != deviceId) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (own == null) "Telefonu yok: bu telefonda çalacak" else "Benim telefonumda da çalsın", Modifier.weight(1f))
                    if (own != null) Switch(alsoMe, { alsoMe = it })
                }
                Text("Değiştirme günü: ${day(start + period)}", fontWeight = FontWeight.Bold)
                Text("Bir gün önce ve o gün saat 10:00'da hatırlatılır; değiştirilmezse bir hafta daha sorulur.")
                BigButton("Kaydet ve hatırlat") {
                    val now = System.currentTimeMillis()
                    onSave(
                        Course(
                            existing?.id ?: UUID.randomUUID().toString(), medicineId, person, devices.joinToString(","),
                            "10:00", start, -period, false, existing?.createdAt ?: now, now, deviceId,
                            existing?.version ?: 0,
                        )
                    )
                }
                BigOutlinedButton("Vazgeç", onClose)
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}
