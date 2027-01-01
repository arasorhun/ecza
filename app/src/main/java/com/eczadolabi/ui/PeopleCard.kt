package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.allergies
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.isAllergy
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.personName
import java.util.UUID
import kotlinx.coroutines.launch

/** İlaç kullananlar. Telefonu olmayanlar (çocuk, yaşlı) buradan eklenir. */
@Composable
fun PeopleCard(userName: String) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).intakes() }
    val all by remember { dao.observeAll() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    val courses by remember { AppDatabase.get(context).courses().observeAll() }.collectAsState(emptyList())
    var allergyFor by remember { mutableStateOf<String?>(null) }
    fun allergiesOf(person: String) = courses.firstOrNull { it.isAllergy && it.person == person }?.allergies.orEmpty()
    allergyFor?.let { AllergyDialog(it, allergiesOf(it)) { allergyFor = null } }
    val people = all.filter { it.medicineId.isEmpty() && !it.cancelled }.sortedBy { it.person }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("İlaç kullananlar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val me = personName(userName)
            (listOf(me) + people.map { it.person }).distinct().forEach { person ->
                val list = allergiesOf(person)
                OutlinedButton({ allergyFor = person }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("$person · alerji: ${if (list.isEmpty()) "yok / girilmedi" else list.joinToString()}")
                }
            }
            people.forEach { record ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(record.person, Modifier.weight(1f))
                    // Telefonu olanlar buradan silinmez.
                    if (record.id.startsWith("kisi-el-"))
                        OutlinedButton({ scope.launch { dao.upsert(record.copy(cancelled = true)) } }, Modifier.height(52.dp)) { Text("Kaldır") }
                    else Text("telefonu var")
                }
            }
            OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Telefonu olmayan kişi") },
                singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            if (name.isNotBlank()) BigButton("Kişiyi ekle") {
                val added = personName(name)
                name = ""
                if (people.none { it.person == added }) scope.launch {
                    dao.upsert(Intake("kisi-el-${UUID.randomUUID()}", "", added, System.currentTimeMillis(), false))
                }
            }
        }
    }
}
