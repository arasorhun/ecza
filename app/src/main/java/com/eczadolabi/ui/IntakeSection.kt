package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Intake
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

/** "İçtim" düğmesi ve bu ilacın kullanım geçmişi. Uygulama yalnız beyanı kaydeder. */
@Composable
fun IntakeSection(medicineId: String, userName: String, allExpired: Boolean) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).intakes() }
    val all by remember { dao.observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf("") }
    var message by remember(medicineId) { mutableStateOf("") }
    val history = all.filter { it.medicineId == medicineId && !it.cancelled }
    val people = all.map { it.person }.distinct().filter { it != userName }.take(5)

    fun take(person: String) {
        val now = System.currentTimeMillis()
        // Yanlışlıkla iki kez basmaya karşı.
        if (history.any { it.person == person && now - it.takenAt < 60_000 }) {
            message = "$person için az önce kaydedildi."
            return
        }
        message = "Kaydedildi: $person"
        scope.launch { dao.upsert(Intake(UUID.randomUUID().toString(), medicineId, person, now, false)) }
    }

    if (allExpired) Text("Dikkat: kayıtlı kutuların tarihi geçmiş.", color = MaterialTheme.colorScheme.error)
    Button({ take(userName) }, Modifier.fillMaxWidth().height(72.dp), shape = MaterialTheme.shapes.medium) {
        Text("✓ İçtim", style = MaterialTheme.typography.headlineSmall)
    }
    BigOutlinedButton("Başkası içti") { other = ""; asking = true }
    if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.primary)

    if (history.isNotEmpty()) {
        Text("Kullanım geçmişi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val format = SimpleDateFormat("d MMMM HH:mm", Locale("tr", "TR"))
        history.take(5).forEach { intake ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(intake.person, fontWeight = FontWeight.Bold)
                    Text(format.format(Date(intake.takenAt)))
                }
                OutlinedButton({ message = ""; scope.launch { dao.upsert(intake.copy(cancelled = true)) } }, Modifier.height(52.dp)) {
                    Text("İptal et")
                }
            }
        }
    }

    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Kim içti?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                people.forEach { person -> BigOutlinedButton(person) { asking = false; take(person) } }
                OutlinedTextField(other, { other = it.take(30) }, label = { Text("Başka bir isim") }, singleLine = true)
                if (other.isNotBlank()) BigButton("Kaydet") { asking = false; take(other.trim()) }
            }
        },
        confirmButton = { BigOutlinedButton("Vazgeç") { asking = false } },
    )
}
