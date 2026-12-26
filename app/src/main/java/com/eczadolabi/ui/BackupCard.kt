package com.eczadolabi.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.Profile
import com.eczadolabi.sync.RoomStore
import com.eczadolabi.sync.SyncSession
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ayarlar sekmesindeki yedekleme bölümü. */
@Composable
fun BackupCard(me: Profile) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(action: () -> String) {
        busy = true
        message = ""
        scope.launch {
            message = withContext(Dispatchers.IO) { action() }
            busy = false
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        it?.let { uri -> run { backup(context, uri, me) } }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let { uri -> run { restore(context, uri, me) } }
    }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Yedekleme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "İlaçlar, kutular ve resimler tek dosyaya yazılır. Dosya şifreli değildir.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button({ save.launch("EczaDolabi-${LocalDate.now()}.eczayedek") }, Modifier.fillMaxWidth().height(52.dp), enabled = !busy) {
                Text("Yedek al")
            }
            OutlinedButton({ load.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth().height(52.dp), enabled = !busy) {
                Text("Yedekten yükle")
            }
            if (message.isNotEmpty()) Text(message)
        }
    }
}

private fun backup(context: Context, uri: Uri, me: Profile): String = try {
    val bytes = SyncSession.backup(RoomStore(context) { me.cabinetId })
    val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
    out.use { it.write(bytes) }
    "Yedek kaydedildi."
} catch (e: Exception) {
    "Yedek kaydedilemedi."
}

private fun restore(context: Context, uri: Uri, me: Profile): String = try {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException()
    val records = SyncSession.readBackup(bytes)
    RoomStore(context) { me.cabinetId }.apply(records)
    "Yedek yüklendi: ${records.medicines.count { !it.deleted }} ilaç. Daha yeni kayıtlar korundu."
} catch (e: Exception) {
    "Bu dosya okunamadı. Dolabınız değişmedi."
}
