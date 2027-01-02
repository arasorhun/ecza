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
import com.eczadolabi.data.MY_HOME
import com.eczadolabi.data.saveCabinetName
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
    val added = records.filter { it.medicineId == HOME_MARK && !it.cancelled }
    val list = homes(medicines.map { it.home } + added.map { storedHome(it.person) })
    var name by remember { mutableStateOf("") }
    val cabinet = rememberCabinetName()
    var renaming by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }

    /** "Benim evim" dolabın adıdır; öteki evlerde ilaçlar da yeni ada taşınır. */
    fun rename(old: String, to: String) {
        val deviceId = context.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty()
        val clean = to.trim().take(30)
        if (clean.isEmpty()) return
        scope.launch {
            if (old == MY_HOME) db.saveCabinetName(clean, deviceId)
            else {
                val stored = storedHome(clean)
                if (stored.isEmpty() || stored == cabinet || homeName(stored) in list) return@launch
                val now = System.currentTimeMillis()
                medicines.filter { homeName(it.home) == old }.forEach {
                    db.medicines().upsert(it.copy(home = stored, updatedAt = now, updatedBy = deviceId, version = it.version + 1))
                }
                added.filter { homeName(storedHome(it.person)) == old }.forEach { db.intakes().upsert(it.copy(cancelled = true)) }
                db.intakes().upsert(Intake("ev-${UUID.randomUUID()}", HOME_MARK, stored, now, false))
            }
        }
    }

    renaming?.let { old ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Dolap adı") },
            text = {
                OutlinedTextField(newName, { newName = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Kaydet") { rename(old, newName); renaming = null }
                    BigOutlinedButton("Vazgeç") { renaming = null }
                }
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onSelect != null && list.size > 1) BigOutlinedButton("Tümü") { onSelect("") }
        list.forEach { home ->
            val count = medicines.count { homeName(it.home) == home }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val shown = homeLabel(home, cabinet)
                if (onSelect != null) OutlinedButton({ onSelect(home) }, Modifier.weight(1f).heightIn(min = 60.dp)) { Text("$shown · $count kayıt") }
                else Text("$shown · $count kayıt", Modifier.weight(1f))
                OutlinedButton({ newName = shown; renaming = home }, Modifier.height(52.dp)) { Text("Adı değiştir") }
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
            if (stored.isNotEmpty() && stored != cabinet && homeName(stored) !in list) scope.launch {
                db.intakes().upsert(Intake("ev-${UUID.randomUUID()}", HOME_MARK, stored, System.currentTimeMillis(), false))
            }
        }
    }
}

@Composable
fun HomesCard() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
