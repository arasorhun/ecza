@file:OptIn(ExperimentalLayoutApi::class)

package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.Allergy
import com.eczadolabi.data.allergies
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Medicine
import com.eczadolabi.data.isAllergy
import com.eczadolabi.data.personName
import com.eczadolabi.data.saveAllergies
import com.eczadolabi.drug.DrugRepository
import kotlinx.coroutines.launch

/** Kişi → bu ilaçla eşleşen alerjileri. */
@Composable
fun allergyMatches(medicine: Medicine, barcodes: List<String>): Map<String, List<String>> {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val records = courses.filter { it.isAllergy && it.allergies.isNotEmpty() }
    if (records.isEmpty()) return emptyMap()
    val drugs = remember { DrugRepository.get(context) }
    val atc = drugs.db.atcOf(barcodes, medicine.name, medicine.ingredient)
    val listed = barcodes.firstNotNullOfOrNull { drugs.db.byBarcode(it) }?.realIngredient.orEmpty()
    return records.associate { it.person to Allergy.matches(it.allergies, medicine.name, "${medicine.ingredient} $listed", atc) }
        .filterValues { it.isNotEmpty() }
}

@Composable
fun AllergyWarning(matches: Map<String, List<String>>) {
    if (matches.isEmpty()) return
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            matches.forEach { (person, list) ->
                Text("⚠ $person: ${list.joinToString()} alerjisiyle eşleşiyor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text("Kullanmadan önce doktora ya da eczacıya danışın.")
        }
    }
}

/** Alerjisi hiç sorulmamışsa bir kez sorar. */
@Composable
fun AllergyAsk(userName: String) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(null)
    val me = personName(userName)
    val loaded = courses ?: return
    var closed by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("sync", 0) }
    val scope = rememberCoroutineScope()
    if (closed || prefs.getBoolean("allergySkipped", false) || loaded.any { it.isAllergy && it.person == me }) return
    fun skip() {
        prefs.edit().putBoolean("allergySkipped", true).apply()
        closed = true
    }
    if (detail) AllergyDialog(me, emptyList()) { skip() }
    else AlertDialog(
        onDismissRequest = { closed = true },
        title = { Text("Bilinen bir ilaç alerjiniz var mı?") },
        text = { Text("İsteğe bağlı. Sonra Ayarlar > İlaç kullananlar bölümünden de girilebilir.") },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Yok, devam") {
                    scope.launch { db.saveAllergies(me, emptyList(), prefs.getString("deviceId", "").orEmpty()) }
                    closed = true
                }
                BigOutlinedButton("Var") { detail = true }
                BigOutlinedButton("Şimdi geç") { skip() }
            }
        },
    )
}

@Composable
fun AllergyDialog(person: String, current: List<String>, onClose: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(current.filter { it in Allergy.common }.toSet()) }
    var extra by remember { mutableStateOf(current.filterNot { it in Allergy.common }) }
    var other by remember { mutableStateOf("") }
    val drugs = remember { DrugRepository.get(context) }
    val suggestions = remember(other) { drugs.db.allergySuggestions(other) }

    fun save(list: List<String>) {
        val deviceId = context.getSharedPreferences("sync", 0).getString("deviceId", "").orEmpty()
        scope.launch {
            db.saveAllergies(person, list, deviceId)
            onClose()
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("$person: bilinen alerji var mı?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Allergy.common.forEach { name ->
                        FilterChip(name in chosen, { chosen = if (name in chosen) chosen - name else chosen + name }, { Text(name) }, Modifier.height(48.dp))
                    }
                }
                extra.forEach { item ->
                    InputChip(true, { extra = extra - item }, { Text("$item  ✕") }, Modifier.height(48.dp))
                }
                OutlinedTextField(other, { other = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Başka: ilaç ya da etken madde") })
                suggestions.forEach { (label, value) ->
                    OutlinedButton({ extra = (extra + value).distinct(); other = "" }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(label) }
                }
                Text("Uyarı çıkmaması ilacın güvenli olduğu anlamına gelmez.")
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Kaydet") { save(chosen.toList() + (extra + other.split(",").map { it.trim() }.filter { it.isNotEmpty() }).distinct()) }
                BigOutlinedButton("Alerji yok") { save(emptyList()) }
            }
        },
    )
}
