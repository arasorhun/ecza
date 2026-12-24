@file:OptIn(ExperimentalLayoutApi::class)

package com.eczadolabi.scan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

/** Canlı kamera: kullanıcı kutuyu tutar, uygulama okur ve en net kareyi saklar. */
@Composable
fun ScanScreen(onDone: (ScanInfo, Bitmap?) -> Unit, onManual: () -> Unit) {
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

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kutuyu kameraya tutun", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
            if (granted) {
                Camera(context, owner) { newInfo, newPicture ->
                    info = newInfo
                    picture = newPicture
                }
            } else {
                Button({ ask.launch(Manifest.permission.CAMERA) }) { Text("Kamera iznini ver") }
            }
        }
        val name = chosen ?: info.name
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                picture?.let {
                    Image(it.asImageBitmap(), "Kutu resmi", Modifier.size(72.dp).clip(MaterialTheme.shapes.medium))
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(name.ifEmpty { "İlaç adı aranıyor…" }, style = MaterialTheme.typography.titleLarge)
                    val details = listOf(info.strength, info.form).filter { it.isNotEmpty() }.joinToString(" · ")
                    if (details.isNotEmpty()) Text(details)
                    if (info.ingredient.isNotEmpty()) Text("Etken madde: ${info.ingredient}")
                    Text(
                        if (info.expiry.isEmpty()) "Son kullanma için kutunun tarihli yüzünü gösterin"
                        else "Son kullanma: ${info.expiry}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (info.alternatives.isNotEmpty()) Text("Ad yanlışsa doğrusuna dokunun:")
        if (info.alternatives.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(info.name) + info.alternatives).forEach { option ->
                SuggestionChip(onClick = { chosen = option }, label = { Text(option) })
            }
        }
        Button(
            onClick = { onDone(info.copy(name = name), picture) },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            enabled = name.isNotEmpty(),
        ) { Text(if (info.stable) "Tamam, devam et" else "Devam et", style = MaterialTheme.typography.titleMedium) }
        TextButton(onManual, Modifier.fillMaxWidth()) { Text("Kamerasız, elle yaz") }
    }
}

@Composable
private fun Camera(context: Context, owner: LifecycleOwner, onRead: (ScanInfo, Bitmap?) -> Unit) {
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val report by rememberUpdatedState(onRead)

    DisposableEffect(owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val reader = FrameReader()
        var provider: ProcessCameraProvider? = null
        var disposed = false

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed) {
                val cameras = future.get()
                provider = cameras
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    ).build()
                val preview = Preview.Builder().setResolutionSelector(resolution).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(worker) { proxy: ImageProxy ->
                    val frame = upright(proxy)
                    recognizer.process(InputImage.fromBitmap(frame, 0))
                        .addOnSuccessListener(main) { text ->
                            if (!disposed) {
                                val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                                    l.boundingBox?.let { b ->
                                        TextLine(l.text, b.left, b.top, b.right, b.bottom, l.angle, l.confidence)
                                    }
                                }
                                val (info, picture) = reader.read(frame, lines)
                                report(info, picture)
                            }
                        }
                        // Kare kapatılmadan yenisi gelmez.
                        .addOnCompleteListener(main) { proxy.close() }
                }
                cameras.unbindAll()
                cameras.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, main)

        onDispose {
            disposed = true
            provider?.unbindAll()
            recognizer.close()
            worker.shutdown()
        }
    }
    AndroidView({ previewView }, Modifier.fillMaxSize())
}

private fun upright(proxy: ImageProxy): Bitmap {
    val bitmap = proxy.toBitmap()
    val degrees = proxy.imageInfo.rotationDegrees
    if (degrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/** Her ad için o adın en iyi göründüğü karenin küçük resmini tutar. */
private class FrameReader {
    private val session = ScanSession()
    private val pictures = HashMap<String, Bitmap>()

    fun read(frame: Bitmap, lines: List<TextLine>): Pair<ScanInfo, Bitmap?> {
        val improved = session.add(lines, frame.width, frame.height) { sharpnessOf(frame, it) }
        if (improved.isNotEmpty()) {
            val thumbnail = thumbnail(frame, lines)
            improved.forEach { pictures[it] = thumbnail }
        }
        val best = session.bestKeys()
        pictures.keys.retainAll(best.toSet())
        val info = session.info()
        return info to pictures[BoxText.key(info.name)]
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

    /** Yazıların çevresini (kutunun yüzünü) kare olarak keser. */
    private fun thumbnail(frame: Bitmap, lines: List<TextLine>): Bitmap {
        val left = lines.minOf { it.left }
        val right = lines.maxOf { it.right }
        val top = lines.minOf { it.top }
        val bottom = lines.maxOf { it.bottom }
        val side = (maxOf(right - left, bottom - top) * 1.2f).toInt()
            .coerceIn(1, minOf(frame.width, frame.height))
        val x = ((left + right - side) / 2).coerceIn(0, frame.width - side)
        val y = ((top + bottom - side) / 2).coerceIn(0, frame.height - side)
        val crop = Bitmap.createBitmap(frame, x, y, side, side)
        return Bitmap.createScaledBitmap(crop, 400, 400, true)
    }
}
