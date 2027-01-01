package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.Item
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.isStock
import com.eczadolabi.data.saveStock
import com.eczadolabi.data.stock
import com.eczadolabi.scan.BoxText
import kotlinx.coroutines.launch

/** Azalan ya da azalıyor olabilecek ilaçlar: ilaç kimliği → uyarı yazısı. */
@Composable
fun stockWarnings(items: List<Item>): Map<String, String> {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val intakes by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    val records = courses.filter { it.isStock }.associateBy { it.medicineId }
    return items.mapNotNull { item ->
        val id = item.medicine.id
        val stock = records[id]?.stock() ?: return@mapNotNull null
        val uses = intakes.filter { !it.cancelled && it.medicineId == id }.map { it.takenAt }
        stock.warning(uses, item.boxes.map { it.createdAt })?.let { id to it }
    }.toMap()
}

/** Kalan adet. Kullanıcı sayıyı ve her seferde kaç tane kullanıldığını girmeden tahmin yapılmaz. */
@Composable
fun StockSection(item: Item) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val intakes by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val deviceId = remember { context.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty() }
    var editing by remember { mutableStateOf(false) }
    val id = item.medicine.id
    val stock = courses.firstOrNull { it.isStock && it.medicineId == id }?.stock()
    val uses = intakes.filter { !it.cancelled && it.medicineId == id }.map { it.takenAt }
    val boxes = item.boxes.map { it.createdAt }
    val left = stock?.remaining(uses, boxes)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (left != null) "📦 Kalan: $left adet" else "📦 Kalan adet bilinmiyor",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            if (stock != null && stock.capacity > 0) Text("Bir kutuda ${stock.capacity} adet")
            val lens = item.medicine.form == BoxText.LENS
            val use = if (lens) "Her takışta" else "Her kullanımda"
            if (stock != null && stock.perUse > 0) Text("$use ${stock.perUse} adet düşülür")
            if (stock != null && stock.count >= 0 && stock.perUse == 0) Text("$use kaç adet olduğunu seçmediniz; sayı düşülmez.")
            stock?.warning(uses, boxes)?.let { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            BigOutlinedButton(if (left != null) "Adedi düzelt" else "Adet bilgisi gir") { editing = true }
        }
    }

    if (editing) {
        var capacity by remember { mutableStateOf(stock?.capacity?.takeIf { it > 0 }?.toString().orEmpty()) }
        var count by remember { mutableStateOf(left?.toString().orEmpty()) }
        var perUse by remember { mutableStateOf(stock?.perUse?.takeIf { it > 0 }?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Adet bilgisi") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Şu an toplam kaç adet kaldı?", count) { count = it }
                    if (item.medicine.form == BoxText.LENS) {
                        Text("Her takışta kutudan kaç lens alıyorsunuz?", fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("1" to "1 (tek göz)", "2" to "2 (iki göz)").forEach { (value, name) ->
                                FilterChip(perUse == value, { perUse = value }, { Text(name) }, Modifier.height(48.dp))
                            }
                        }
                    } else NumberField("Her kullanımda kaç adet?", perUse) { perUse = it }
                    NumberField("Bir kutuda kaç adet var?", capacity) { capacity = it }
                    Text("Bilmediğinizi boş bırakın.")
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Kaydet") {
                        editing = false
                        scope.launch {
                            db.saveStock(id, count.toIntOrNull() ?: -1, capacity.toIntOrNull() ?: 0, perUse.toIntOrNull() ?: 0, deviceId)
                        }
                    }
                    BigOutlinedButton("Vazgeç") { editing = false }
                }
            },
        )
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    Text(label, fontWeight = FontWeight.Bold)
    OutlinedTextField(
        value, { onChange(it.filter(Char::isDigit).take(3)) }, Modifier.fillMaxWidth(), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
