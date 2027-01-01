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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.personName
import com.eczadolabi.data.HOME_MARK
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

/** "İçtim" ve "Başkası içti" düğmeleri. Uygulama yalnız beyanı kaydeder. */
@Composable
fun IntakeSection(medicineId: String, userName: String, allergic: Map<String, List<String>>, allExpired: Boolean) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).intakes() }
    val all by remember { dao.observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf("") }
    var typingName by remember { mutableStateOf(false) }
    var message by remember(medicineId) { mutableStateOf("") }
    var savedId by remember(medicineId) { mutableStateOf("") }
    val history = all.filter { it.medicineId == medicineId && !it.cancelled }
    val me = personName(userName)
    val current = all.filter { !it.cancelled && it.medicineId != HOME_MARK }.map { personName(it.person) }.toSet()
    // "Aile" ekranından kaldırılan kişi listede kalmasın.
    val removed = all.filter { it.cancelled && it.medicineId.isEmpty() }.map { personName(it.person) }.toSet() -
        all.filter { !it.cancelled && it.medicineId.isEmpty() }.map { personName(it.person) }.toSet()
    val people = (current - removed - me).sorted()

    var confirm by remember { mutableStateOf<String?>(null) }

    fun record(person: String) {
        val now = System.currentTimeMillis()
        // Yanlışlıkla iki kez basmaya karşı.
        if (history.any { personName(it.person) == person && now - it.takenAt < 60_000 }) {
            message = "$person için az önce kaydedildi."
            savedId = ""
            return
        }
        message = "Kaydedildi: $person"
        savedId = UUID.randomUUID().toString()
        val record = Intake(savedId, medicineId, person, now, false)
        scope.launch { dao.upsert(record) }
    }

    /** Alerjisi eşleşen kişi için önce sorulur. */
    fun take(person: String) {
        if (person in allergic) confirm = person else record(person)
    }

    confirm?.let { person ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("⚠ Alerji uyarısı") },
            text = { Text("$person için ${allergic[person].orEmpty().joinToString()} alerjisi kayıtlı. İçildi olarak yazılsın mı?") },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Vazgeç") { confirm = null }
                    BigOutlinedButton("Yine de kaydet") { confirm = null; record(person) }
                }
            },
        )
    }

    if (allExpired) Text("Dikkat: kayıtlı kutuların tarihi geçmiş.", color = MaterialTheme.colorScheme.error)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Button({ take(me) }, Modifier.weight(3f).height(72.dp), shape = MaterialTheme.shapes.medium) {
            Text("✓ İçtim", style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedButton(
            { other = ""; typingName = people.isEmpty(); asking = true },
            Modifier.weight(2f).height(72.dp), shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(8.dp),
        ) { Text("Başkası içti", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
    }
    if (message.isNotEmpty() && all.none { it.id == savedId && it.cancelled }) Text(message, color = MaterialTheme.colorScheme.primary)

    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Kim içti?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                people.forEach { person -> BigOutlinedButton(person) { asking = false; take(person) } }
                if (!typingName) BigOutlinedButton("Diğer (elle yaz)") { typingName = true }
                else {
                    OutlinedTextField(other, { other = it.take(30) }, label = { Text("İsim") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                    if (other.isNotBlank()) BigButton("Kaydet") { asking = false; take(personName(other)) }
                }
            }
        },
        confirmButton = { BigOutlinedButton("Vazgeç") { asking = false } },
    )
}

/** Son kullanımlar; kalabalık etmesin diye detay ekranının en altında. */
@Composable
fun IntakeHistory(medicineId: String) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).intakes() }
    val all by remember { dao.observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val history = all.filter { it.medicineId == medicineId && !it.cancelled }
    if (history.isEmpty()) return

    Expandable("Kullanım geçmişi") {
    val format = SimpleDateFormat("d MMMM HH:mm", Locale("tr", "TR"))
    history.take(5).forEach { intake ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(personName(intake.person), fontWeight = FontWeight.Bold)
                Text(format.format(Date(intake.takenAt)))
            }
            OutlinedButton({ scope.launch { dao.upsert(intake.copy(cancelled = true)) } }, Modifier.height(52.dp)) {
                Text("İptal et")
            }
        }
    }
    }
}
