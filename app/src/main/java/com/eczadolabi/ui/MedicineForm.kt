@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.eczadolabi.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import com.eczadolabi.scan.ScanInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.MedicineDraft
import com.eczadolabi.data.db.Medicine

private val FORMS = listOf("Tablet", "Kapsül", "Şurup", "Damla", "Krem", "Sprey", "Diğer")

@Composable
fun MedicineForm(
    existing: Medicine?,
    scan: ScanInfo?,
    picture: Bitmap?,
    onScan: () -> Unit,
    onBack: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (MedicineDraft) -> Unit,
) {
    // Kameradan gelenler yalnız boş alanları doldurur.
    fun pick(saved: String?, read: String?) = saved?.ifEmpty { null } ?: read.orEmpty()
    var name by rememberSaveable { mutableStateOf(pick(existing?.name, scan?.name)) }
    var strength by rememberSaveable { mutableStateOf(pick(existing?.strength, scan?.strength)) }
    var form by rememberSaveable { mutableStateOf(pick(existing?.form, scan?.form)) }
    var ingredient by rememberSaveable { mutableStateOf(pick(existing?.ingredient, scan?.ingredient)) }
    var manufacturer by rememberSaveable { mutableStateOf(existing?.manufacturer ?: "") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var expiry by rememberSaveable { mutableStateOf(pick(existing?.expiry, scan?.expiry)) }
    val expiryOk = expiry.isBlank() || parseExpiry(expiry) != null
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
            Text(
                if (existing == null) "Yeni ilaç" else "İlacı düzenle",
                Modifier.weight(1f).padding(start = 8.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            if (onDelete != null) IconButton({ confirmDelete = true }) { Icon(Icons.Filled.Delete, "Sil") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val box = Modifier.size(120.dp).align(Alignment.CenterHorizontally).clip(MaterialTheme.shapes.medium)
            if (picture != null) Image(picture.asImageBitmap(), "Kutu resmi", box)
            else if (existing != null && existing.photo.isNotEmpty()) Photo(existing.photo, box)
            OutlinedButton(onScan, Modifier.fillMaxWidth().height(52.dp)) { Text("Kutuyu kamerayla okut") }
            Field("İlaç adı", name) { name = it }
            Text("Yalnız ad yeterli, gerisini sonra ekleyebilirsiniz.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Field("Doz (ör. 500 mg)", strength, KeyboardCapitalization.None) { strength = it }
            OutlinedTextField(
                expiry, { expiry = it.take(7) }, Modifier.fillMaxWidth(),
                label = { Text("Son kullanma (AA/YYYY)") }, singleLine = true, isError = !expiryOk,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = if (expiryOk) null else { { Text("Örnek: 06/2027") } },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FORMS.forEach { option ->
                    FilterChip(
                        selected = form == option,
                        onClick = { form = if (form == option) "" else option },
                        label = { Text(option) },
                    )
                }
            }
            Field("Etken madde", ingredient) { ingredient = it }
            Field("Üretici", manufacturer) { manufacturer = it }
            OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Not") }, minLines = 3)
        }
        Button(
            onClick = { val month = parseExpiry(expiry)
                val normal = month?.let { "%02d/%d".format(it.monthValue, it.year) } ?: ""
                onSave(MedicineDraft(name, ingredient, strength, form, manufacturer, note, normal)) },
            modifier = Modifier.fillMaxWidth().padding(20.dp).height(60.dp),
            enabled = name.isNotBlank() && expiryOk,
        ) { Text("Kaydet", style = MaterialTheme.typography.titleMedium) }
    }

    if (confirmDelete && onDelete != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("İlaç silinsin mi?") },
        text = { Text("“${existing?.name}” dolaptan kaldırılacak.") },
        confirmButton = { TextButton({ confirmDelete = false; onDelete() }) { Text("Sil") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Vazgeç") } },
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, { onChange(it.take(80)) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = capitalization),
    )
}
