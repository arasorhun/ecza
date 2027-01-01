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
import com.eczadolabi.data.FullBackup
import com.eczadolabi.data.Profile
import com.eczadolabi.data.ProfileRepository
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
    var pending by remember { mutableStateOf<Pair<List<String>, ByteArray>?>(null) }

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
        it?.let { uri ->
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.use { s -> s.readBytes() } }.getOrNull()
                }
                val full = bytes?.let(FullBackup::unwrap)
                if (full != null) pending = full
                else run { if (bytes == null) "Bu dosya okunamadı. Dolabınız değişmedi." else restore(context, bytes, me.cabinetId) }
            }
        }
    }
    val saveFull = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        it?.let { uri -> run { backup(context, uri, me, full = true) } }
    }

    // Kimlikli yedek bu telefonun yerini alır; önce sorulur.
    pending?.let { (fields, records) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Bu, ${fields[0]} adlı kişinin telefon yedeği") },
            text = { Text("Yalnızca kendi eski telefonunuzsa devam edin. Bu telefon ${fields[0]} olarak ayarlanacak.") },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Evet, geri yükle") {
                        pending = null
                        scope.launch {
                            val (name, deviceId, cabinetId, cabinetName, role) = fields
                            val message2 = withContext(Dispatchers.IO) { restore(context, records, cabinetId) }
                            // Kimlik, kayıtlar sorunsuz yazıldıysa değişir.
                            if (message2.startsWith("Yedek yüklendi")) ProfileRepository(context.applicationContext)
                                .restore(Profile(name, deviceId, cabinetId, cabinetName, role == "admin", fields[5]))
                            message = message2
                        }
                    }
                    BigOutlinedButton("Vazgeç") { pending = null }
                }
            },
        )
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
            Text("Uygulamayı silmeden önce bunu kullanın. Dosyada aile anahtarı vardır, kimseye göndermeyin.")
            OutlinedButton({ saveFull.launch("EczaDolabi-tasima-${LocalDate.now()}.eczayedek") }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !busy) {
                Text("Yeniden kurulum yedeği al")
            }
            if (message.isNotEmpty()) Text(message)
        }
    }
}

private fun backup(context: Context, uri: Uri, me: Profile, full: Boolean = false): String = try {
    val records = SyncSession.backup(RoomStore(context) { me.cabinetId })
    val bytes = if (!full) records else FullBackup.wrap(
        listOf(me.name, me.deviceId, me.cabinetId, me.cabinetName, if (me.admin) "admin" else "member", me.key), records,
    )
    val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
    out.use { it.write(bytes) }
    "Yedek kaydedildi."
} catch (e: Exception) {
    "Yedek kaydedilemedi."
}

private fun restore(context: Context, bytes: ByteArray, cabinetId: String): String = try {
    val records = SyncSession.readBackup(bytes)
    RoomStore(context) { cabinetId }.apply(records)
    "Yedek yüklendi: ${records.medicines.count { !it.deleted }} ilaç. Daha yeni kayıtlar korundu."
} catch (e: Exception) {
    "Bu dosya okunamadı. Dolabınız değişmedi."
}
