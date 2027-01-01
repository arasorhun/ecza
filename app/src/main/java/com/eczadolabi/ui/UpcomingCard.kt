package com.eczadolabi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eczadolabi.course.Schedule
import com.eczadolabi.data.Item
import com.eczadolabi.data.db.AppDatabase
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** Bugün kalan ilaç saatleri, ailedeki herkes için. */
@Composable
fun UpcomingCard(items: List<Item>, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val intakes by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    // "Gecikti" yazısı ekran açıkken de güncellensin.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }

    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    val end = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    val names = items.associate { it.medicine.id to it.medicine.name }

    val rows = courses.filter { !it.ended && it.days >= 0 && it.medicineId in names }.flatMap { course ->
        val taken = intakes.filter { !it.cancelled && it.medicineId == course.medicineId && it.person == course.person }
        val today = Schedule.occurrences(
            course.startDay, course.days, course.times, taken.count { it.takenAt >= course.createdAt }, start - 1, end, zone,
        )
        Schedule.pending(today, taken.count { it.takenAt >= start }).map { it to course }
    }.sortedBy { it.first }
    if (rows.isEmpty()) return

    var all by remember { mutableStateOf(false) }
    val clock = DateTimeFormatter.ofPattern("HH:mm")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("⏰ Bugünkü ilaçlar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            (if (all) rows else rows.take(2)).forEach { (at, course) ->
                val late = at < now
                Column(Modifier.fillMaxWidth().clickable { onOpen(course.medicineId) }.padding(vertical = 4.dp)) {
                    Text(
                        "${Instant.ofEpochMilli(at).atZone(zone).format(clock)} · ${course.person}" + if (late) " · gecikti" else "",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(names.getValue(course.medicineId))
                }
            }
            if (rows.size > 2) BigOutlinedButton(if (all) "Daha az göster" else "+ ${rows.size - 2} saat daha") { all = !all }
        }
    }
}
