@file:OptIn(ExperimentalMaterial3Api::class)

package com.eczadolabi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.Profile
import com.eczadolabi.data.db.Medicine
import com.eczadolabi.search.TurkishSearch

@Composable
fun Home(
    me: Profile,
    medicines: List<Medicine>?,
    query: String,
    onQuery: (String) -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onFamily: () -> Unit,
) {
    val shown = TurkishSearch.filterSorted(medicines.orEmpty(), query, { it.name }, { it.ingredient })
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Merhaba, ${me.name}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(me.cabinetName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalIconButton(onFamily, Modifier.size(52.dp)) { Icon(Icons.Filled.Person, "Aile") }
                }
            }
            if (!medicines.isNullOrEmpty()) {
                item {
                    Text("${medicines.size} ilaç kayıtlı", color = MaterialTheme.colorScheme.primary)
                }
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
            }
            when {
                medicines == null -> Unit
                medicines.isEmpty() -> item { Empty("Dolabınız henüz boş.\nİlk ilacı eklemek için aşağıdaki düğmeye basın.") }
                shown.isEmpty() -> item { Empty("Aramanızla eşleşen ilaç yok.") }
                else -> items(shown, key = { it.id }) { MedicineCard(it) { onOpen(it.id) } }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd,
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("İlaç ekle") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun Empty(text: String) {
    Text(
        text, Modifier.fillMaxWidth().padding(top = 64.dp),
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
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (medicine.photo.isNotEmpty()) Photo(medicine.photo, Modifier.size(64.dp).clip(MaterialTheme.shapes.medium))
            else Box(
                Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    medicine.name.take(1).uppercase(java.util.Locale("tr", "TR")),
                    style = MaterialTheme.typography.titleLarge,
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
                parseExpiry(medicine.expiry)?.let { month ->
                    val past = month.isBefore(java.time.YearMonth.now())
                    Text(
                        if (past) "Tarihi geçmiş: ${medicine.expiry}" else "SKT ${medicine.expiry}",
                        color = if (past) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
