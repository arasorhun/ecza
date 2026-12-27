@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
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
import com.eczadolabi.data.db.Box
import com.eczadolabi.drug.Drug
import com.eczadolabi.scan.BoxText
import com.eczadolabi.scan.ScanInfo
import java.time.LocalDate

/** İlaç bilgileri. Buradaki işlemlerin hepsi dokunarak yapılır; yazı yazmak "Düzenle"dedir. */
@Composable
fun DetailScreen(
    item: Item,
    scan: ScanInfo?,
    lookup: (String) -> Drug?,
    onScanUsed: () -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onScanBox: () -> Unit,
    onAddBox: (BoxDraft) -> Unit,
    onSetBox: (BoxDraft) -> Unit,
    onDeleteBox: (String) -> Unit,
) {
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
                "Dikkat: okunan barkod listede “$brand” olarak görünüyor." else ""
            scanned = BoxDraft(expiry = read.expiry, barcode = read.barcode, serial = read.serial)
        }
        onScanUsed()
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (medicine.photo.isNotEmpty()) Photo(
                medicine.photo,
                Modifier.size(220.dp).align(Alignment.CenterHorizontally).clip(MaterialTheme.shapes.large),
            )
            OutlinedButton(onEdit, Modifier.fillMaxWidth().height(52.dp)) { Text("İlaç bilgilerini düzenle") }
            Text(medicine.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            val details = listOf(medicine.strength, medicine.form).filter { it.isNotEmpty() }.joinToString(" · ")
            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.titleMedium)
            Info("Etken madde", medicine.ingredient)
            Info("Üretici", medicine.manufacturer)
            Info("Not", medicine.note)

            Text("Kutular (${item.boxes.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (item.boxes.isNotEmpty()) Text(
                "Tarihini değiştirmek ya da silmek için kutuya dokunun.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            item.boxes.forEachIndexed { index, box -> BoxRow(index, box) { editing = box.id } }
            if (notice.isNotEmpty()) Text(notice, color = MaterialTheme.colorScheme.primary)
            Button({ notice = ""; choosing = true }, Modifier.fillMaxWidth().height(60.dp)) {
                Text("+ Kutu ekle", style = MaterialTheme.typography.titleMedium)
            }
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
        confirmButton = { TextButton({ choosing = false }) { Text("Vazgeç") } },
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
            confirmButton = { TextButton({ scanned = null; onAddBox(box) }) { Text("Ekle") } },
            dismissButton = { TextButton({ scanned = null }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun Info(label: String, value: String) {
    if (value.isEmpty()) return
    Column {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(value)
    }
}

@Composable
private fun BoxRow(index: Int, box: Box, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("${index + 1}. kutu", fontWeight = FontWeight.Bold)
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
                if (onDelete != null) TextButton(onDelete) { Text("Bu kutuyu sil", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                { onSave(if (month == null) "" else "%02d/%d".format(month, year)) },
                enabled = (month == null) == (year == null),
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Vazgeç") } },
    )
}
