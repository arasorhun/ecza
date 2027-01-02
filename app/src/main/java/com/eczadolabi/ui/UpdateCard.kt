package com.eczadolabi.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.sync.SyncEngine
import com.eczadolabi.sync.UpdateState
import java.io.File

/** Ailede daha yeni sürüm varsa indirip kurmayı önerir. */
@Composable
fun UpdateCard() {
    val context = LocalContext.current
    val engine = remember { SyncEngine.get(context) }
    val courses by remember { AppDatabase.get(context).courses().observeAll() }.collectAsState(emptyList())
    val state by engine.update.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val mine = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionCode }
    val newer = courses.filter {
        it.id.startsWith(SyncEngine.VERSION_PREFIX) && (it.times.toIntOrNull() ?: 0) > mine
    }.map { it.id.removePrefix(SyncEngine.VERSION_PREFIX) }.toSet()
    if (newer.isEmpty()) return

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ailede yeni sürüm var", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            when (val s = state) {
                UpdateState.Searching -> Text("Diğer telefon aranıyor… Yakında ve açık olsun.")
                is UpdateState.Downloading -> {
                    Text("İndiriliyor: %${s.percent}")
                    LinearProgressIndicator({ s.percent / 100f }, Modifier.fillMaxWidth())
                }
                is UpdateState.Ready -> BigButton("Kur") { install(context, s.file) }
                else -> {
                    if (s == UpdateState.Failed) Text("İndirilemedi. İki telefonu aynı Wi-Fi'ye bağlayın ya da Bluetooth'u açın.")
                    BigButton("Güncelle") { engine.downloadUpdate(newer) }
                }
            }
        }
    }
}

private fun install(context: Context, file: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        view.clipData = ClipData.newRawUri(file.name, uri)
        context.startActivity(view)
    }.onFailure { Toast.makeText(context, "Kurulum ekranı açılamadı", Toast.LENGTH_LONG).show() }
}
