package com.eczadolabi.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eczadolabi.drug.DrugRepository
import com.eczadolabi.drug.DrugStatus
import com.eczadolabi.drug.UpdateMode

/** Ayarlar sekmesindeki "İlaç veritabanı" bölümü. */
@Composable
fun DrugCard() {
    val context = LocalContext.current
    val drugs = remember { DrugRepository.get(context) }
    val status by drugs.status.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(drugs::importFile) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("İlaç veritabanı", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("TİTCK listesi: ${status.date} · ${status.count} ürün", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (status.broken.isNotEmpty()) BrokenNotice(status)
            UpdateMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth().clickable { drugs.setMode(mode) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = status.mode == mode, onClick = { drugs.setMode(mode) })
                    Text(mode.label)
                }
            }
            Button({ drugs.update() }, Modifier.fillMaxWidth().height(52.dp), enabled = !status.busy) {
                Text(if (status.busy) "Güncelleniyor…" else "Veritabanını güncelle")
            }
            TextButton({ pick.launch(arrayOf("*/*")) }, enabled = !status.busy) { Text("Dosyadan yükle (Excel)") }
            if (status.message.isNotEmpty()) Text(status.message)
        }
    }
}

@Composable
fun BrokenNotice(status: DrugStatus) {
    val context = LocalContext.current
    Column {
        Text(
            "İlaç listesi güncellenemedi; uygulama güncellemesi gerekiyor. Eski liste (${status.date}) kullanılmaya devam ediyor.",
            color = MaterialTheme.colorScheme.error,
        )
        TextButton({ report(context, status) }, contentPadding = PaddingValues(0.dp)) { Text("Geliştiriciye bildir") }
    }
}

private fun report(context: Context, status: DrugStatus) {
    val text = "Ecza Dolabım: ilaç veritabanı güncellenemedi. Güncelleme gerekiyor.\n" +
        "Sebep: ${status.broken}\nEldeki liste: ${status.date}"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Bildir"))
}

/** "Sor" seçiliyken yeni liste bulunursa. */
@Composable
fun UpdateQuestion() {
    val context = LocalContext.current
    val drugs = remember { DrugRepository.get(context) }
    val status by drugs.status.collectAsStateWithLifecycle()
    val release = status.pending ?: return
    AlertDialog(
        onDismissRequest = drugs::dismissPending,
        title = { Text("Veritabanı güncellemesi var") },
        text = { Text("${release.date} tarihli ilaç listesi yayınlanmış. Güncellensin mi?") },
        confirmButton = { TextButton({ drugs.update() }) { Text("Güncelle") } },
        dismissButton = { TextButton(drugs::dismissPending) { Text("Sonra") } },
    )
}
