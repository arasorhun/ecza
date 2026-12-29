package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.HOME_MARK
import com.eczadolabi.data.homeName
import com.eczadolabi.data.homes
import com.eczadolabi.data.storedHome
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Intake
import java.util.UUID
import kotlinx.coroutines.launch

/** Elle eklenmiş evlerin adları (içinde henüz ilaç olmayabilir). */
@Composable
fun rememberAddedHomes(): List<String> {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).intakes() }
    val all by remember { dao.observeAll() }.collectAsState(emptyList())
    return all.filter { it.medicineId == HOME_MARK && !it.cancelled }.map { it.person }
}

/** Evlerin listesi ve yeni ev ekleme. onSelect verilirse eve dokununca o ev gösterilir ("" = hepsi). */
@Composable
fun HomesEditor(onSelect: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val records by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    val medicines by remember { db.medicines().observeActive() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    val added = records.filter { it.medicineId == HOME_MARK && !it.cancelled }
    val list = homes(medicines.map { it.home } + added.map { storedHome(it.person) })

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onSelect != null && list.size > 1) BigOutlinedButton("Tümü") { onSelect("") }
        list.forEach { home ->
            val count = medicines.count { homeName(it.home) == home }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSelect != null) OutlinedButton({ onSelect(home) }, Modifier.weight(1f).heightIn(min = 60.dp)) { Text("$home · $count kayıt") }
                else Text("$home · $count kayıt", Modifier.weight(1f))
                // İçinde ilaç olan ev kaldırılmaz.
                if (count == 0 && added.any { homeName(storedHome(it.person)) == home }) OutlinedButton({
                    scope.launch {
                        added.filter { homeName(storedHome(it.person)) == home }.forEach { db.intakes().upsert(it.copy(cancelled = true)) }
                    }
                }, Modifier.height(52.dp)) { Text("Kaldır") }
            }
        }
        OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Yeni ev / dolap (ör. Babam)") },
            singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        if (name.isNotBlank()) BigButton("Yeni dolap ekle") {
            val stored = storedHome(name)
            name = ""
            if (stored.isNotEmpty() && homeName(stored) !in list) scope.launch {
                db.intakes().upsert(Intake("ev-${UUID.randomUUID()}", HOME_MARK, stored, System.currentTimeMillis(), false))
            }
        }
    }
}

@Composable
fun HomesCard() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Evler (dolaplar)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            HomesEditor()
        }
    }
}

@Composable
fun HomesDialog(onSelect: (String) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Dolaplar") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { HomesEditor { onSelect(it); onClose() } } },
        confirmButton = { BigOutlinedButton("Kapat", onClose) },
    )
}
