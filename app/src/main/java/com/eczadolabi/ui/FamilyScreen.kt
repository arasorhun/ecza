package com.eczadolabi.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.eczadolabi.data.Profile
import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private fun nearbyPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.NEARBY_WIFI_DEVICES,
    )
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    else -> arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
}

@Composable
fun FamilyScreen(me: Profile, vm: PairingViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler { if (state != PairState.Idle) vm.cancel() else onBack() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
            Text("Aile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(me.cabinetName, style = MaterialTheme.typography.headlineSmall)
        Text("${me.name} · ${if (me.admin) "yönetici" else "üye"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "Katılan kişi dolaptaki ilaçları alır. Sonradan yapılan değişiklikler henüz kendiliğinden aktarılmaz.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PairScreen(state, vm, canInvite = true)
    }
}

/** İlk açılışta mevcut bir aileye katılma. */
@Composable
fun JoinScreen(me: Profile, vm: PairingViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val back = { if (state != PairState.Idle) vm.cancel() else { vm.forgetName(); Unit } }
    BackHandler { back() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
            Text("Aileye katıl", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(
            "${me.name}, dolabı kurmuş kişinin telefonunda sağ üstteki kişi simgesine, sonra “Aile üyesi ekle”ye basılsın. Çıkan kodu okutun.",
            textAlign = TextAlign.Center,
        )
        PairScreen(state, vm, canInvite = false)
    }
}

@Composable
private fun PairScreen(state: PairState, vm: PairingViewModel, canInvite: Boolean) {
    val context = LocalContext.current
    var bluetoothOff by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var denied by rememberSaveable { mutableStateOf(false) }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let(vm::join)
    }
    fun proceed() {
        when (pending) {
            "host" -> vm.host()
            "join" -> scanner.launch(
                ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setPrompt("Diğer telefondaki QR kodu okutun")
                    .setBeepEnabled(false).setOrientationLocked(false)
            )
        }
        pending = null
    }
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        bluetoothOff = it.resultCode != Activity.RESULT_OK
        if (!bluetoothOff) proceed()
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        denied = grants.values.any { !it }
        if (!denied) {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            when {
                adapter == null -> bluetoothOff = true
                adapter.isEnabled -> { bluetoothOff = false; proceed() }
                else -> enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
        }
    }
    fun start(action: String) {
        pending = action
        permissions.launch(nearbyPermissions())
    }

    when (state) {
        PairState.Idle -> {
            if (canInvite) BigButton("Aile üyesi ekle") { start("host") }
            BigButton("QR ile aileye katıl") { start("join") }
            if (bluetoothOff) Text(
                "Eşleştirme için Bluetooth açık olmalı.",
                color = MaterialTheme.colorScheme.error,
            )
            if (denied) Text(
                "Yakındaki cihaz izinleri verilmedi. Telefon ayarlarından uygulama izinlerini açın.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        is PairState.ShowingQr -> {
            Text("Diğer telefonda “QR ile aileye katıl”a basıp bu kodu okutun.", textAlign = TextAlign.Center)
            val bitmap = remember(state.qr) { qrBitmap(state.qr) }
            Image(bitmap.asImageBitmap(), "Davet QR kodu", Modifier.fillMaxWidth().aspectRatio(1f))
            Text("Kalan süre: ${state.secondsLeft} sn")
        }
        PairState.Searching -> Busy("Diğer telefon aranıyor…")
        is PairState.Confirm -> {
            Text("${state.peer} ile eşleşilsin mi?", style = MaterialTheme.typography.titleLarge)
            Text("İki telefonda da aynı sayı görünmeli:")
            Text(state.digits, style = MaterialTheme.typography.displayMedium)
            if (state.accepted) Busy("Diğer telefonun onayı bekleniyor…")
            else BigButton("Onayla") { vm.accept() }
        }
        PairState.Transferring -> Busy("Dolap aktarılıyor…")
        is PairState.Sent -> Text("${state.peer} aileye katıldı. ${state.count} ilaç gönderildi.")
        is PairState.Received -> Text("${state.from} adlı kişinin dolabına katıldınız. Dolapta ${state.count} ilaç var.")
        is PairState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
    }

    if (state != PairState.Idle) {
        val done = state is PairState.Sent || state is PairState.Received || state is PairState.Failed
        OutlinedButton(onClick = vm::cancel, Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (done) "Ana ekrana dön" else "İptal")
        }
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(64.dp), enabled = enabled) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Busy(text: String) {
    CircularProgressIndicator()
    Text(text, textAlign = TextAlign.Center)
}

/** Beyaz kenarlıklı siyah-beyaz QR; karanlık temada da okunur. */
private fun qrBitmap(text: String, size: Int = 640): Bitmap {
    val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 4)
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(size * size) {
        if (matrix.get(it % size, it / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}
