@file:OptIn(ExperimentalLayoutApi::class)

package com.eczadolabi.scan

import com.eczadolabi.ui.BigButton
import com.eczadolabi.ui.BigOutlinedButton
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.activity.compose.BackHandler
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Size
import android.view.MotionEvent
import androidx.camera.core.FocusMeteringAction
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.eczadolabi.drug.BoxCode
import com.eczadolabi.drug.Drug
import com.eczadolabi.drug.Karekod
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

/** Canlı kamera: kullanıcı kutuyu tutar, uygulama okur ve en net kareyi saklar. */
@Composable
fun ScanScreen(
    lookup: (String) -> Drug?,
    similar: (String, String) -> List<Drug>,
    isListed: (String) -> Boolean,
    /** İlaç zaten biliniyorsa adı; kutunun üstündeki başka yazılar ad sanılmaz. */
    fixedName: String,
    onDone: (ScanInfo, Bitmap?, Boolean) -> Unit,
    onManual: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    var info by remember { mutableStateOf(ScanInfo()) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<BoxCode?>(null) }
    // Otomatik resmi beğenmeyen kendisi çeker; onayladığı resim otomatiğin yerine geçer.
    var own by remember { mutableStateOf<Bitmap?>(null) }
    // Çekilen: (bütün, kırpılmış)
    var shot by remember { mutableStateOf<Pair<Bitmap, Bitmap>?>(null) }
    var framing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var uncut by remember { mutableStateOf(false) }
    // Model telefonda yoksa indirme, ekran açılır açılmaz başlasın.
    LaunchedEffect(Unit) { cutOut(Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)) {} }
    var shoot by remember { mutableStateOf<(() -> Unit)?>(null) }
    var shooting by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf("") }
    var drug by remember { mutableStateOf<Drug?>(null) }
    // Barkod okunamayınca addan bulunanlardan kullanıcının seçtiği.
    var picked by remember { mutableStateOf<Drug?>(null) }

    // Kamera her zaman görünür: yüksekliği sabit, alttaki bilgiler kayar. Deklanşör modunda ekranı kaplar.
    val cameraHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
    BackHandler(framing) { framing = false }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (framing) "Kutuyu çerçeveye oturtun" else "Karekodu, sonra ilacın adını gösterin",
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        Box(
            (if (framing) Modifier.weight(1f) else Modifier.height(cameraHeight)).fillMaxWidth().clip(MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            if (granted) {
                Camera(context, owner, isListed, target, onReady = { shoot = it }, onShot = { taken ->
                    if (taken == null) {
                        shooting = false
                        failed = true
                    } else cutOut(taken) { cut ->
                        uncut = cut == null
                        if (cut != null) {
                            shooting = false
                            shot = taken to cut
                        } else trimToBox(taken) { trimmed ->
                            shooting = false
                            shot = taken to trimmed
                        }
                    }
                }, onCode = { found ->
                    // Son kullanma tarihi olan karekod, düz barkoda tercih edilir.
                    if (code == null || (code?.expiry.isNullOrEmpty() && found.expiry.isNotEmpty())) code = found
                    if (drug == null) drug = lookup(found.barcode)
                }) { newInfo, newPicture ->
                    info = newInfo
                    picture = newPicture ?: picture
                }
                if (framing) androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    // Görüntü 3:4'tür; çekilen resim onun ortasındaki karedir.
                    val side = minOf(size.width, size.height * 0.75f)
                    drawRect(
                        androidx.compose.ui.graphics.Color.White,
                        topLeft = Offset((size.width - side) / 2 + 6, (size.height - side) / 2 + 6),
                        size = androidx.compose.ui.geometry.Size(side - 12, side - 12),
                        style = Stroke(width = 8f),
                    )
                }
            } else {
                Button({ ask.launch(Manifest.permission.CAMERA) }) { Text("Kamera iznini ver") }
            }
        }
        if (framing) {
            if (failed) Text("Resim çekilemedi, yeniden deneyin.", color = MaterialTheme.colorScheme.error)
            Button(
                {
                    val take = shoot
                    if (!shooting && take != null) {
                        shooting = true
                        failed = false
                        take()
                    }
                },
                Modifier.size(96.dp).align(Alignment.CenterHorizontally), shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
            ) { Text(if (shooting) "…" else "Çek", style = MaterialTheme.typography.titleLarge) }
            BigOutlinedButton("Vazgeç") { framing = false }
        }
        // Barkod listede bulunduysa bilgiler listeden gelir; kamera okuması yalnız eksikleri doldurur.
        val known = drug ?: picked
        val shown = info.copy(
            name = known?.shortName ?: fixedName.ifEmpty { chosen ?: info.name },
            strength = known?.let { BoxText.strength(listOf(it.name)).ifEmpty { info.strength } } ?: info.strength,
            form = known?.let { BoxText.form(listOf(it.name)).ifEmpty { info.form.takeIf { f -> f != BoxText.SUPPLY }.orEmpty() } } ?: info.form,
            ingredient = known?.realIngredient?.ifEmpty { null } ?: info.ingredient,
            manufacturer = known?.company.orEmpty(),
            expiry = code?.expiry?.ifEmpty { null } ?: info.expiry,
            barcode = code?.barcode.orEmpty(),
            serial = code?.serial.orEmpty(),
        )
        val name = shown.name
        // Ad kesinleşince resim yalnız o adın göründüğü kareden alınır.
        SideEffect { target = if (known != null || fixedName.isNotEmpty()) name else "" }
        if (!framing) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                (own ?: picture)?.let {
                    Image(it.asImageBitmap(), "Kutu resmi", Modifier.size(72.dp).clip(MaterialTheme.shapes.medium))
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(name.ifEmpty { "İlaç adı aranıyor…" }, style = MaterialTheme.typography.titleLarge)
                    val details = listOf(shown.strength, shown.form).filter { it.isNotEmpty() }.joinToString(" · ")
                    if (details.isNotEmpty()) Text(details)
                    if (shown.ingredient.isNotEmpty()) Text("Etken madde: ${shown.ingredient}")
                    shown.label?.let {
                        Text(
                            "✓ Eczane etiketi okundu" + if (it.perDay > 0) ": günde ${it.perDay} kez" else "",
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (drug != null) Text("✓ TİTCK listesinde bulundu", color = MaterialTheme.colorScheme.primary)
                    else if (code != null) Text("Barkod listede yok; adı yazıdan okunuyor.")
                    Text(
                        if (shown.expiry.isEmpty()) "Son kullanma için karekodu ya da tarihli yüzü gösterin"
                        else "Son kullanma: ${shown.expiry}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Etiket barkodu kapattıysa: okunan ada benzeyenler listeden sunulur.
        val listed = remember(known, fixedName, info.name, info.strength) {
            if (known == null && fixedName.isEmpty()) similar(info.name, info.strength) else emptyList()
        }
        if (known == null && fixedName.isEmpty() && (listed.isNotEmpty() || info.alternatives.isNotEmpty())) Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (listed.isNotEmpty()) Text("Bunlardan hangisi?")
            listed.forEach { option ->
                BigOutlinedButton(option.shortName) { picked = option }
            }
            if (info.alternatives.isNotEmpty()) {
                Text("Okunan ad yanlışsa doğrusuna dokunun:")
                (listOf(info.name) + info.alternatives).forEach { option ->
                    BigOutlinedButton(option) { chosen = option }
                }
            }
        }
        if (picked != null && drug == null) BigOutlinedButton("Listeden seçimi geri al") { picked = null }
        if (granted) BigOutlinedButton("Resmi ben çekeyim") { failed = false; framing = true }
        BigOutlinedButton("Kamerasız, elle yaz", onManual)
        }
        if (!framing) Button(
            onClick = { onDone(shown, own ?: picture, own != null) },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            enabled = name.isNotEmpty() || shown.expiry.isNotEmpty(),
        ) { Text(if (info.stable || known != null) "Tamam, devam et" else "Devam et", style = MaterialTheme.typography.titleMedium) }
    }

    shot?.let { (whole, trimmed) ->
        AlertDialog(
            onDismissRequest = { shot = null },
            title = { Text("Resim nasıl?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(trimmed.asImageBitmap(), "Çekilen resim", Modifier.fillMaxWidth().aspectRatio(1f))
                    if (uncut) Text("Arka plan silinemedi, düz kırpıldı. Model yeni iniyor olabilir; internet açıkken biraz sonra yeniden deneyin.")
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Bu resmi kullan") { own = trimmed; shot = null; framing = false }
                    if (trimmed !== whole) BigOutlinedButton("Kırpmadan kullan") { own = whole; shot = null; framing = false }
                    BigOutlinedButton("Yeniden çek") { shot = null }
                }
            },
        )
    }
}

/** Arka planı siler, kalanı saydam bir karenin ortasına koyar. Olmazsa null verir. */
private fun cutOut(photo: Bitmap, done: (Bitmap?) -> Unit) {
    val segmenter = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    segmenter.process(InputImage.fromBitmap(photo, 0))
        .addOnCompleteListener { task ->
            val cut = if (task.isSuccessful) task.result.foregroundBitmap else null
            done(cut?.let { runCatching { centered(it) }.getOrNull() })
            segmenter.close()
        }
}

private fun centered(cut: Bitmap): Bitmap? {
    val pixels = IntArray(cut.width * cut.height)
    cut.getPixels(pixels, 0, cut.width, 0, 0, cut.width, cut.height)
    val (left, top, right, bottom) = Cutout.bounds(pixels, cut.width, cut.height) ?: return null
    val w = right - left
    val h = bottom - top
    val side = (maxOf(w, h) * 1.04f).toInt().coerceIn(400, 900)
    val scale = side / (maxOf(w, h) * 1.04f)
    val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val target = RectF((side - w * scale) / 2, (side - h * scale) / 2, (side + w * scale) / 2, (side + h * scale) / 2)
    Canvas(square).drawBitmap(cut, Rect(left, top, right, bottom), target, Paint(Paint.FILTER_BITMAP_FLAG))
    return square
}

/** Çekilen resimde yazıların dışında kalan el, masa vb. kesilir; yazı bulunamazsa resim olduğu gibi kalır. */
private fun trimToBox(photo: Bitmap, done: (Bitmap) -> Unit) {
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(InputImage.fromBitmap(photo, 0))
        .addOnCompleteListener { task ->
            val lines = if (!task.isSuccessful) emptyList() else task.result.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                l.boundingBox?.let { b -> TextLine(l.text, b.left, b.top, b.right, b.bottom, l.angle, l.confidence) }
            }
            done(if (lines.isEmpty()) photo else thumbnail(photo, lines, 0.08f))
            recognizer.close()
        }
}

@Composable
private fun Camera(
    context: Context,
    owner: LifecycleOwner,
    isListed: (String) -> Boolean,
    target: String,
    onReady: (() -> Unit) -> Unit,
    onShot: (Bitmap?) -> Unit,
    onCode: (BoxCode) -> Unit,
    onRead: (ScanInfo, Bitmap?) -> Unit,
) {
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    var zoom by remember { mutableStateOf(1f) }
    val report by rememberUpdatedState(onRead)
    val wantedName by rememberUpdatedState(target)
    val shotTaken by rememberUpdatedState(onShot)
    val reportCode by rememberUpdatedState(onCode)

    DisposableEffect(owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val reader = FrameReader(isListed)
        val barcodes = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_EAN_13)
                .build()
        )
        var provider: ProcessCameraProvider? = null
        var disposed = false

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed) {
                val cameras = future.get()
                provider = cameras
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    ).build()
                val preview = Preview.Builder().setResolutionSelector(resolution).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(worker) { proxy: ImageProxy ->
                    val frame = upright(proxy)
                    val image = InputImage.fromBitmap(frame, 0)
                    barcodes.process(image)
                        .addOnSuccessListener(main) { found ->
                            if (!disposed) found.firstNotNullOfOrNull { b -> b.rawValue?.let(Karekod::parse) }
                                ?.let { reportCode(it) }
                        }
                        .addOnCompleteListener(main) {
                            if (disposed) {
                                proxy.close()
                                return@addOnCompleteListener
                            }
                            recognizer.process(image)
                                .addOnSuccessListener(main) { text ->
                                    if (!disposed) {
                                        val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                                            l.boundingBox?.let { b ->
                                                val c = l.cornerPoints
                                                val skew = if (c == null || c.size != 4) 0f
                                                else BoxText.skew(IntArray(4) { c[it].x }, IntArray(4) { c[it].y })
                                                TextLine(l.text, b.left, b.top, b.right, b.bottom, l.angle, l.confidence, skew)
                                            }
                                        }
                                        val (info, picture) = reader.read(frame, lines, wantedName)
                                        report(info, picture)
                                    }
                                }
                                // Kare kapatılmadan yenisi gelmez.
                                .addOnCompleteListener(main) { proxy.close() }
                        }
                }
                val still = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setResolutionStrategy(
                            ResolutionStrategy(Size(2560, 1920), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        ).build()
                    ).build()
                cameras.unbindAll()
                val bound = cameras.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, still)
                camera = bound
                val capture = {
                    still.takePicture(main, object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val taken = runCatching { square(upright(image)) }.getOrNull()
                            image.close()
                            if (!disposed) shotTaken(taken)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            if (!disposed) shotTaken(null)
                        }
                    })
                }
                // Deklanşöre basınca önce ortaya netlenir.
                onReady {
                    val middle = previewView.meteringPointFactory.createPoint(previewView.width / 2f, previewView.height / 2f)
                    bound.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(middle).build())
                        .addListener({ if (!disposed) capture() }, main)
                }
                previewView.setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                        bound.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                        view.performClick()
                    }
                    true
                }
            }
        }, main)

        onDispose {
            disposed = true
            provider?.unbindAll()
            recognizer.close()
            barcodes.close()
            worker.shutdown()
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        Row(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1f, 2f, 3f).forEach { level ->
                FilledTonalButton(
                    onClick = {
                        val max = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
                        camera?.cameraControl?.setZoomRatio(level.coerceAtMost(max))
                        zoom = level
                    },
                ) { Text(if (zoom == level) "● ${level.toInt()}x" else "${level.toInt()}x") }
            }
        }
    }
}

private fun upright(proxy: ImageProxy): Bitmap {
    val bitmap = proxy.toBitmap()
    val degrees = proxy.imageInfo.rotationDegrees
    if (degrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/** Çekilen fotoğrafın ortasındaki kare. */
private fun square(photo: Bitmap): Bitmap {
    val side = minOf(photo.width, photo.height)
    val crop = Bitmap.createBitmap(photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side)
    return Bitmap.createScaledBitmap(crop, minOf(side, 1200), minOf(side, 1200), true)
}

/** Her ad için o adın en iyi göründüğü karenin küçük resmini tutar. */
private class FrameReader(isListed: (String) -> Boolean) {
    private val session = ScanSession(isListed)

    private var current: Bitmap? = null
    private var score = 0f

    fun read(frame: Bitmap, lines: List<TextLine>, target: String): Pair<ScanInfo, Bitmap?> {
        session.add(lines, frame.width, frame.height) { sharpnessOf(frame, it) }
        val info = session.info()
        // Resim, ilacın adının (biliniyorsa o adın) en iyi göründüğü yüzden alınır; etiketli kareler sayılmaz.
        val wanted = BoxText.key(target.ifEmpty { info.name }.substringBefore(' '))
        if (wanted.length >= 3 && !BoxText.isLabel(lines.map { it.text })) {
            val line = lines.filter { wanted in BoxText.key(it.text) }.maxByOrNull { it.bottom - it.top }
            if (line != null) {
                val value = BoxText.pictureScore(line, frame.width, frame.height, sharpnessOf(frame, line))
                if (BoxText.betterPicture(value, score)) {
                    score = value
                    current = thumbnail(frame, lines)
                }
            }
        }
        return info to current
    }

    private fun sharpnessOf(frame: Bitmap, line: TextLine): Float {
        val left = line.left.coerceIn(0, frame.width - 1)
        val top = line.top.coerceIn(0, frame.height - 1)
        val w = (line.right.coerceAtMost(frame.width) - left).coerceAtLeast(1)
        val h = (line.bottom.coerceAtMost(frame.height) - top).coerceAtLeast(1)
        val crop = Bitmap.createBitmap(frame, left, top, w, h)
        val sw = 160
        val sh = (160 * h / w).coerceIn(8, 160)
        val small = Bitmap.createScaledBitmap(crop, sw, sh, true)
        val pixels = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        val gray = IntArray(pixels.size) {
            val p = pixels[it]
            (((p shr 16) and 255) * 3 + ((p shr 8) and 255) * 6 + (p and 255)) / 10
        }
        return BoxText.sharpness(gray, sw, sh)
    }
}

/** Yalnız yazılı alanı keser (kenardan tutan parmaklar dışarıda kalsın), beyaz kareye ortalar. */
private fun thumbnail(frame: Bitmap, lines: List<TextLine>, edge: Float = 0.04f): Bitmap {
    val left = lines.minOf { it.left }
    val right = lines.maxOf { it.right }
    val top = lines.minOf { it.top }
    val bottom = lines.maxOf { it.bottom }
    val margin = (maxOf(right - left, bottom - top) * edge).toInt()
    val x = (left - margin).coerceIn(0, frame.width - 1)
    val y = (top - margin).coerceIn(0, frame.height - 1)
    val w = (right + margin).coerceAtMost(frame.width) - x
    val h = (bottom + margin).coerceAtMost(frame.height) - y
    // Yakınlaştırınca yazı okunsun diye karenin elverdiği kadar büyük saklanır.
    val side = maxOf(w, h).coerceIn(400, 900)
    val scale = side.toFloat() / maxOf(w, h, 1)
    val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(square)
    // Kenar boşluğu saydam kalır; arkasındaki mavi görünür.
    val target = RectF((side - w * scale) / 2, (side - h * scale) / 2, (side + w * scale) / 2, (side + h * scale) / 2)
    canvas.drawBitmap(frame, Rect(x, y, x + w.coerceAtLeast(1), y + h.coerceAtLeast(1)), target, Paint(Paint.FILTER_BITMAP_FLAG))
    return square
}
