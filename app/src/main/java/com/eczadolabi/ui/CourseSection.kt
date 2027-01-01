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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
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
import com.eczadolabi.scan.LabelInfo
import com.eczadolabi.search.TurkishSearch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

const val REMIND_TIMES = 1
const val REMIND_RENEWAL = 2

/** Yazısız saat simgesi; dokununca hatırlatma seçenekleri açılır. */
@Composable
fun ReminderMenu(onPick: (Int) -> Unit, onScanLabel: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton({ menu = true }, Modifier.size(56.dp).semantics { contentDescription = "Hatırlatma" }) {
            Text("⏰", fontSize = 34.sp)
        }
        DropdownMenu(menu, { menu = false }) {
            @Composable
            fun entry(text: String, action: () -> Unit) = DropdownMenuItem(
                { Text(text, style = MaterialTheme.typography.titleMedium) }, { menu = false; action() }, Modifier.height(60.dp),
            )
            entry("İlaç saatleri") { onPick(REMIND_TIMES) }
            entry("Eczane etiketinden doldur", onScanLabel)
            entry("Reçete yenileme") { onPick(REMIND_RENEWAL) }
        }
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale("tr", "TR"))
internal fun day(value: Long): String = LocalDate.ofEpochDay(value).format(dayFormat)

private fun summary(course: Course): String {
    val times = Schedule.parse(course.times).joinToString(", ")
    return if (course.days == 0) "$times · ${day(course.startDay)} tarihinden sürekli"
    else "$times · ${day(course.startDay)} – ${day(course.startDay + course.days - 1)}"
}

/** Bu ilacın kürleri ve hatırlatmaları. Hiçbiri kendiliğinden kurulmaz. */
@Composable
fun CourseSection(
    medicineId: String, userName: String, label: LabelInfo?, onLabelUsed: () -> Unit, onScanLabel: () -> Unit,
    request: Int, onRequestHandled: () -> Unit,
) {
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

    courses.filter { it.medicineId == medicineId && !it.ended && it.days != Schedule.RENEWAL }.forEach { course ->
        val taken = intakes.count {
            !it.cancelled && it.medicineId == medicineId && it.person == course.person && it.takenAt >= course.createdAt
        }
        val total = Schedule.total(course.days, course.times)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("⏰ ${course.person}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(summary(course))
                if (total > 0) Text(if (taken >= total) "Tamamlandı: $taken/$total doz" else "İçilen: $taken/$total doz")
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ editing = course }, Modifier.weight(1f).height(52.dp)) { Text("Düzenle") }
                    OutlinedButton({ ending = course }, Modifier.weight(1f).height(52.dp)) { Text("Sonlandır") }
                }
            }
        }
    }
    // Başlıktaki saat simgesinden istenen ekran.
    var renewing by remember { mutableStateOf(false) }
    LaunchedEffect(request) {
        if (request == REMIND_TIMES) adding = true
        if (request == REMIND_RENEWAL) renewing = true
        if (request != 0) onRequestHandled()
    }
    RenewalSection(
        medicineId, personName(userName), deviceId, courses.filter { it.medicineId == medicineId && !it.ended },
        intakes.filter { !it.cancelled && it.medicineId != HOME_MARK }, ::save, renewing, { renewing = false },
    ) { if (Build.VERSION.SDK_INT >= 33) notification.launch(Manifest.permission.POST_NOTIFICATIONS) }

    ending?.let { course ->
        AlertDialog(
            onDismissRequest = { ending = null },
            title = { Text("Kür sonlandırılsın mı?") },
            text = { Text("${course.person} için bu ilacın hatırlatmaları duracak. Kullanım geçmişi silinmez.") },
            confirmButton = { BigButton("Evet, sonlandır") { save(course.copy(ended = true)); ending = null } },
            dismissButton = { BigOutlinedButton("Vazgeç") { ending = null } },
        )
    }

    if (adding || editing != null || label != null) {
        // Kişiler: telefonu olanların kaydı "kisi-<cihaz>" kimliklidir.
        val records = intakes.filter { !it.cancelled && it.medicineId != HOME_MARK }
        CourseDialog(
            existing = editing,
            medicineId = medicineId,
            me = personName(userName),
            deviceId = deviceId,
            records = records,
            label = if (editing == null) label else null,
            onClose = { adding = false; editing = null; onLabelUsed() },
        ) { course ->
            save(course)
            adding = false
            editing = null
            onLabelUsed()
            if (Build.VERSION.SDK_INT >= 33) notification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseDialog(
    existing: Course?, medicineId: String, me: String, deviceId: String, records: List<Intake>, label: LabelInfo?,
    onClose: () -> Unit, onSave: (Course) -> Unit,
) {
    val today = remember { LocalDate.now().toEpochDay() }
    val known = (listOf(me) + records.map { personName(it.person) }).distinct()
    // Etiketteki "Ad Soyad", kayıtlı kişinin adıyla başlıyorsa o kişidir.
    val patient = label?.patient.orEmpty()
    val matched = known.firstOrNull {
        val full = TurkishSearch.fold(patient)
        full == TurkishSearch.fold(it) || full.startsWith(TurkishSearch.fold(it) + " ")
    }
    val people = if (patient.isEmpty() || matched != null) known else known + patient
    // Kişi listesi ekrandan sonra yüklenebilir; elle seçilmedikçe eşleşme yeniden hesaplanır.
    var picked by remember { mutableStateOf(existing?.person) }
    val person = picked ?: matched ?: patient.ifEmpty { me }
    // Etiket eskiyse aynı süre bugünden başlatılır.
    val labelEnd = label?.end
    val old = labelEnd != null && labelEnd <= today
    val suggestedEnd = when {
        labelEnd != null && !old -> labelEnd - 1
        label != null && label.days > 0 -> today + label.days - 1
        else -> today + 6
    }
    val perDay = label?.perDay?.coerceIn(1, 4) ?: 1
    var times by remember { mutableStateOf(existing?.let { Schedule.parse(it.times).map { t -> t.toString() } } ?: Schedule.defaultTimes(perDay)) }
    var start by remember { mutableStateOf(existing?.startDay ?: today) }
    var end by remember { mutableStateOf(existing?.let { it.startDay + maxOf(it.days, 1) - 1 } ?: suggestedEnd) }
    var endless by remember { mutableStateOf(existing?.days == 0) }
    var alsoMe by remember { mutableStateOf(existing?.devices?.split(",")?.contains(deviceId) ?: false) }

    // Kişinin kendi telefonu varsa hatırlatma orada çalar.
    val own = if (person == me) deviceId else records.firstOrNull {
        it.medicineId.isEmpty() && it.id.startsWith("kisi-") && !it.id.startsWith("kisi-el-") && personName(it.person) == person
    }?.id?.removePrefix("kisi-")
    val devices = listOfNotNull(own ?: deviceId, deviceId.takeIf { alsoMe }).distinct()
    val days = if (endless) 0 else (end - start + 1).toInt()
    val joined = times.joinToString(",")

    // Açık olan seçici: saat sırası, START ya da END.
    var picking by remember { mutableStateOf<Int?>(null) }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Hatırlatma", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (label != null) Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Etiketten okundu, kontrol edin", fontWeight = FontWeight.Bold)
                        if (label.patient.isNotEmpty()) Text("Hasta: ${label.patient}")
                        Text(if (label.perDay > 0) "Günde ${label.perDay} kez" else "Günde kaç kez olduğu okunamadı")
                        if (label.mealText.isNotEmpty()) Text(label.mealText)
                        label.end?.let { Text("Etiketteki bitiş: ${day(it)} ${LocalDate.ofEpochDay(it).year}") }
                        if (old) Text("Etiket eski: tarihler bugünden başlatıldı.")
                        if (label.asNeeded) Text(
                            "Etikette gerektiğinde kullanılacağı yazıyor; hatırlatma gerekmeyebilir.",
                            color = MaterialTheme.colorScheme.error,
                        )
                        if (label.conflicting) Text(
                            "Etikette hem aç hem yemekle yazıyor gibi. Eczacınıza sorun.",
                            color = MaterialTheme.colorScheme.error,
                        )
                        if (label.perDay > 4) Text("Günde 4'ten fazlası kurulamıyor.", color = MaterialTheme.colorScheme.error)
                    }
                }
                Text("Kim kullanacak?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { FilterChip(person == it, { picked = it }, { Text(it) }, Modifier.height(48.dp)) }
                }
                Text("Günde kaç kez?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { n ->
                        FilterChip(times.size == n, { times = Schedule.defaultTimes(n) }, { Text("$n kez") }, Modifier.height(48.dp))
                    }
                }
                Text("Saatler (parmağınızla çevirin)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                // Adımlar art arda gelebildiği için değer her seferinde listeden okunur.
                fun turn(index: Int, hours: Int, fives: Int) {
                    val parts = times[index].split(":").map { it.toInt() }
                    var minute = parts[1]
                    // Ekranda beşer dakika döner; tek dakika için dokunup açılan pencere kullanılır.
                    if (fives > 0) minute = (minute / 5 * 5 + 5) % 60
                    if (fives < 0) minute = ((minute + 4) / 5 * 5 + 55) % 60
                    val hour = (parts[0] + hours + 24) % 24
                    times = times.toMutableList().also { it[index] = "%02d:%02d".format(hour, minute) }
                }
                fun two(value: Int) = "%02d".format(value)
                times.indices.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                        pair.forEach { index ->
                            val hour = times[index].substringBefore(":").toInt()
                            val minute = times[index].substringAfter(":").toInt()
                            DrumFrame(Modifier.weight(1f, fill = false).widthIn(max = 180.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                                    Drum(
                                        two((hour + 23) % 24), two(hour), two((hour + 1) % 24),
                                        { turn(index, it, 0) }, { picking = index }, Modifier.width(64.dp),
                                    )
                                    Text(":", style = MaterialTheme.typography.headlineMedium)
                                    Drum(
                                        two((minute + 55) % 60), two(minute), two((minute + 5) % 60),
                                        { turn(index, 0, it) }, { picking = index }, Modifier.width(64.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                    DrumFrame(Modifier.weight(1f), "Başlangıç") {
                        Drum(
                            if (start > today - 30) day(start - 1) else "", day(start),
                            if (start < today + 60) day(start + 1) else "",
                            { start = (start + it).coerceIn(minOf(today - 30, start), today + 60); if (end < start) end = start },
                            { picking = START }, Modifier.fillMaxWidth(),
                        )
                    }
                    if (!endless) DrumFrame(Modifier.weight(1f), "Bitiş") {
                        Drum(
                            if (end > start) day(end - 1) else "", day(end),
                            if (end < start + 180) day(end + 1) else "",
                            { end = (end + it).coerceIn(start, maxOf(start + 180, end)) },
                            { picking = END }, Modifier.fillMaxWidth(),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sürekli kullanılacak", Modifier.weight(1f))
                    Switch(endless, { endless = it })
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
                    val before = existing
                    onSave(
                        Course(
                            before?.id ?: UUID.randomUUID().toString(), medicineId, person, devices.joinToString(","), joined,
                            start, days, false, before?.createdAt ?: now, now, deviceId, before?.version ?: 0,
                        )
                    )
                }
                BigOutlinedButton("Vazgeç, kurma", onClose)
                Spacer(Modifier.height(48.dp))
            }
        }

        picking?.let { which ->
            AlertDialog(
                onDismissRequest = { picking = null },
                title = { Text(if (which == START) "Başlangıç" else if (which == END) "Bitiş" else "Saat") },
                text = {
                    Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                        if (which == START) DateWheel(start, today - 30, today + 60) { start = it; if (end < it) end = it }
                        else if (which == END) DateWheel(end, start, start + 180) { end = it }
                        else times.getOrNull(which)?.let { time ->
                            fun set(h: Int, m: Int) {
                                times = times.toMutableList().also { it[which] = "%02d:%02d".format(h, m) }
                            }
                            val hour = time.substringBefore(":").toInt()
                            val minute = time.substringAfter(":").toInt()
                            Wheel(hour, 0, 23, 96.dp, { "%02d".format(it) }) { set(it, times[which].substringAfter(":").toInt()) }
                            Text("  :  ", style = MaterialTheme.typography.headlineSmall)
                            Wheel(minute, 0, 59, 96.dp, { "%02d".format(it) }) { set(times[which].substringBefore(":").toInt(), it) }
                        }
                    }
                },
                confirmButton = { BigButton("Tamam") { picking = null } },
            )
        }
    }
}

private const val START = -1
private const val END = -2

/** Tamburun çerçevesi; ortadaki iki çizgi seçili satırı gösterir. */
@Composable
internal fun DrumFrame(modifier: Modifier, title: String = "", content: @Composable () -> Unit) {
    OutlinedCard(modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (title.isNotEmpty()) Text(title, fontWeight = FontWeight.Bold)
            Text("▲", color = MaterialTheme.colorScheme.primary)
            content()
            Text("▼", color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Parmakla yukarı aşağı çevrilen değer. Üstte önceki, altta sonraki soluk görünür; dokununca pencere açılır. */
@Composable
internal fun Drum(
    previous: String, current: String, next: String, onStep: (Int) -> Unit, onTap: () -> Unit, modifier: Modifier,
) {
    var drag by remember { mutableFloatStateOf(0f) }
    val step = with(LocalDensity.current) { 36.dp.toPx() }
    val state = rememberDraggableState { delta ->
        drag += delta
        while (drag >= step) { drag -= step; onStep(-1) }
        while (drag <= -step) { drag += step; onStep(1) }
    }
    val faded = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Column(
        modifier
            .draggable(state, Orientation.Vertical, onDragStopped = { drag = 0f })
            .clickable(onClick = onTap)
            .clipToBounds()
            .graphicsLayer { translationY = drag / 2 },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(previous, style = MaterialTheme.typography.titleMedium, color = faded, maxLines = 1)
        HorizontalDivider(Modifier.padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.primary)
        Text(
            current, Modifier.padding(vertical = 4.dp), maxLines = 1,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        )
        HorizontalDivider(Modifier.padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.primary)
        Text(next, style = MaterialTheme.typography.titleMedium, color = faded, maxLines = 1)
    }
}

@Composable
private fun DateWheel(value: Long, from: Long, to: Long, onChange: (Long) -> Unit) {
    val low = minOf(from, value)
    Wheel((value - low).toInt(), 0, (maxOf(to, value) - low).toInt(), 200.dp, { day(low + it) }) { onChange(low + it) }
}

/** Android'in kaydırmalı seçicisi. */
@Composable
private fun Wheel(selected: Int, min: Int, max: Int, width: Dp, label: (Int) -> String, onChange: (Int) -> Unit) {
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
        modifier = Modifier.width(width),
        update = { if (it.value != selected && selected in it.minValue..it.maxValue) it.value = selected },
    )
}
