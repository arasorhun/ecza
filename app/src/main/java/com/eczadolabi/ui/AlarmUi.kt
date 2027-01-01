package com.eczadolabi.ui

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eczadolabi.course.Reminders
import com.eczadolabi.data.db.AppDatabase
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable
fun AlarmScreen(
    courseId: String,
    read: (String) -> Pair<String, String>?,
    onAction: (String) -> Unit,
    onGone: () -> Unit,
) {
    var shown by remember(courseId) { mutableStateOf(read(courseId)) }
    // Bildirimden içildi ya da ertelendiyse bu ekran da kapanır; yoksa iki kez yazılır.
    LaunchedEffect(courseId) {
        delay(1500)
        while (true) {
            shown = read(courseId) ?: break
            delay(1000)
        }
        onGone()
    }
    val (title, text) = shown ?: ("İlaç zamanı" to "")
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.weight(1f))
            Text(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 72.sp, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.weight(1f))
            Button({ onAction(Reminders.TAKE) }, Modifier.fillMaxWidth().height(96.dp), shape = MaterialTheme.shapes.large) {
                Text("İçtim", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton({ onAction(Reminders.SNOOZE) }, Modifier.fillMaxWidth().height(72.dp), shape = MaterialTheme.shapes.large) {
                Text("Ertele (8 dk)", fontSize = 24.sp)
            }
            TextButton({ onAction(Reminders.SKIP) }, Modifier.height(56.dp)) { Text("Atla (içmeyeceğim)") }
        }
    }
}

/** İlaç saati kurulu telefonda alarmın tam ekran açılabilmesi için gereken izni ister. */
@Composable
fun AlarmPermission() {
    val context = LocalContext.current
    val courses by remember { AppDatabase.get(context).courses().observeAll() }.collectAsState(emptyList())
    val prefs = remember { context.getSharedPreferences("sync", 0) }
    val me = prefs.getString("deviceId", "").orEmpty()
    var closed by remember { mutableStateOf(false) }
    val mine = courses.any { !it.ended && it.days >= 0 && me in it.devices.split(",") }
    if (closed || !mine) return

    val manager = context.getSystemService(NotificationManager::class.java)
    val lockScreen = Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
    val overlay = Settings.canDrawOverlays(context)
    if (lockScreen && overlay) return
    val page = if (!lockScreen) Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT else Settings.ACTION_MANAGE_OVERLAY_PERMISSION

    AlertDialog(
        onDismissRequest = { closed = true },
        title = { Text("İlaç alarmı tam ekran açılsın") },
        text = { Text("Açılacak ekranda Ecza Dolabım için izni açıp geri dönün.") },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("İzin ekranını aç") {
                    closed = true
                    val intent = Intent(page, Uri.parse("package:${context.packageName}"))
                    runCatching { context.startActivity(intent) }
                }
                BigOutlinedButton("Şimdi değil") { closed = true }
            }
        },
    )
}
