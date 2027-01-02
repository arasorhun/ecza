package com.eczadolabi.ui

import com.eczadolabi.data.homes
import com.eczadolabi.data.homeName
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eczadolabi.R
import androidx.compose.ui.platform.LocalContext
import com.eczadolabi.drug.DrugRepository
import com.eczadolabi.scan.ScanScreen

private const val HOME = "home"
private const val FAMILY = "family"
private const val LIST = "list"
private const val NEW = "new"
private const val EDIT = "edit:"
private const val SCAN = "scan"
private const val SCAN_FOR = "scanfor:"
private const val SCAN_LABEL = "scanlabel:"
private const val DETAIL = "detail:"
private const val ADD_BOX = "addbox:"
private const val LEAFLET = "leaflet:"

@Composable
fun App(pairing: PairingViewModel, cabinet: CabinetViewModel) {
    val profileState by pairing.profile.collectAsStateWithLifecycle()
    val items by cabinet.items.collectAsStateWithLifecycle()
    // Kamera açılıp kapanırken formda yazılanlar kaybolmasın.
    val forms = rememberSaveableStateHolder()
    var scanFromForm by rememberSaveable { mutableStateOf(false) }
    // Detaydan geri dönülecek ekran.
    var detailFrom by rememberSaveable { mutableStateOf(HOME) }
    var leafletFrom by rememberSaveable { mutableStateOf(LIST) }
    var route by rememberSaveable { mutableStateOf(HOME) }
    var query by rememberSaveable { mutableStateOf("") }
    // Ana sayfa ve listede gösterilen ev; boşsa hepsi.
    var home by rememberSaveable { mutableStateOf("") }
    val homeList = homes(items.orEmpty().map { it.medicine.home } + rememberAddedHomes())
    var choosingHome by remember { mutableStateOf(false) }
    if (choosingHome) HomesDialog({ home = it }) { choosingHome = false }
    val shownHome = if (home in homeList && homeList.size > 1) home else ""
    val shown = if (shownHome.isEmpty()) items else items?.filter { homeName(it.medicine.home) == shownHome }
    val homeCard: @Composable () -> Unit = {
        val cabinetName = rememberCabinetName()
        HomeSelector(
            homeLabel(shownHome.ifEmpty { if (homeList.size > 1) "Tüm dolaplar" else homeList.first() }, cabinetName),
            shown.orEmpty().count { it.medicine.form != com.eczadolabi.scan.BoxText.SUPPLY },
        ) { choosingHome = true }
    }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val sync by pairing.sync.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) {
            val me = profileState.profile
            val context = LocalContext.current
            if (me != null && me.cabinetId.isNotEmpty()) UpdateQuestion()
            if (me != null && me.key.isNotEmpty()) BackgroundSetup()
            if (me != null && me.cabinetId.isNotEmpty()) AllergyAsk(me.name)
            if (me != null) AlarmPermission()
            when {
                !profileState.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                me == null -> Welcome(
                    onCreate = { name, cabinetName -> pairing.createCabinet(name, cabinetName) },
                    onJoin = { pairing.createProfile(it) },
                )
                me.cabinetId.isEmpty() -> JoinScreen(me, pairing)
                route == FAMILY -> Tabs(route, { pairing.cancel(); route = it }) {
                    FamilyScreen(me, pairing) { pairing.cancel(); route = HOME }
                }
                route == LIST -> Tabs(route, { route = it }) {
                    BackHandler { route = HOME }
                    MedicineList(
                        shown, query, filter,
                        onQuery = { query = it },
                        onFilter = { filter = it },
                        onOpen = { detailFrom = LIST; route = DETAIL + it },
                        onLeaflet = { leafletFrom = LIST; route = LEAFLET + it },
                        homeCard = homeCard,
                    )
                }
                route.startsWith(LEAFLET) -> {
                    BackHandler { route = leafletFrom }
                    LeafletScreen(route.removePrefix(LEAFLET)) { route = leafletFrom }
                }
                route.startsWith(DETAIL) -> {
                    val id = route.removePrefix(DETAIL)
                    val back = { cabinet.clearScan(); route = detailFrom }
                    BackHandler { back() }
                    val item = items?.firstOrNull { it.medicine.id == id }
                    val drugs = remember { DrugRepository.get(context) }
                    if (item != null) DetailScreen(
                        item, me.name, cabinet.scan,
                        lookup = { drugs.db.byBarcode(it) },
                        onScanUsed = { cabinet.clearScan() },
                        onBack = back,
                        onEdit = { forms.removeState(EDIT + id); route = EDIT + id },
                        onScanBox = {
                            cabinet.clearScan()
                            cabinet.scanName = item.medicine.name
                            route = ADD_BOX + id
                        },
                        onAddBox = { cabinet.addBoxes(id, listOf(it), me) },
                        onSetBox = { cabinet.setBox(id, it, me) },
                        onDeleteBox = { cabinet.deleteBox(it, me) },
                        onLeaflet = { leafletFrom = DETAIL + id; route = LEAFLET + it },
                        askFull = cabinet.askFull == id,
                        onAskedFull = { cabinet.askFull = "" },
                        label = cabinet.label.takeIf { cabinet.labelFor == id },
                        onLabelUsed = { cabinet.label = null },
                        onScanLabel = {
                            cabinet.clearScan()
                            cabinet.label = null
                            cabinet.scanName = item.medicine.name
                            route = SCAN_LABEL + id
                        },
                    )
                }
                route.startsWith(SCAN_LABEL) -> {
                    val id = route.removePrefix(SCAN_LABEL)
                    val drugs = remember { DrugRepository.get(context) }
                    BackHandler { route = DETAIL + id }
                    ScanScreen(
                        lookup = { drugs.db.byBarcode(it) },
                        similar = { name, strength -> drugs.db.similar(name, strength) },
                        isListed = { drugs.db.hasBrand(it) },
                        fixedName = cabinet.scanName,
                        onDone = { info, _, _ ->
                            cabinet.label = info.label
                            cabinet.labelFor = id
                            if (info.label == null) Toast.makeText(context, "Etikette kullanım bilgisi okunamadı", Toast.LENGTH_LONG).show()
                            route = DETAIL + id
                        },
                        onManual = { route = DETAIL + id },
                    )
                }
                route == SCAN || route.startsWith(SCAN_FOR) || route.startsWith(ADD_BOX) -> {
                    val target = when {
                        route == SCAN -> NEW
                        route.startsWith(ADD_BOX) -> DETAIL + route.removePrefix(ADD_BOX)
                        else -> EDIT + route.removePrefix(SCAN_FOR)
                    }
                    val cancel = { route = if (route == SCAN && !scanFromForm) HOME else target }
                    BackHandler { cancel() }
                    val drugs = remember { DrugRepository.get(context) }
                    ScanScreen(
                        lookup = { drugs.db.byBarcode(it) },
                        similar = { name, strength -> drugs.db.similar(name, strength) },
                        isListed = { drugs.db.hasBrand(it) },
                        fixedName = if (route == SCAN && !scanFromForm) "" else cabinet.scanName,
                        onDone = { info, picture, own ->
                            cabinet.scan = info
                            // Kayıtlı ilaca kutu eklerken hemen, yeni ilaçta kaydederken yazılır.
                            if (route.startsWith(ADD_BOX)) {
                                val target = route.removePrefix(ADD_BOX)
                                cabinet.rememberCapacity(target, info.count)
                                if (info.form == com.eczadolabi.scan.BoxText.LENS) cabinet.fillStrength(target, info.strength)
                            } else cabinet.capacity = info.count
                            cabinet.label = info.label
                            cabinet.labelFor = when {
                                route.startsWith(ADD_BOX) -> route.removePrefix(ADD_BOX)
                                route.startsWith(SCAN_FOR) -> route.removePrefix(SCAN_FOR)
                                else -> ""
                            }
                            if (picture != null) {
                                cabinet.scanPicture = picture
                                cabinet.scanPictureOwn = own
                            }
                            route = target
                        },
                        onManual = { route = target },
                    )
                }
                route == NEW || route.startsWith(EDIT) -> {
                    val key = route
                    val id = if (key == NEW) null else key.removePrefix(EDIT)
                    fun leave(to: String) {
                        cabinet.clearScan()
                        forms.removeState(key)
                        route = to
                    }
                    val back = { leave(if (id == null) HOME else DETAIL + id) }
                    BackHandler { back() }
                    val item = items?.firstOrNull { it.medicine.id == id }
                    if (id == null || item != null) forms.SaveableStateProvider(key) {
                        MedicineForm(
                            item, items.orEmpty(), cabinet.scan, cabinet.scanPicture, cabinet.scanPictureOwn,
                            onScanUsed = { cabinet.scan = null },
                            onScan = { name ->
                                cabinet.scanName = name
                                scanFromForm = true
                                route = if (id == null) SCAN else SCAN_FOR + id
                            },
                            onBack = back,
                            onDelete = item?.let { { cabinet.delete(it.medicine.id, me); leave(HOME) } },
                            onAddTo = { other, boxes ->
                                cabinet.addBoxes(other, boxes, me)
                                cabinet.labelFor = other
                                Toast.makeText(context, "Kutu eklendi", Toast.LENGTH_SHORT).show()
                                detailFrom = HOME
                                leave(DETAIL + other)
                            },
                            startHome = shownHome,
                            scannedCount = cabinet.capacity,
                        ) { draft, usePhoto, full, left, owners ->
                            cabinet.save(id, draft, usePhoto, me, full, left, owners) { saved ->
                                // Etiket okunduysa doğrudan o ilacın hatırlatma ekranı açılır.
                                if (cabinet.label != null) {
                                    cabinet.labelFor = saved
                                    detailFrom = HOME
                                    route = DETAIL + saved
                                }
                            }
                            back()
                        }
                    }
                }
                else -> Tabs(HOME, { route = it }) {
                    Home(
                        me, shown, sync,
                        onAdd = {
                            cabinet.clearScan()
                            cabinet.capacity = 0
                            cabinet.label = null
                            forms.removeState(NEW)
                            scanFromForm = false
                            route = SCAN
                        },
                        onOpen = { detailFrom = HOME; route = DETAIL + it },
                        onList = { filter = it; query = ""; route = LIST },
                        onFamily = { pairing.cancel(); route = FAMILY },
                        homeCard = homeCard,
                    )
                }
            }
        }
    }
}

/** Alt gezinme çubuğu: yalnız çalışan bölümler. */
@Composable
private fun Tabs(route: String, onSelect: (String) -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, windowInsets = WindowInsets(0)) {
            listOf(
                Triple(HOME, "Ana Sayfa", Icons.Filled.Home),
                Triple(LIST, "İlaçlar", Icons.AutoMirrored.Filled.List),
                Triple(FAMILY, "Ayarlar", Icons.Filled.Settings),
            ).forEach { (target, label, icon) ->
                NavigationBarItem(
                    selected = route == target,
                    onClick = { if (route != target) onSelect(target) },
                    icon = { Icon(icon, null) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun Welcome(onCreate: (String, String) -> Unit, onJoin: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var cabinetName by rememberSaveable { mutableStateOf("Bizim Dolap") }
    var creating by rememberSaveable { mutableStateOf(false) }
    BackHandler(creating) { creating = false }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(96.dp))
        Text("Ecza Dolabım", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            "Evdeki ilaçlar tek yerde. Bilgiler yalnız ailenizin telefonlarında.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            name, { name = it.take(30) }, Modifier.fillMaxWidth(),
            label = { Text("Adınız") }, singleLine = true,
        )
        if (creating) OutlinedTextField(
            cabinetName, { cabinetName = it.take(40) }, Modifier.fillMaxWidth(),
            label = { Text("Dolabın adı") }, singleLine = true,
        )
        Button(
            onClick = { if (creating) onCreate(name, cabinetName) else creating = true },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            enabled = name.isNotBlank(),
        ) { Text(if (creating) "Dolabımı oluştur" else "Yeni dolap kur", style = MaterialTheme.typography.titleMedium) }
        if (!creating) OutlinedButton(
            onClick = { onJoin(name) },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            enabled = name.isNotBlank(),
        ) { Text("Ailemin dolabına katıl", style = MaterialTheme.typography.titleMedium) }
    }
}
