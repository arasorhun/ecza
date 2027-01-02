@file:OptIn(ExperimentalMaterial3Api::class)

package com.eczadolabi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.eczadolabi.drug.Purpose
import com.eczadolabi.scan.BoxText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eczadolabi.drug.DrugRepository
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.Profile
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.ownerId
import com.eczadolabi.data.owners
import com.eczadolabi.data.Item
import com.eczadolabi.search.TurkishSearch
import com.eczadolabi.sync.SyncStatus
import java.time.LocalDate

enum class Filter(val label: String) { ALL("Tümü"), SOON("Yaklaşan"), PAST("Geçmiş") }

private val Orange = Color(0xFFD97706)
private val Green = Color(0xFF22A45D)
private val Red = Color(0xFFD92D3A)

fun syncText(sync: SyncStatus): String {
    if (sync.lastTime == 0L) return "Henüz eşitlenmedi"
    val time = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("tr", "TR")).format(java.util.Date(sync.lastTime))
    return "Son eşitleme: $time · ${sync.lastPeer} · ${sync.lastVia}"
}

/** En yakın son kullanma tarihi; kartta ve listelerde bu görünür. */
private val Item.nearest: String
    get() = boxes.map { it.expiry }.filter { parseExpiry(it) != null }.minByOrNull { parseExpiry(it)!! }.orEmpty()

private fun Item.has(state: ExpiryState) = boxes.any { expiryState(it.expiry, LocalDate.now()) == state }

@Composable
fun Home(
    me: Profile,
    items: List<Item>?,
    sync: SyncStatus,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onList: (Filter) -> Unit,
    onFamily: () -> Unit,
    homeCard: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val drugStatus by remember { DrugRepository.get(context) }.status.collectAsStateWithLifecycle()
    val all = items.orEmpty()
    val soon = all.count { it.has(ExpiryState.SOON) }
    val past = all.count { it.has(ExpiryState.PAST) }
    val attention = all.filter { it.has(ExpiryState.PAST) || it.has(ExpiryState.SOON) }
        .sortedBy { parseExpiry(it.nearest) }
    val warnings = stockWarnings(all)
    val running = all.filter { it.medicine.id in warnings }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Merhaba, ${me.name}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onFamily) { Icon(Icons.Filled.Person, "Aile ve ayarlar") }
            }
            Text(
                if (me.key.isEmpty()) "Eşitleme kapalı: aileyi yeniden bağlayın" else syncText(sync),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
            if (drugStatus.broken.isNotEmpty()) BrokenNotice(drugStatus)
        }
        item { homeCard() }
        item { UpdateCard() }
        item { UpcomingCard(all, onOpen) }
        item {
            Card(
                onClick = { onList(Filter.ALL) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = DeepBlue, contentColor = Color.White),
            ) {
                Row(
                    Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(BrightBlue, DeepBlue))).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillMark(Modifier.size(40.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("${all.count { it.medicine.form != BoxText.SUPPLY }}", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("kayıtlı ilaç çeşidi", style = MaterialTheme.typography.titleMedium)
                        val supplies = all.count { it.medicine.form == BoxText.SUPPLY }
                        if (supplies > 0) Text("+ $supplies malzeme")
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Count(soon, "Yaklaşan (30 gün)", Icons.Filled.DateRange, Orange, Color(0xFFFFF0DC), Modifier.weight(1f)) { onList(Filter.SOON) }
                Count(past, "Tarihi geçmiş", Icons.Filled.Warning, Red, Color(0xFFFDE5E8), Modifier.weight(1f)) { onList(Filter.PAST) }
            }
        }
        item {
            Button(onAdd, Modifier.fillMaxWidth().height(60.dp), shape = MaterialTheme.shapes.medium) {
                Icon(Icons.Filled.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Yeni ilaç ekle", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (running.isNotEmpty()) {
            item { Text("Azalan kutular", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            // Aynı ilaç aşağıda da olabilir; liste anahtarı ayrı olmalı.
            items(running, key = { "az:" + it.medicine.id }) {
                MedicineCard(it, warnings[it.medicine.id].orEmpty()) { onOpen(it.medicine.id) }
            }
        }
        if (attention.isNotEmpty()) {
            item { Text("Dikkat isteyenler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(attention, key = { it.medicine.id }) { MedicineCard(it) { onOpen(it.medicine.id) } }
        } else if (items != null && all.isEmpty()) {
            item { Empty("Dolabınız henüz boş.") }
        }
    }
}

/** Gösterilen dolap; dokununca liste açılır. */
@Composable
fun HomeSelector(name: String, count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = DeepBlue, contentColor = Color.White),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(BrightBlue), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Home, null, Modifier.size(28.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("$count ilaç")
            }
            Icon(Icons.Filled.KeyboardArrowDown, "Dolap değiştir", Modifier.size(32.dp))
        }
    }
}

/** İki renkli hap işareti. */
@Composable
fun PillMark(modifier: Modifier, first: Color = Color.White, second: Color = Color(0xFFA9CBFF)) {
    Canvas(modifier) {
        val w = size.width * 0.42f
        val h = size.height * 0.96f
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        rotate(45f) {
            val round = CornerRadius(w / 2)
            drawRoundRect(second, Offset(left, top), Size(w, h), round)
            clipRect(0f, 0f, size.width, size.height / 2) { drawRoundRect(first, Offset(left, top), Size(w, h), round) }
        }
    }
}

@Composable
private fun Count(
    count: Int, label: String, icon: ImageVector, accent: Color, background: Color, modifier: Modifier, onClick: () -> Unit,
) {
    Card(onClick, modifier, colors = CardDefaults.cardColors(containerColor = background, contentColor = Color(0xFF17202E))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Text("$count", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Text(label, maxLines = 2, minLines = 2)
        }
    }
}

@Composable
fun MedicineList(
    items: List<Item>?,
    query: String,
    filter: Filter,
    onQuery: (String) -> Unit,
    onFilter: (Filter) -> Unit,
    onOpen: (String) -> Unit,
    onLeaflet: (String) -> Unit,
    homeCard: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val drugs = remember { DrugRepository.get(context) }
    val all = items.orEmpty()
    val codes = remember(query) { Purpose.codes(query) }
    // "ağrı" gibi bir amaç yazıldıysa dolaptaki ilaçların grubuna da bakılır.
    val groups = remember(all, codes) {
        if (codes.isEmpty()) emptySet() else all.filter { item ->
            val m = item.medicine
            Purpose.matches(drugs.db.atcOf(item.boxes.map { it.barcode }, m.name, m.ingredient), codes)
        }.map { it.medicine.id }.toSet()
    }
    val filtered = all.filter {
        when (filter) {
            Filter.ALL -> true
            Filter.SOON -> it.has(ExpiryState.SOON)
            Filter.PAST -> it.has(ExpiryState.PAST)
        }
    }
    val byText = TurkishSearch.filterSorted(filtered, query, { it.medicine.name }, { it.medicine.ingredient })
    val shown = byText + filtered.filter { it.medicine.id in groups && it !in byText }
    var others by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf("") }
    val catalogue = remember(query, others) { if (others) drugs.db.catalogue(query) else emptyList() }
    val owned = all.map { BoxText.key(it.medicine.name) }.toSet()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("İlaçlarım", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item { homeCard() }
        item {
            OutlinedTextField(
                query, onQuery, Modifier.fillMaxWidth(),
                placeholder = { Text("İlaç ya da şikayet") },
                supportingText = { Text("Örnek: parol, ağrı, mide", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton({ onQuery("") }) { Icon(Icons.Filled.Close, "Temizle") }
                },
                singleLine = true, shape = MaterialTheme.shapes.medium,
            )
        }
        item {
            TabRow(selectedTabIndex = filter.ordinal, containerColor = Color.Transparent) {
                Filter.entries.forEach { f ->
                    val count = when (f) {
                        Filter.ALL -> all.size
                        Filter.SOON -> all.count { it.has(ExpiryState.SOON) }
                        Filter.PAST -> all.count { it.has(ExpiryState.PAST) }
                    }
                    Tab(selected = filter == f, onClick = { onFilter(f) }, text = { Text("${f.label} ($count)", maxLines = 1) })
                }
            }
        }
        if (items != null && shown.isEmpty()) item { Empty("Dolapta eşleşen ilaç yok.") }
        items(shown, key = { it.medicine.id }) { MedicineCard(it) { onOpen(it.medicine.id) } }
        if (query.length >= 3) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Elimde olmayanları da göster", Modifier.weight(1f))
                    Switch(others, { others = it })
                }
            }
            if (others) item {
                Text(
                    if (catalogue.isEmpty()) "Listede eşleşen ilaç yok."
                    else "Bu bir öneri değildir. Aynı gruptaki ilaçlar birbirinin yerine kullanılmaz; " +
                        "kullanmadan önce hekiminize ya da eczacınıza danışın. Güçlü ağrı kesiciler listelenmez.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(catalogue, key = { "k:" + it.first }) { (ingredient, products) ->
                Card(
                    onClick = { open = if (open == ingredient) "" else ingredient },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(ingredient.replaceFirstChar { it.titlecase(java.util.Locale("tr", "TR")) }, fontWeight = FontWeight.Bold)
                        if (open != ingredient) Text(
                            "${products.size} ürün · ${products.take(3).joinToString { it.name.substringBefore(' ') }}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        else products.take(40).forEach { drug ->
                            val mine = BoxText.key(drug.shortName) in owned
                            BigOutlinedButton(drug.shortName + if (mine) " (dolapta)" else "") { onLeaflet(drug.shortName) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(
        text, Modifier.fillMaxWidth().padding(top = 48.dp),
        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MedicineCard(item: Item, warning: String = "", onClick: () -> Unit) {
    val medicine = item.medicine
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val picture = Modifier.size(80.dp).clip(MaterialTheme.shapes.medium)
            if (medicine.photo.isNotEmpty()) Photo(medicine.photo, picture)
            else Box(picture.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                PillMark(Modifier.size(44.dp), MaterialTheme.colorScheme.primary, BrightBlue)
            }
            Spacer(Modifier.width(14.dp))
            val expiry = item.nearest
            // Renk tek başına anlam taşımasın: yanında her zaman yazı var.
            val (text, color) = when (expiryState(expiry, LocalDate.now())) {
                ExpiryState.PAST -> "Tarihi geçmiş: $expiry" to Red
                ExpiryState.SOON -> "Yaklaşıyor: $expiry" to Orange
                ExpiryState.OK -> "SKT: $expiry" to Green
                ExpiryState.NONE -> "SKT girilmemiş" to Color(0xFF8A93A3)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    medicine.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val context = LocalContext.current
                val courses by remember { AppDatabase.get(context).courses().observeAll() }.collectAsState(emptyList())
                val owners = courses.firstOrNull { it.id == ownerId(medicine.id) }?.owners.orEmpty()
                if (owners.isNotEmpty()) Text("👤 ${owners.joinToString()}", fontWeight = FontWeight.Bold)
                val details = listOf(medicine.home, medicine.form, "${item.boxes.size} kutu").filter { it.isNotEmpty() }.joinToString(" · ")
                Text(details, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text, color = if (color == Green) MaterialTheme.colorScheme.onSurfaceVariant else color)
                if (warning.isNotEmpty()) Text(warning, color = Red, fontWeight = FontWeight.Bold)
                if (allergyMatches(item.medicine, item.boxes.map { it.barcode }).isNotEmpty()) {
                    Text("⚠ Alerji uyarısı", color = Red, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.size(12.dp).background(color, CircleShape))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
