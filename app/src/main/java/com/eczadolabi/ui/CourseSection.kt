package com.eczadolabi.ui

import android.Manifest
import android.os.Build
import android.view.ContextThemeWrapper
import android.widget.NumberPicker
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eczadolabi.course.Schedule
import com.eczadolabi.data.HOME_MARK
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Course
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.personName
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale("tr", "TR"))
private fun day(value: Long): String = LocalDate.ofEpochDay(value).format(dayFormat)

private fun summary(course: Course): String {
    val times = Schedule.parse(course.times).joinToString(", ")
    return if (course.days == 0) "$times · ${day(course.startDay)} tarihinden sürekli"
    else "$times · ${day(course.startDay)} – ${day(course.startDay + course.days - 1)}"
}

/** Bu ilacın kürleri ve hatırlatmaları. Hiçbiri kendiliğinden kurulmaz. */
@Composable
fun CourseSection(medicineId: String, userName: String) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val intakes by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val deviceId = remember { context.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty() }
    var editing by remember { mutableStateOf<Course?>(null) }
    var adding by remember { mutableStateOf(false) }
    var ending by remember { mutableStateOf<Course?>(null) }
    val notification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun save(course: Course) {
        scope.launch {
            db.courses().upsert(course.copy(updatedAt = System.currentTimeMillis(), updatedBy = deviceId, version = course.version + 1))
        }
    }

    courses.filter { it.medicineId == medicineId && !it.ended }.forEach { course ->
        val taken = intakes.count {
            !it.cancelled && it.medicineId == medicineId && it.person == course.person && it.takenAt >= course.createdAt
        }
        val total = Schedule.total(course.days, course.times)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("⏰ ${course.person}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(summary(course))
                if (total > 0) Text(if (taken >= total) "Tamamlandı: $taken/$total doz" else "İçilen: $taken/$total doz")
                BigOutlinedButton("Düzenle") { editing = course }
                BigOutlinedButton("Kürü sonlandır") { ending = course }
            }
        }
    }
    BigOutlinedButton("⏰ Hatırlatma kur") { adding = true }

    ending?.let { course ->
        AlertDialog(
            onDismissRequest = { ending = null },
            title = { Text("Kür sonlandırılsın mı?") },
            text = { Text("${course.person} için bu ilacın hatırlatmaları duracak. Kullanım geçmişi silinmez.") },
            confirmButton = { BigButton("Evet, sonlandır") { save(course.copy(ended = true)); ending = null } },
            dismissButton = { BigOutlinedButton("Vazgeç") { ending = null } },
        )
    }

    if (adding || editing != null) {
        // Kişiler: telefonu olanların kaydı "kisi-<cihaz>" kimliklidir.
        val records = intakes.filter { !it.cancelled && it.medicineId != HOME_MARK }
        CourseDialog(
            existing = editing,
            medicineId = medicineId,
            me = personName(userName),
            deviceId = deviceId,
            records = records,
            onClose = { adding = false; editing = null },
        ) { course ->
            save(course)
            adding = false
            editing = null
            if (Build.VERSION.SDK_INT >= 33) notification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseDialog(
    existing: Course?, medicineId: String, me: String, deviceId: String, records: List<Intake>,
    onClose: () -> Unit, onSave: (Course) -> Unit,
) {
    val today = remember { LocalDate.now().toEpochDay() }
    val people = (listOf(me) + records.map { personName(it.person) }).distinct()
    var person by remember { mutableStateOf(existing?.person ?: me) }
    var times by remember { mutableStateOf(existing?.let { Schedule.parse(it.times).map { t -> t.toString() } } ?: Schedule.defaultTimes(1)) }
    var start by remember { mutableStateOf(existing?.startDay ?: today) }
    var end by remember { mutableStateOf(existing?.let { it.startDay + maxOf(it.days, 1) - 1 } ?: (today + 6)) }
    var endless by remember { mutableStateOf(existing?.days == 0) }
    var alsoMe by remember { mutableStateOf(existing?.devices?.split(",")?.contains(deviceId) ?: false) }

    // Kişinin kendi telefonu varsa hatırlatma orada çalar.
    val own = if (person == me) deviceId else records.firstOrNull {
        it.medicineId.isEmpty() && it.id.startsWith("kisi-") && !it.id.startsWith("kisi-el-") && personName(it.person) == person
    }?.id?.removePrefix("kisi-")
    val devices = listOfNotNull(own ?: deviceId, deviceId.takeIf { alsoMe }).distinct()
    val days = if (endless) 0 else (end - start + 1).toInt()
    val joined = times.joinToString(",")

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Hatırlatma", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Kim kullanacak?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { FilterChip(person == it, { person = it }, { Text(it) }, Modifier.height(48.dp)) }
                }
                Text("Günde kaç kez?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { n ->
                        FilterChip(times.size == n, { times = Schedule.defaultTimes(n) }, { Text("$n kez") }, Modifier.height(48.dp))
                    }
                }
                Text("Saatler (yukarı aşağı kaydırın)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                times.forEachIndexed { index, time ->
                    val hour = time.substringBefore(":").toInt()
                    val minute = time.substringAfter(":").take(2).toInt()
                    fun set(h: Int, m: Int) {
                        times = times.toMutableList().also { it[index] = "%02d:%02d".format(h, m) }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                        Wheel(hour, 0, 23, { "%02d".format(it) }) { set(it, time.substringAfter(":").take(2).toInt()) }
                        Text("  :  ", style = MaterialTheme.typography.headlineSmall)
                        Wheel(minute, 0, 59, { "%02d".format(it) }) { set(time.substringBefore(":").toInt(), it) }
                    }
                }
                Text("Başlangıç", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                DateWheel(start, today - 30, today + 60) { start = it; if (end < it) end = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sürekli kullanılacak", Modifier.weight(1f))
                    Switch(endless, { endless = it })
                }
                if (!endless) {
                    Text("Bitiş", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    key(start) { DateWheel(end, start, start + 180) { end = it } }
                }
                if (own != deviceId) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (own == null) "Telefonu yok: bu telefonda çalacak" else "Benim telefonumda da çalsın", Modifier.weight(1f))
                    if (own != null) Switch(alsoMe, { alsoMe = it })
                }
                val summaryText = "$person · ${times.sorted().joinToString(", ")}\n" +
                    if (endless) "${day(start)} tarihinden itibaren sürekli"
                    else "${day(start)} – ${day(end)} · toplam ${Schedule.total(days, joined)} doz"
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Bu hatırlatma kurulsun mu?", fontWeight = FontWeight.Bold)
                        Text(summaryText)
                    }
                }
                if (Schedule.parse(joined).size < times.size) Text("İki saat aynı olamaz.", color = MaterialTheme.colorScheme.error)
                else BigButton("Evet, kur") {
                    val now = System.currentTimeMillis()
                    val old = existing
                    onSave(
                        Course(
                            old?.id ?: UUID.randomUUID().toString(), medicineId, person, devices.joinToString(","), joined,
                            start, days, false, old?.createdAt ?: now, now, deviceId, old?.version ?: 0,
                        )
                    )
                }
                BigOutlinedButton("Vazgeç", onClose)
            }
        }
    }
}

@Composable
private fun DateWheel(value: Long, from: Long, to: Long, onChange: (Long) -> Unit) {
    val low = minOf(from, value)
    Row(Modifier.fillMaxWidth(), Arrangement.Center) {
        Wheel((value - low).toInt(), 0, (maxOf(to, value) - low).toInt(), { day(low + it) }) { onChange(low + it) }
    }
}

/** Android'in kaydırmalı seçicisi. */
@Composable
private fun Wheel(selected: Int, min: Int, max: Int, label: (Int) -> String, onChange: (Int) -> Unit) {
    val dark = isSystemInDarkTheme()
    val latest by rememberUpdatedState(onChange)
    AndroidView(
        factory = { context ->
            val theme = if (dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light
            NumberPicker(ContextThemeWrapper(context, theme)).apply {
                minValue = min
                maxValue = max
                displayedValues = Array(max - min + 1) { label(min + it) }
                value = selected
                wrapSelectorWheel = false
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                if (Build.VERSION.SDK_INT >= 29) textSize = 22 * resources.displayMetrics.scaledDensity
                setOnValueChangedListener { _, _, new -> latest(new) }
                setOnTouchListener { view, _ -> view.parent.requestDisallowInterceptTouchEvent(true); false }
            }
        },
        modifier = Modifier.widthIn(min = 96.dp),
        update = { if (it.value != selected && selected in it.minValue..it.maxValue) it.value = selected },
    )
}
