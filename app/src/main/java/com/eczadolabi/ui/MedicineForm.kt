@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.eczadolabi.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.eczadolabi.data.BoxDraft
import com.eczadolabi.data.Item
import com.eczadolabi.data.MedicineDraft
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.ownerId
import com.eczadolabi.data.owners
import com.eczadolabi.data.personName
import com.eczadolabi.data.homeName
import com.eczadolabi.data.homes
import com.eczadolabi.data.storedHome
import com.eczadolabi.data.ScanMerge
import com.eczadolabi.data.answer
import com.eczadolabi.data.mergeScan
import com.eczadolabi.drug.Drug
import com.eczadolabi.drug.DrugRepository
import com.eczadolabi.scan.BoxText
import com.eczadolabi.scan.ScanInfo

private val FORMS = listOf("Tablet", "Kapsül", "Şurup", "Damla", "Krem", "Sprey", BoxText.SUPPLY, BoxText.LENS, "Diğer")

@Composable
fun MedicineForm(
    existing: Item?,
    all: List<Item>,
    scan: ScanInfo?,
    picture: Bitmap?,
    ownPicture: Boolean,
    onScanUsed: () -> Unit,
    onScan: (String) -> Unit,
    onBack: () -> Unit,
    onDelete: (() -> Unit)?,
    onAddTo: (String, List<BoxDraft>) -> Unit,
    startHome: String = "",
    /** Kameranın kutuda okuduğu adet. */
    scannedCount: Int = 0,
    /** Bir kutudaki adet (0: sorulmadı), toplam kalan (-1: dolu), ilacın sahipleri (null: değişmedi). */
    onSave: (MedicineDraft, Boolean, Int, Int, List<String>?) -> Unit,
) {
    val medicine = existing?.medicine
    var home by rememberSaveable { mutableStateOf(homeName(medicine?.home ?: storedHome(startHome))) }
    val addedHomes = rememberAddedHomes()
    var otherHome by rememberSaveable { mutableStateOf("") }
    var typingHome by rememberSaveable { mutableStateOf(false) }
    val cabinetName = rememberCabinetName()
    val chosenHome = if (typingHome && otherHome.isNotBlank()) storedHome(otherHome) else storedHome(home)
    var name by rememberSaveable { mutableStateOf(medicine?.name.orEmpty()) }
    var strength by rememberSaveable { mutableStateOf(medicine?.strength.orEmpty()) }
    var form by rememberSaveable { mutableStateOf(medicine?.form.orEmpty()) }
    var ingredient by rememberSaveable { mutableStateOf(medicine?.ingredient.orEmpty()) }
    var manufacturer by rememberSaveable { mutableStateOf(medicine?.manufacturer.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(medicine?.note.orEmpty()) }
    var boxes by rememberSaveable {
        mutableStateOf(
            ArrayList(
                existing?.boxes?.map { BoxDraft(it.id, it.expiry, it.barcode, it.serial) } ?: listOf(BoxDraft())
            )
        )
    }
    var removed by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var ask by rememberSaveable { mutableStateOf<ScanMerge.Ask?>(null) }
    var notice by rememberSaveable { mutableStateOf("") }
    // Kayıtlı resmin yerine yenisi ancak istenirse geçer.
    var newPhoto by rememberSaveable { mutableStateOf(medicine?.photo.isNullOrEmpty()) }
    // Otomatik kare eskisinin yerine sorulmadan geçmez; elle çekilen geçer.
    LaunchedEffect(picture) { if (picture != null && ownPicture) newPhoto = true }

    // Kameradan gelenler boş alanları doldurur; kutu tarihi farklıysa sorulur.
    LaunchedEffect(scan) {
        val read = scan ?: return@LaunchedEffect
        name = name.ifEmpty { read.name }
        form = form.ifEmpty { read.form }
        // Lenste kutudan yeni okunan numara geçerlidir.
        strength = if (read.form == BoxText.LENS) BoxText.mergeSpecs(strength, read.strength)
        else strength.ifEmpty { read.strength }
        ingredient = ingredient.ifEmpty { read.ingredient }
        manufacturer = manufacturer.ifEmpty { read.manufacturer }
        val current = boxes.map { it.copy(expiry = normalizeExpiry(it.expiry) ?: it.expiry) }
        when (val result = mergeScan(current, BoxDraft(expiry = read.expiry, barcode = read.barcode, serial = read.serial))) {
            is ScanMerge.Done -> {
                boxes = ArrayList(result.boxes)
                notice = if (read.expiry.isEmpty()) "" else "Okunan son kullanma: ${read.expiry}. Kaydet'e basınca yazılır."
            }
            is ScanMerge.Ask -> ask = result
        }
        onScanUsed()
    }

    val context = LocalContext.current
    val drugs = remember { DrugRepository.get(context) }
    // Öneriler yalnız kullanıcı adı elle yazarken görünür.
    var typing by remember { mutableStateOf(false) }
    val suggestions = remember(name, typing) { if (typing) drugs.db.search(name) else emptyList() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var matches by remember { mutableStateOf<List<Drug>?>(null) }
    var picked by remember { mutableStateOf<Drug?>(null) }

    fun strengthOf(drug: Drug) = BoxText.strength(listOf(drug.name))
    fun formOf(drug: Drug) = BoxText.form(listOf(drug.name))

    /** overwrite: kullanıcının yazdıklarının yerine listedekiler geçsin. */
    fun take(drug: Drug, overwrite: Boolean) {
        fun merge(mine: String, listed: String) = if (listed.isNotEmpty() && (overwrite || mine.isEmpty())) listed else mine
        name = merge(name, drug.shortName)
        ingredient = merge(ingredient, drug.realIngredient)
        manufacturer = merge(manufacturer, drug.company)
        strength = merge(strength, strengthOf(drug))
        form = merge(form, formOf(drug))
    }

    fun differences(drug: Drug): List<String> = listOf(
        Triple("Ad", name, drug.shortName),
        Triple("Etken madde", ingredient, drug.realIngredient),
        Triple("Üretici", manufacturer, drug.company),
        Triple("Doz", strength, strengthOf(drug)),
        Triple("Biçim", form, formOf(drug)),
    ).filter { (_, mine, listed) -> mine.isNotEmpty() && listed.isNotEmpty() && BoxText.key(mine) != BoxText.key(listed) }
        .map { (label, mine, listed) -> "$label: $mine → $listed" }

    // Yeni eklenen ilaç dolapta zaten varsa ikinci kart açmak yerine kutu eklensin.
    val duplicate = if (existing != null) null else {
        // Aynı ilaç başka evde ayrı karttır.
        val here = all.filter { it.medicine.home == chosenHome }
        val barcodes = boxes.map { it.barcode }.filter { it.isNotEmpty() }.toSet()
        here.firstOrNull { other -> other.boxes.any { it.barcode in barcodes } }
            ?: here.firstOrNull {
                name.isNotBlank() && BoxText.key(it.medicine.name) == BoxText.key(name) &&
                    BoxText.key(it.medicine.strength) == BoxText.key(strength)
            }
    }
    val valid = boxes.all { normalizeExpiry(it.expiry) != null }
    fun ready() = boxes.map { it.copy(expiry = normalizeExpiry(it.expiry).orEmpty()) }
    /** Kaydederken kutunun dolu olup olmadığı soruluyorsa bir kutudaki adet. */
    var full by remember { mutableStateOf(0) }
    var owners by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var otherOwner by rememberSaveable { mutableStateOf("") }
    var counting by rememberSaveable { mutableStateOf(false) }
    var remaining by rememberSaveable { mutableStateOf("") }
    val db = remember { AppDatabase.get(context) }
    val courses by remember { db.courses().observeAll() }.collectAsState(emptyList())
    val records by remember { db.intakes().observeAll() }.collectAsState(emptyList())
    val chosenOwners = owners ?: courses.firstOrNull { medicine != null && it.id == ownerId(medicine.id) }?.owners.orEmpty()
    val people = (records.filter { it.medicineId == "" && !it.cancelled }.map { it.person } + chosenOwners).distinct().sorted()
    fun finish(capacity: Int, left: Int = -1) {
        val typed = personName(otherOwner)
        val all = if (typed.isEmpty()) owners else ArrayList((chosenOwners + typed).distinct())
        onSave(MedicineDraft(name, ingredient, strength, form, manufacturer, note, ready(), removed, chosenHome), newPhoto, capacity, left, all)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
            Text(
                if (existing == null) "Yeni ilaç" else "İlacı düzenle",
                Modifier.weight(1f).padding(start = 8.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            if (onDelete != null) IconButton({ confirmDelete = true }) { Icon(Icons.Filled.Delete, "İlacı sil") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val image = Modifier.size(120.dp).align(Alignment.CenterHorizontally).clip(MaterialTheme.shapes.medium)
            val saved = medicine?.photo.orEmpty()
            if (picture != null && newPhoto) Image(picture.asImageBitmap(), "Kutu resmi", image)
            else if (saved.isNotEmpty()) Photo(saved, image)
            if (picture != null && saved.isNotEmpty()) BigOutlinedButton(if (newPhoto) "Eski resim kalsın" else "Yeni çekilen resmi kullan") {
                newPhoto = !newPhoto
            }
            OutlinedButton({ onScan(name) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Kutuyu kamerayla okut") }
            if (notice.isNotEmpty()) Text(notice, color = MaterialTheme.colorScheme.primary)
            if (duplicate != null) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("“${duplicate.medicine.name}” dolapta zaten var (${duplicate.boxes.size} kutu).")
                    Button(
                        { onAddTo(duplicate.medicine.id, ready()) },
                        Modifier.fillMaxWidth().height(52.dp),
                        enabled = valid && boxes.isNotEmpty(),
                    ) { Text("Ona kutu olarak ekle") }
                }
            }
            if (form != BoxText.SUPPLY) {
                Text("Kimin ilacı? (isteğe bağlı)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { person ->
                        FilterChip(
                            person in chosenOwners,
                            { owners = ArrayList(if (person in chosenOwners) chosenOwners - person else chosenOwners + person) },
                            { Text(person) }, Modifier.height(48.dp),
                        )
                    }
                }
                Field("Listede yoksa adını yazın", otherOwner) { otherOwner = it.take(30) }
            }
            Text("Hangi evde?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                homes(all.map { it.medicine.home } + addedHomes + storedHome(home)).forEach { option ->
                    FilterChip(
                        selected = !typingHome && home == option,
                        onClick = { home = option; typingHome = false },
                        label = { Text(homeLabel(option, cabinetName)) },
                        modifier = Modifier.height(48.dp),
                    )
                }
                FilterChip(typingHome, { typingHome = !typingHome }, { Text("Diğer (elle yaz)") }, Modifier.height(48.dp))
            }
            if (typingHome) Field("Ev adı (ör. Babam)", otherHome) { otherHome = it.take(30) }
            Field("İlaç adı", name) { name = it; typing = true }
            suggestions.forEach { drug ->
                BigOutlinedButton(drug.shortName) { take(drug, overwrite = true); typing = false }
            }
            if (name.isNotBlank() && form != BoxText.LENS) BigOutlinedButton("Listeden tamamla") {
                typing = false
                val listed = boxes.mapNotNull { drugs.db.byBarcode(it.barcode) }.distinctBy { it.shortName }
                matches = listed.ifEmpty { drugs.db.similar(name, strength) }
            }
            Field(if (form == BoxText.LENS) "Derece (PWR), BC, çap (DIA)" else "Doz (ör. 500 mg)", strength, KeyboardCapitalization.None) { strength = it }

            Text("Kutular", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            boxes.forEachIndexed { index, box ->
                val normalized = normalizeExpiry(box.expiry)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        box.expiry,
                        { typed ->
                            boxes = ArrayList(boxes).also { it[index] = box.copy(expiry = typed.take(7)) }
                            notice = ""
                        },
                        Modifier.weight(1f),
                        label = { Text("${index + 1}. kutu son kullanma") }, singleLine = true, isError = normalized == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = {
                            Text(
                                when {
                                    normalized == null -> "Yalnız rakam yazın. Örnek: 0627"
                                    normalized.isEmpty() -> "Ay ve yıl: 0627 → 06/2027"
                                    else -> "Kaydedilecek: $normalized"
                                }
                            )
                        },
                    )
                    IconButton({
                        if (box.id.isNotEmpty()) removed = ArrayList(removed + box.id)
                        boxes = ArrayList(boxes).also { it.removeAt(index) }
                    }) { Icon(Icons.Filled.Delete, "${index + 1}. kutuyu sil") }
                }
            }
            BigOutlinedButton("+ Kutu ekle") { boxes = ArrayList(boxes + BoxDraft()) }

            Text("Türü (flaster, bandaj için “Malzeme”; kontakt lens için “Lens”)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FORMS.forEach { option ->
                    FilterChip(
                        selected = form == option,
                        onClick = { form = if (form == option) "" else option },
                        label = { Text(option) },
                    )
                }
            }
            if (form != BoxText.LENS && form != BoxText.SUPPLY) Field("Etken madde", ingredient) { ingredient = it }
            Field("Üretici", manufacturer) { manufacturer = it }
            OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Not") }, minLines = 3)
        }
        Button(
            onClick = {
                val listed = boxes.firstNotNullOfOrNull { drugs.db.byBarcode(it.barcode) }
                val size = listed?.let { BoxText.count(listOf(it.name)) }?.takeIf { it > 0 } ?: scannedCount
                if (existing == null && form != BoxText.SUPPLY && size > 0) full = size else finish(0)
            },
            modifier = Modifier.fillMaxWidth().padding(20.dp).height(60.dp),
            enabled = name.isNotBlank() && valid,
        ) { Text("Kaydet", style = MaterialTheme.typography.titleMedium) }
    }

    ask?.let { question ->
        val read = question.scanned.expiry
        val sameDate = question.canAdd && question.replace.any { boxes.getOrNull(it)?.expiry == read }
        fun reply(index: Int?) {
            val current = boxes.map { it.copy(expiry = normalizeExpiry(it.expiry) ?: it.expiry) }
            boxes = ArrayList(answer(current, question, index))
            notice = "Okunan son kullanma: $read. Kaydet'e basınca yazılır."
            ask = null
        }
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("Okunan son kullanma: $read") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sameDate) {
                        Text("Bu tarihte bir kutu zaten var. Bu ikinci bir kutu mu?")
                        Button({ reply(null) }, Modifier.fillMaxWidth()) { Text("Evet, yeni kutu") }
                    } else {
                        Text("Kayıttaki tarih farklı. Ne yapılsın?")
                        question.replace.forEach { index ->
                            val old = boxes.getOrNull(index)?.expiry.orEmpty()
                            Button({ reply(index) }, Modifier.fillMaxWidth()) { Text("${index + 1}. kutu: $old yerine $read") }
                        }
                        if (question.canAdd) OutlinedButton({ reply(null) }, Modifier.fillMaxWidth()) { Text("Yeni kutu olarak ekle") }
                    }
                }
            },
            confirmButton = {
                BigOutlinedButton(if (sameDate) "Hayır, aynı kutu" else "Eskisi kalsın") {
                    // Aynı kutuysa okunan barkod ve seri numarası yine de yazılır.
                    if (sameDate) reply(question.replace.first { boxes.getOrNull(it)?.expiry == read }) else ask = null
                }
            },
        )
    }

    matches?.let { list ->
        AlertDialog(
            onDismissRequest = { matches = null },
            title = { Text(if (list.isEmpty()) "Listede bulunamadı" else "Bunlardan hangisi?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.isEmpty()) Text("İlaç adını kutudaki gibi yazıp yeniden deneyin.")
                    list.forEach { drug ->
                        BigOutlinedButton(drug.shortName) {
                            matches = null
                            if (differences(drug).isEmpty()) take(drug, overwrite = false) else picked = drug
                        }
                    }
                }
            },
            confirmButton = { BigOutlinedButton("Vazgeç") { matches = null } },
        )
    }

    picked?.let { drug ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Listedeki bilgiler farklı") },
            text = { Text(differences(drug).joinToString("\n")) },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Listedekini kullan") { take(drug, overwrite = true); picked = null }
                    BigOutlinedButton("Benimkiler kalsın") { take(drug, overwrite = false); picked = null }
                }
            },
        )
    }

    if (full > 0 && !counting) AlertDialog(
        onDismissRequest = { full = 0 },
        title = { Text("Kutudan hiç kullanıldı mı?") },
        text = { Text("Bir kutuda $full adet görünüyor.") },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Hayır, kutu dolu") { val size = full; full = 0; finish(size) }
                BigOutlinedButton("Kullanıldı, kalanı yazayım") { remaining = ""; counting = true }
                BigOutlinedButton("Bilmiyorum") { full = 0; finish(0) }
            }
        },
    )

    if (full > 0 && counting) {
        val most = full * boxes.size.coerceAtLeast(1)
        val left = remaining.toIntOrNull()
        AlertDialog(
            onDismissRequest = { counting = false },
            title = { Text(if (boxes.size > 1) "Toplam kaç adet kaldı?" else "Kutuda kaç adet kaldı?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        remaining, { remaining = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    if (left != null && left > most) Text("En çok $most olabilir.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (left != null && left <= most) BigButton("Kaydet") {
                        val size = full; full = 0; counting = false; finish(size, left)
                    }
                    BigOutlinedButton("Geri") { counting = false }
                }
            },
        )
    }

    if (confirmDelete && onDelete != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("İlaç silinsin mi?") },
        text = { Text("“${medicine?.name}” ve bütün kutuları dolaptan kaldırılacak.") },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Evet, sil") { confirmDelete = false; onDelete() }
                BigOutlinedButton("Vazgeç") { confirmDelete = false }
            }
        },
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, { onChange(it.take(120)) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = capitalization),
    )
}
