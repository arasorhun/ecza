package com.eczadolabi.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eczadolabi.sync.SyncEngine

private fun notificationsOn(context: Context) =
    context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

private fun batteryFree(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/** Uzun süre açılmayan uygulamanın izinleri kaldırılmasın (Android 11+). */
private fun keptWhenUnused(context: Context) =
    Build.VERSION.SDK_INT < 30 || context.packageManager.isAutoRevokeWhitelisted

private fun appUri(context: Context) = Uri.parse("package:${context.packageName}")

/** Sistemin tek dokunuşluk "kısıtlama olmadan çalışsın mı" penceresi; açılamazsa pil ayar listesi. */
@SuppressLint("BatteryLife")
private fun askBattery(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri(context))) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
}

private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    }
}

private fun openUnusedSettings(context: Context) {
    runCatching { context.startActivity(Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, appUri(context))) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri(context))) } }
}

/** Aile kurulunca bir kez: gereken izinler baştan istenir. */
@Composable
fun BackgroundSetup() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sync", Context.MODE_PRIVATE) }
    var show by remember {
        mutableStateOf(
            !prefs.getBoolean("askedBackground", false) && SyncEngine.get(context).background &&
                (!notificationsOn(context) || !batteryFree(context))
        )
    }
    fun next() {
        if (!batteryFree(context)) askBattery(context)
    }
    val notification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }
    fun close() {
        prefs.edit().putBoolean("askedBackground", true).apply()
        show = false
    }
    if (show) AlertDialog(
        onDismissRequest = { close() },
        title = { Text("Uygulama kapalıyken de eşitlensin mi?") },
        text = { Text("Aile telefonları birbirini güncel tutabilsin diye iki izin istenecek. Çıkan pencerelerde “İzin ver”e basın.") },
        confirmButton = {
            BigButton("Devam") {
                close()
                if (Build.VERSION.SDK_INT >= 33 && !notificationsOn(context)) notification.launch(Manifest.permission.POST_NOTIFICATIONS)
                else next()
            }
        },
        dismissButton = { BigOutlinedButton("Şimdi değil") { close() } },
    )
}

/** Ayarlar: aç/kapat ve eksik izin varsa doğrudan ilgili ekrana götüren düğmeler. */
@Composable
fun BackgroundSyncSwitch() {
    val context = LocalContext.current
    val engine = remember { SyncEngine.get(context) }
    var on by remember { mutableStateOf(engine.background) }
    var notifications by remember { mutableStateOf(notificationsOn(context)) }
    var battery by remember { mutableStateOf(batteryFree(context)) }
    var kept by remember { mutableStateOf(keptWhenUnused(context)) }
    // Ayar ekranından dönünce durumu yenile.
    LifecycleResumeEffect(Unit) {
        notifications = notificationsOn(context)
        battery = batteryFree(context)
        kept = keptWhenUnused(context)
        onPauseOrDispose { }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Arka planda eşitle", Modifier.weight(1f))
        Switch(on, { on = it; engine.enableBackground(it) })
    }
    if (!on) return
    Text(
        "Bildirim çubuğunda sessiz bir bildirim durur; kapalıyken eşitleme gecikebilir.",
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
    if (!notifications) BigOutlinedButton("Bildirime izin ver") { openNotificationSettings(context) }
    if (!battery) BigOutlinedButton("Kapalıyken çalışmasına izin ver") { askBattery(context) }
    if (!kept) {
        Text("Açılan ekranda “Kullanılmıyorsa izinleri kaldır” seçeneğini kapatın.", style = MaterialTheme.typography.bodyMedium)
        BigOutlinedButton("Uzun süre açılmasa da çalışsın") { openUnusedSettings(context) }
    }
    if (notifications && battery && kept) Text("✓ Gerekli izinler tamam", color = MaterialTheme.colorScheme.primary)
}
