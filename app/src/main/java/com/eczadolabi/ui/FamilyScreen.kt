package com.eczadolabi.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.ui.text.font.FontWeight
import com.eczadolabi.data.Profile
import com.eczadolabi.sync.nearbyPermissions
import android.graphics.Bitmap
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
            Text("Ayarlar", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(rememberCabinetName(), style = MaterialTheme.typography.headlineSmall)
        Text("${me.name} · ${if (me.admin) "yönetici" else "üye"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Sık gerekenler açık; ötekiler dokununca genişler.
        PairScreen(state, vm, canInvite = true)
        Expandable("Eşitleme") { SyncCard(me, vm) }
        Expandable("Dolaplar ve dolap adı") { HomesCard() }
        Expandable("İlaç kullananlar ve alerjiler") { PeopleCard(me.name) }
        Expandable("İlaç listesi güncelleme") { DrugCard() }
        Expandable("Yedekleme") { BackupCard(me) }
        AboutFooter()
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
            "${me.name}, dolabı kurmuş kişinin telefonunda alttaki “Ayarlar” sekmesine, sonra “Aile üyesi ekle”ye basılsın. Çıkan kodu okutun.",
            textAlign = TextAlign.Center,
        )
        PairScreen(state, vm, canInvite = false)
    }
}

@Composable
private fun SyncCard(me: Profile, vm: PairingViewModel) {
    val sync by vm.sync.collectAsStateWithLifecycle()
    // Önce izin, sonra Bluetooth'u açma isteği (izinsiz istek Android 12+ sürümünde çöker).
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshRadios()
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.all { it }) enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Eşitleme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (me.key.isEmpty()) Text(
                if (me.admin) "Eşitlemeyi başlatmak için aile üyesini bir kez daha ekleyin."
                else "Eşitlemeyi başlatmak için “QR ile aileye katıl” ile bir kez daha katılın. İlaçlarınız silinmez.",
                color = MaterialTheme.colorScheme.error,
            )
            Text("Wi-Fi: " + if (sync.wifi) "açık" else "ağ yok")
            Text("Bluetooth: " + if (sync.bluetooth) "açık" else "kullanılmıyor")
            Text(syncText(sync), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Telefonlar yan yanayken ya da aynı Wi-Fi'deyken kendiliğinden eşitlenir.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            BackgroundSyncSwitch()
            if (!sync.bluetooth) TextButton({ permissions.launch(nearbyPermissions()) }) { Text("Bluetooth ile de eşitle") }
        }
    }
}

@Composable
private fun PairScreen(state: PairState, vm: PairingViewModel, canInvite: Boolean) {
    var pending by rememberSaveable { mutableStateOf<String?>(null) }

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
    // Bluetooth isteğe bağlı: reddedilirse Wi-Fi ile devam edilir.
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        proceed()
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.all { it }) enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        else proceed()
    }
    fun start(action: String) {
        pending = action
        if (vm.bluetoothReady()) proceed() else permissions.launch(nearbyPermissions())
    }

    when (state) {
        PairState.Idle -> {
            if (canInvite) BigButton("Aile üyesi ekle") { start("host") }
            BigButton("QR ile aileye katıl") { start("join") }
        }
        is PairState.ShowingQr -> {
            Text("Diğer telefonda “QR ile aileye katıl”a basıp bu kodu okutun.", textAlign = TextAlign.Center)
            val bitmap = remember(state.qr) { qrBitmap(state.qr) }
            Image(bitmap.asImageBitmap(), "Davet QR kodu", Modifier.fillMaxWidth().aspectRatio(1f))
            Text("Kalan süre: ${state.secondsLeft} sn")
        }
        PairState.Connecting -> Busy("Diğer telefona bağlanılıyor…")
        is PairState.Added -> Text("${state.peer} aileye katıldı (${state.via}).")
        is PairState.Joined -> Text("${state.from} adlı kişinin dolabına katıldınız (${state.via}).")
        is PairState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
    }

    if (state != PairState.Idle) {
        val done = state is PairState.Added || state is PairState.Joined || state is PairState.Failed
        OutlinedButton(onClick = vm::cancel, Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (done) "Tamam" else "İptal")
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
