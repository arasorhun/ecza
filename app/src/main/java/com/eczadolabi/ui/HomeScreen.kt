@file:OptIn(ExperimentalMaterial3Api::class)

package com.eczadolabi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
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
import com.eczadolabi.data.db.Medicine
import com.eczadolabi.search.TurkishSearch
import com.eczadolabi.sync.SyncStatus
import java.time.LocalDate

enum class Filter(val label: String) { ALL("Tümü"), SOON("Yaklaşan"), PAST("Geçmiş") }

private val Orange = Color(0xFFB45309)
private val Green = Color(0xFF2E7D4F)

fun syncText(sync: SyncStatus): String {
    if (sync.lastTime == 0L) return "Henüz eşitlenmedi"
    val time = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("tr", "TR")).format(java.util.Date(sync.lastTime))
    return "Son eşitleme: $time · ${sync.lastPeer} · ${sync.lastVia}"
}

private fun Medicine.state() = expiryState(expiry, LocalDate.now())

@Composable
fun Home(
    me: Profile,
    medicines: List<Medicine>?,
    sync: SyncStatus,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onList: (Filter) -> Unit,
    onFamily: () -> Unit,
) {
    val context = LocalContext.current
    val drugStatus by remember { DrugRepository.get(context) }.status.collectAsStateWithLifecycle()
    val all = medicines.orEmpty()
    val soon = all.count { it.state() == ExpiryState.SOON }
    val past = all.count { it.state() == ExpiryState.PAST }
    val attention = all.filter { it.state() == ExpiryState.PAST || it.state() == ExpiryState.SOON }
        .sortedBy { parseExpiry(it.expiry) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Merhaba, ${me.name}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(me.cabinetName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            TextButton(onFamily, contentPadding = PaddingValues(0.dp)) {
                Text(if (me.key.isEmpty()) "Eşitleme kapalı: aileyi yeniden bağlayın" else syncText(sync))
            }
            if (drugStatus.broken.isNotEmpty()) BrokenNotice(drugStatus)
        }
        item {
            Card(
                onClick = { onList(Filter.ALL) },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Blue, contentColor = Color.White),
            ) {
                Column(Modifier.padding(24.dp)) {
                    Text("${all.size}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text("kayıtlı ilaç", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Count(soon, "Yaklaşan (30 gün)", Color(0xFFFFEDD5), Color(0xFF8A3B06), Modifier.weight(1f)) { onList(Filter.SOON) }
                Count(past, "Tarihi geçmiş", Color(0xFFFCE1E4), Color(0xFF9B1C2E), Modifier.weight(1f)) { onList(Filter.PAST) }
            }
        }
        item {
            Button(onAdd, Modifier.fillMaxWidth().height(60.dp)) {
                Icon(Icons.Filled.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Yeni ilaç ekle", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (attention.isNotEmpty()) {
            item { Text("Dikkat isteyenler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(attention, key = { it.id }) { MedicineCard(it) { onOpen(it.id) } }
        } else if (medicines != null && all.isEmpty()) {
            item { Empty("Dolabınız henüz boş.") }
        }
    }
}

@Composable
private fun Count(count: Int, label: String, background: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick, modifier, colors = CardDefaults.cardColors(containerColor = background, contentColor = content)) {
        Column(Modifier.padding(16.dp)) {
            Text("$count", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, maxLines = 2, minLines = 2)
        }
    }
}

@Composable
fun MedicineList(
    medicines: List<Medicine>?,
    query: String,
    filter: Filter,
    onQuery: (String) -> Unit,
    onFilter: (Filter) -> Unit,
    onOpen: (String) -> Unit,
) {
    val filtered = medicines.orEmpty().filter {
        when (filter) {
            Filter.ALL -> true
            Filter.SOON -> it.state() == ExpiryState.SOON
            Filter.PAST -> it.state() == ExpiryState.PAST
        }
    }
    val shown = TurkishSearch.filterSorted(filtered, query, { it.name }, { it.ingredient })
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("İlaçlarım", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item {
            OutlinedTextField(
                query, onQuery, Modifier.fillMaxWidth(),
                placeholder = { Text("İlaç veya etken madde ara") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton({ onQuery("") }) { Icon(Icons.Filled.Close, "Temizle") }
                },
                singleLine = true,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter.entries.forEach {
                    FilterChip(selected = filter == it, onClick = { onFilter(it) }, label = { Text(it.label) })
                }
            }
        }
        if (medicines != null && shown.isEmpty()) item { Empty("Gösterilecek ilaç yok.") }
        items(shown, key = { it.id }) { MedicineCard(it) { onOpen(it.id) } }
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
private fun MedicineCard(medicine: Medicine, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val picture = Modifier.size(84.dp).clip(MaterialTheme.shapes.medium)
            if (medicine.photo.isNotEmpty()) Photo(medicine.photo, picture)
            else Box(picture.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Text(
                    medicine.name.take(1).uppercase(java.util.Locale("tr", "TR")),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    medicine.name, style = MaterialTheme.typography.titleLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val details = listOf(medicine.strength, medicine.form).filter { it.isNotEmpty() }.joinToString(" · ")
                if (details.isNotEmpty()) Text(details, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Renk tek başına anlam taşımasın: yanında her zaman yazı var.
                val (text, color) = when (medicine.state()) {
                    ExpiryState.PAST -> "● Tarihi geçmiş ${medicine.expiry}" to MaterialTheme.colorScheme.error
                    ExpiryState.SOON -> "● Yaklaşıyor ${medicine.expiry}" to Orange
                    ExpiryState.OK -> "● SKT ${medicine.expiry}" to Green
                    ExpiryState.NONE -> "SKT girilmemiş" to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(text, color = color)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
