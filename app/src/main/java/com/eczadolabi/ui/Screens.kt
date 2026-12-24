package com.eczadolabi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eczadolabi.R
import com.eczadolabi.scan.ScanScreen

private const val HOME = "home"
private const val FAMILY = "family"
private const val NEW = "new"
private const val EDIT = "edit:"
private const val SCAN = "scan"
private const val SCAN_FOR = "scanfor:"

@Composable
fun App(pairing: PairingViewModel, cabinet: CabinetViewModel) {
    val profileState by pairing.profile.collectAsStateWithLifecycle()
    val medicines by cabinet.medicines.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf(HOME) }
    var query by rememberSaveable { mutableStateOf("") }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) {
            val me = profileState.profile
            when {
                !profileState.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                me == null -> Welcome(pairing::createCabinet)
                route == FAMILY -> FamilyScreen(me, pairing) { pairing.cancel(); route = HOME }
                route == SCAN || route.startsWith(SCAN_FOR) -> {
                    val target = if (route == SCAN) NEW else EDIT + route.removePrefix(SCAN_FOR)
                    BackHandler { route = if (route == SCAN) HOME else target }
                    ScanScreen(
                        onDone = { info, picture ->
                            cabinet.scan = info
                            cabinet.scanPicture = picture
                            route = target
                        },
                        onManual = { route = target },
                    )
                }
                route == NEW -> {
                    val back = { cabinet.clearScan(); route = HOME }
                    BackHandler { back() }
                    MedicineForm(
                        null, cabinet.scan, cabinet.scanPicture,
                        onScan = { route = SCAN },
                        onBack = back,
                        onDelete = null,
                    ) {
                        cabinet.save(null, it, me)
                        route = HOME
                    }
                }
                route.startsWith(EDIT) -> {
                    val back = { cabinet.clearScan(); route = HOME }
                    BackHandler { back() }
                    val item = medicines?.firstOrNull { it.id == route.removePrefix(EDIT) }
                    if (item != null) MedicineForm(
                        item, cabinet.scan, cabinet.scanPicture,
                        onScan = { route = SCAN_FOR + item.id },
                        onBack = back,
                        onDelete = { cabinet.delete(item.id, me); back() },
                    ) {
                        cabinet.save(item.id, it, me)
                        route = HOME
                    }
                }
                else -> Home(
                    me, medicines, query,
                    onQuery = { query = it },
                    onAdd = { cabinet.clearScan(); route = SCAN },
                    onOpen = { route = EDIT + it },
                    onFamily = { route = FAMILY },
                )
            }
        }
    }
}

@Composable
private fun Welcome(onCreate: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var cabinetName by rememberSaveable { mutableStateOf("Bizim Dolap") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(96.dp))
        Text("Ecza Dolabım", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            "Evdeki ilaçlar tek yerde. Bilgiler yalnız bu telefonda.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            name, { name = it.take(30) }, Modifier.fillMaxWidth(),
            label = { Text("Adınız") }, singleLine = true,
        )
        OutlinedTextField(
            cabinetName, { cabinetName = it.take(40) }, Modifier.fillMaxWidth(),
            label = { Text("Dolabın adı") }, singleLine = true,
        )
        Button(
            onClick = { onCreate(name, cabinetName) },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            enabled = name.isNotBlank(),
        ) { Text("Dolabımı oluştur", style = MaterialTheme.typography.titleMedium) }
    }
}
