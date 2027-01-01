package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eczadolabi.course.Schedule
import com.eczadolabi.data.db.Course
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.personName
import java.time.LocalDate
import java.util.UUID

/** Reçete yenileme hatırlatmaları. Tarihi kullanıcı seçer; 7, 3, 1 gün önce ve gününde çalar. */
@Composable
fun RenewalSection(
    medicineId: String, me: String, deviceId: String, courses: List<Course>, records: List<Intake>,
    save: (Course) -> Unit, adding: Boolean, onClose: () -> Unit, onSaved: () -> Unit,
) {
    var editing by remember { mutableStateOf<Course?>(null) }

    courses.filter { it.days == Schedule.RENEWAL }.forEach { course ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📄 Reçete: ${course.person}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Yenileme: ${day(course.startDay)} ${LocalDate.ofEpochDay(course.startDay).year}")
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ editing = course }, Modifier.weight(1f).height(52.dp)) { Text("Değiştir") }
                    OutlinedButton({ save(course.copy(ended = true)) }, Modifier.weight(1f).height(52.dp)) { Text("Kaldır") }
                }
            }
        }
    }
    if (adding || editing != null) {
        // Süren kür varsa bitiş günü önerilir.
        val courseEnd = courses.filter { it.days > 0 }.maxOfOrNull { it.startDay + it.days - 1 }
        RenewalDialog(editing, medicineId, me, deviceId, records, courseEnd, { onClose(); editing = null }) {
            save(it)
            onClose()
            editing = null
            onSaved()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenewalDialog(
    existing: Course?, medicineId: String, me: String, deviceId: String, records: List<Intake>, courseEnd: Long?,
    onClose: () -> Unit, onSave: (Course) -> Unit,
) {
    val today = remember { LocalDate.now().toEpochDay() }
    val people = (listOf(me) + records.map { personName(it.person) }).distinct()
    var person by remember { mutableStateOf(existing?.person ?: me) }
    var date by remember {
        mutableStateOf(existing?.startDay ?: courseEnd?.takeIf { it > today } ?: (today + 30))
    }
    var alsoMe by remember { mutableStateOf(existing?.devices?.split(",")?.contains(deviceId) ?: false) }
    // Kişinin kendi telefonu varsa hatırlatma orada çalar.
    val own = if (person == me) deviceId else records.firstOrNull {
        it.medicineId.isEmpty() && it.id.startsWith("kisi-") && !it.id.startsWith("kisi-el-") && personName(it.person) == person
    }?.id?.removePrefix("kisi-")
    val devices = listOfNotNull(own ?: deviceId, deviceId.takeIf { alsoMe }).distinct()

    fun label(value: Long) = "${day(value)} ${LocalDate.ofEpochDay(value).year}"

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Reçete yenileme", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Kimin reçetesi?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { FilterChip(person == it, { person = it }, { Text(it) }, Modifier.height(48.dp)) }
                }
                Text("Yenileme günü (parmağınızla çevirin)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                DrumFrame(Modifier.fillMaxWidth()) {
                    Drum(
                        if (date > today) label(date - 1) else "", label(date), label(date + 1),
                        { date = (date + it).coerceIn(minOf(today, date), today + 730) }, {}, Modifier.fillMaxWidth(),
                    )
                }
                // Uzak tarihler için tek tek çevirmek yorucu.
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ date = maxOf(today, date - 30) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("− 1 ay") }
                    OutlinedButton({ date = minOf(today + 730, date + 30) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("+ 1 ay") }
                }
                if (own != deviceId) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (own == null) "Telefonu yok: bu telefonda çalacak" else "Benim telefonumda da çalsın", Modifier.weight(1f))
                    if (own != null) Switch(alsoMe, { alsoMe = it })
                }
                Text("7, 3 ve 1 gün önce ve o gün saat 10:00'da hatırlatılır.")
                BigButton("Evet, kur") {
                    val now = System.currentTimeMillis()
                    onSave(
                        Course(
                            existing?.id ?: UUID.randomUUID().toString(), medicineId, person, devices.joinToString(","),
                            "10:00", date, Schedule.RENEWAL, false, existing?.createdAt ?: now, now, deviceId,
                            existing?.version ?: 0,
                        )
                    )
                }
                BigOutlinedButton("Vazgeç, kurma", onClose)
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}
