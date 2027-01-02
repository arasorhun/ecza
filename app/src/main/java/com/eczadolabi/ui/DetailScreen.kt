@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.eczadolabi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.BoxDraft
import com.eczadolabi.data.Item
import com.eczadolabi.data.db.Box as StoredBox
import com.eczadolabi.drug.Drug
import com.eczadolabi.scan.BoxText
import com.eczadolabi.scan.ScanInfo
import com.eczadolabi.scan.LabelInfo
import java.time.LocalDate

/** Prospektüs düğmesi göze çarpsın ama ciddiyeti bozmasın. */
private val Burgundy = Color(0xFF7A1F3D)

/** İlaç bilgileri. Buradaki işlemlerin hepsi dokunarak yapılır; yazı yazmak "Düzenle"dedir. */
@Composable
fun DetailScreen(
    item: Item,
    userName: String,
    scan: ScanInfo?,
    lookup: (String) -> Drug?,
    onScanUsed: () -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onScanBox: () -> Unit,
    onAddBox: (BoxDraft) -> Unit,
    onSetBox: (BoxDraft) -> Unit,
    onDeleteBox: (String) -> Unit,
    onLeaflet: (String) -> Unit,
    label: LabelInfo?,
    onLabelUsed: () -> Unit,
    onScanLabel: () -> Unit,
    askFull: Boolean,
    onAskedFull: () -> Unit,
) {
    var reminder by remember { mutableStateOf(0) }
    val medicine = item.medicine
    var choosing by rememberSaveable { mutableStateOf(false) }
    /** Tarihi değiştirilen kutunun kimliği. */
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var scanned by rememberSaveable { mutableStateOf<BoxDraft?>(null) }
    var warning by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(scan) {
        val read = scan ?: return@LaunchedEffect
        if (read.serial.isNotEmpty() && item.boxes.any { it.serial == read.serial }) {
            notice = "Bu kutu zaten kayıtlı."
        } else {
            val brand = lookup(read.barcode)?.shortName?.substringBefore(' ').orEmpty()
            warning = if (brand.isNotEmpty() && BoxText.key(brand) !in BoxText.key(medicine.name))
                "Dikkat: okunan barkod listede “$brand” olarak görünüyor."
            else if (read.form == BoxText.LENS && read.strength.isNotEmpty() && medicine.strength.isNotEmpty() &&
                read.strength != medicine.strength
            ) "Dikkat: okunan numara “${read.strength}”, kayıttaki “${medicine.strength}”." else ""
            scanned = BoxDraft(expiry = read.expiry, barcode = read.barcode, serial = read.serial)
        }
        onScanUsed()
    }

    val barcode = item.boxes.firstOrNull { it.barcode.isNotEmpty() }?.barcode.orEmpty()
    val nearest = item.boxes.map { it.expiry }.filter { parseExpiry(it) != null }.minByOrNull { parseExpiry(it)!! }.orEmpty()

    var zoomed by rememberSaveable { mutableStateOf(false) }
    if (zoomed) PhotoViewer(medicine.photo) { zoomed = false }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Mavi başlıkta büyük kutu resmi.
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
                .background(Brush.verticalGradient(listOf(DeepBlue, BrightBlue)))
        ) {
            IconButton(onBack, Modifier.padding(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White)
            }
            val picture = Modifier.padding(top = 40.dp, bottom = 36.dp).size(200.dp)
                .align(Alignment.Center).clip(MaterialTheme.shapes.large)
            if (medicine.photo.isNotEmpty()) Photo(medicine.photo, picture.clickable { zoomed = true }, backdrop = Color.Transparent)
            else Box(picture, contentAlignment = Alignment.Center) { PillMark(Modifier.size(140.dp)) }
            if (medicine.photo.isNotEmpty()) Text(
                "Büyütmek için resme dokunun", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), color = Color.White,
            )
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(medicine.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (medicine.ingredient.isNotEmpty()) Text(
                        medicine.ingredient, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (medicine.form != BoxText.SUPPLY && medicine.form != BoxText.LENS) ReminderMenu({ reminder = it }, onScanLabel)
            }
            val context = androidx.compose.ui.platform.LocalContext.current
            val hidden by remember { com.eczadolabi.data.db.AppDatabase.get(context).courses().observeAll() }.collectAsState(emptyList())
            val owners = hidden.firstOrNull { it.id == "kimin-${medicine.id}" }?.times.orEmpty()
            if (owners.isNotEmpty()) Text("👤 ${owners.replace(",", ", ")}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            // Flaster gibi malzemeler içilmez.
            val lens = medicine.form == BoxText.LENS
            val allergic = allergyMatches(medicine, item.boxes.map { it.barcode })
            AllergyWarning(allergic)
            if (lens) LensSection(medicine.id, userName)
            if (medicine.form != BoxText.SUPPLY && !lens) IntakeSection(
                medicine.id, userName, allergic,
                allExpired = item.boxes.isNotEmpty() && item.boxes.all { expiryState(it.expiry, LocalDate.now()) == ExpiryState.PAST },
            )
            if (medicine.form != BoxText.SUPPLY && !lens) Button(
                { onLeaflet(lookup(barcode)?.shortName ?: medicine.name) },
                Modifier.fillMaxWidth().height(60.dp), shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = Burgundy, contentColor = Color.White),
            ) { Text("Prospektüs", style = MaterialTheme.typography.titleMedium) }
            if (medicine.form != BoxText.SUPPLY && !lens) CourseSection(
                medicine.id, userName,
                // Önce kutu onayı bitsin.
                label = label.takeIf { scan == null && scanned == null },
                onLabelUsed = onLabelUsed, onScanLabel = onScanLabel,
                request = reminder, onRequestHandled = { reminder = 0 },
            )

            val listed = lookup(barcode)?.let { BoxText.count(listOf(it.name)) } ?: 0
            if (medicine.form != BoxText.SUPPLY) StockSection(item, listed, askFull, onAskedFull)

            Text("Kutular", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (item.boxes.isNotEmpty()) Text(
                "Tarihini değiştirmek ya da silmek için kutuya dokunun.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Kalan adedin kutulara tahmini: tarihi yakın kutudan önce kullanılır.
            val stockNow = stockPerBox(item)
            item.boxes.forEachIndexed { index, box -> BoxRow(index, box, stockNow[box.id].orEmpty()) { editing = box.id } }
            FilledTonalButton(
                { notice = ""; choosing = true }, Modifier.fillMaxWidth().height(60.dp), shape = MaterialTheme.shapes.medium,
            ) { Text("+ Kutu ekle", style = MaterialTheme.typography.titleMedium) }
            if (notice.isNotEmpty()) Text(notice, color = MaterialTheme.colorScheme.primary)
            if (medicine.note.isNotEmpty()) {
                Text("Not", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Text(medicine.note, Modifier.padding(16.dp))
                }
            }

            Expandable("İlaç bilgileri") {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Info(Icons.Filled.Info, "Formu", listOf(medicine.form, medicine.strength).filter { it.isNotEmpty() }.joinToString(" · "))
                    Info(Icons.Filled.Home, "Üretici", medicine.manufacturer)
                    Info(Icons.AutoMirrored.Filled.List, "Barkod", barcode)
                    Info(Icons.Filled.DateRange, "SKT", nearest)
                    Info(Icons.Filled.CheckCircle, "Stok", "${item.boxes.size} kutu")
                    Info(Icons.Filled.Home, "Ev", homeLabel(com.eczadolabi.data.homeName(medicine.home), rememberCabinetName()))
                }
            }
            }
            OutlinedButton(onEdit, Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Filled.Edit, null)
                Spacer(Modifier.width(8.dp))
                Text("Bilgileri düzenle")
            }
            if (medicine.form != BoxText.SUPPLY) IntakeHistory(medicine.id)
        }
    }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Kutu ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ choosing = false; onScanBox() }, Modifier.fillMaxWidth().height(52.dp)) { Text("Kamerayla okut") }
                OutlinedButton({ choosing = false; adding = true }, Modifier.fillMaxWidth().height(52.dp)) { Text("Tarihi seç") }
            }
        },
        confirmButton = { BigOutlinedButton("Vazgeç") { choosing = false } },
    )

    if (adding) ExpiryPicker(
        title = "Yeni kutunun son kullanması",
        current = "",
        onDismiss = { adding = false },
        onSave = { adding = false; onAddBox(BoxDraft(expiry = it)) },
    )

    item.boxes.firstOrNull { it.id == editing }?.let { box ->
        ExpiryPicker(
            title = "Kutunun son kullanması",
            current = box.expiry,
            onDismiss = { editing = null },
            onSave = { editing = null; onSetBox(BoxDraft(box.id, it, box.barcode, box.serial)) },
            onDelete = { editing = null; onDeleteBox(box.id) },
        )
    }

    scanned?.let { box ->
        AlertDialog(
            onDismissRequest = { scanned = null },
            title = { Text("Yeni kutu eklensin mi?") },
            text = {
                Text(
                    (if (box.expiry.isEmpty()) "Son kullanma okunamadı; sonradan kutuya dokunup seçebilirsiniz."
                    else "Son kullanma: ${box.expiry}") + if (warning.isEmpty()) "" else "\n\n$warning"
                )
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Ekle") { scanned = null; onAddBox(box) }
                    BigOutlinedButton("Vazgeç") { scanned = null }
                }
            },
        )
    }
}

@Composable
private fun Info(icon: ImageVector, label: String, value: String) {
    if (value.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.width(96.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f))
    }
}

@Composable
private fun BoxRow(index: Int, box: StoredBox, amount: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("${index + 1}. kutu" + amount, fontWeight = FontWeight.Bold)
            // Renk tek başına anlam taşımasın.
            when (expiryState(box.expiry, LocalDate.now())) {
                ExpiryState.PAST -> Text("● Tarihi geçmiş ${box.expiry}", color = MaterialTheme.colorScheme.error)
                ExpiryState.SOON -> Text("● Yaklaşıyor ${box.expiry}", color = MaterialTheme.colorScheme.error)
                ExpiryState.OK -> Text("● SKT ${box.expiry}")
                ExpiryState.NONE -> Text("SKT girilmemiş", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Ay ve yıl dokunarak seçilir. İkisi de boşsa tarihsiz kaydedilir. */
@Composable
private fun ExpiryPicker(
    title: String,
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val old = parseExpiry(current)
    var month by rememberSaveable { mutableStateOf(old?.monthValue) }
    var year by rememberSaveable { mutableStateOf(old?.year) }
    val thisYear = LocalDate.now().year
    val years = ((thisYear - 3)..(thisYear + 8)).toMutableList().also { list ->
        old?.year?.let { if (it !in list) list.add(0, it) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ay", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..12).forEach {
                        FilterChip(selected = month == it, onClick = { month = it }, label = { Text("%02d".format(it)) })
                    }
                }
                Text("Yıl", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    years.forEach {
                        FilterChip(selected = year == it, onClick = { year = it }, label = { Text("$it") })
                    }
                }
                if (onDelete != null) BigOutlinedButton("Bu kutuyu sil", onDelete)
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    { onSave(if (month == null) "" else "%02d/%d".format(month, year)) },
                    Modifier.fillMaxWidth().height(60.dp),
                    enabled = (month == null) == (year == null),
                ) { Text("Kaydet", style = MaterialTheme.typography.titleMedium) }
                BigOutlinedButton("Vazgeç", onDismiss)
            }
        },
    )
}
