package com.eczadolabi.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.eczadolabi.sync.SyncEngine

/** Android 13+: eşitleme bildirimi görünsün diye izin bir kez sorulur. */
@Composable
fun NotificationQuestion() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
        val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean("askedNotification", false) && SyncEngine.get(context).background) {
            prefs.edit().putBoolean("askedNotification", true).apply()
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun BackgroundSyncSwitch() {
    val context = LocalContext.current
    val engine = remember { SyncEngine.get(context) }
    var on by remember { mutableStateOf(engine.background) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Arka planda eşitle", Modifier.weight(1f))
        Switch(on, { on = it; engine.enableBackground(it) })
    }
    if (on) Text(
        "Bildirim çubuğunda sessiz bir bildirim durur; arka planda eşitleme gecikebilir. " +
            "Çalışmıyorsa telefonun pil ayarlarından bu uygulamaya kısıtlama koymayın. Telefon yeniden başlayınca uygulamayı bir kez açın.",
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
}
