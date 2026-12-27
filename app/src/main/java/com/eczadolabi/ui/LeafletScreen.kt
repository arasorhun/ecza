@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.eczadolabi.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eczadolabi.leaflet.Leaflet
import com.eczadolabi.leaflet.LeafletMatch
import com.eczadolabi.leaflet.LeafletSource
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface LeafletState {
    data object Loading : LeafletState
    data class Choose(val rows: List<Leaflet>) : LeafletState
    data class Show(val file: File) : LeafletState
    data class Failed(val message: String) : LeafletState
    data object Web : LeafletState
}

/** Kullanma talimatını uygulama içinde gösterir. */
@Composable
fun LeafletScreen(name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val source = remember { LeafletSource(context) }
    val scope = rememberCoroutineScope()
    var state by remember(name) { mutableStateOf<LeafletState>(LeafletState.Loading) }
    var zoom by remember { mutableStateOf(1f) }
    var attempt by remember { mutableStateOf(0) }
    /** "Yeniden seç" denince tek eşleşme de sorulur. */
    var askAlways by remember(name) { mutableStateOf(false) }

    fun open(leaflet: Leaflet) {
        state = LeafletState.Loading
        scope.launch {
            state = try {
                LeafletState.Show(withContext(Dispatchers.IO) { source.download(name, leaflet) })
            } catch (e: Exception) {
                LeafletState.Failed(LeafletMatch.reason(e))
            }
        }
    }

    LaunchedEffect(name, attempt) {
        state = LeafletState.Loading
        val saved = source.cached(name)
        if (saved != null) {
            state = LeafletState.Show(saved)
            return@LaunchedEffect
        }
        try {
            val rows = withContext(Dispatchers.IO) { LeafletMatch.rank(name, source.search(name)) }
            val exact = if (askAlways) null else LeafletMatch.exact(name, rows)
            when {
                exact != null -> open(exact)
                rows.isNotEmpty() -> state = LeafletState.Choose(rows.take(12))
                else -> state = LeafletState.Failed("Bu ilaç TİTCK'nın KT listesinde bulunamadı.")
            }
        } catch (e: Exception) {
            state = LeafletState.Failed(LeafletMatch.reason(e))
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
            Text(
                name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            if (state is LeafletState.Show) {
                FilledTonalButton({ zoom = (zoom - 0.5f).coerceAtLeast(1f) }, Modifier.height(52.dp)) { Text("A−", style = MaterialTheme.typography.titleLarge) }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton({ zoom = (zoom + 0.5f).coerceAtMost(3f) }, Modifier.height(52.dp)) { Text("A+", style = MaterialTheme.typography.titleLarge) }
            }
        }
        when (val s = state) {
            LeafletState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is LeafletState.Show -> Column {
                Box(Modifier.weight(1f)) { Pages(s.file, zoom) }
                TextButton({ source.forget(name); askAlways = true; attempt++ }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Yanlış prospektüs mü? Yeniden seç")
                }
            }
            LeafletState.Web -> LeafletWeb(name) { open(it) }
            is LeafletState.Choose -> Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Kutunuzdaki hangisi?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                s.rows.forEach { row ->
                    OutlinedCard({ open(row) }, Modifier.fillMaxWidth()) {
                        Text(
                            row.name, Modifier.padding(18.dp),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            is LeafletState.Failed -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.message)
                BigButton("Yeniden dene") { attempt++ }
                BigOutlinedButton("TİTCK sayfasında ara") { state = LeafletState.Web }
            }
        }
    }
}

/** TİTCK'nın kendi sayfası uygulamanın içinde; dokunulan PDF de burada açılır. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LeafletWeb(name: String, onPdf: (Leaflet) -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(canGoBack) { web?.goBack() }
    DisposableEffect(Unit) { onDispose { web?.destroy() } }

    fun pdf(address: String): Boolean {
        val link = LeafletMatch.link(address) ?: return false
        onPdf(Leaflet(name, link))
        return true
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = object : WebViewClient() {
                    // Yalnız TİTCK içinde gezilir.
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val host = request.url.host.orEmpty()
                        return pdf(request.url.toString()) || !(host == "titck.gov.tr" || host.endsWith(".titck.gov.tr"))
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                        canGoBack = view.canGoBack()
                    }
                }
                setDownloadListener { url, _, _, _, _ -> pdf(url) }
                loadUrl(LeafletSource.webPage(name))
                web = this
            }
        },
    )
}

@Composable
private fun Pages(file: File, zoom: Float) {
    val renderer = remember(file) {
        runCatching { PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull()
    }
    DisposableEffect(renderer) {
        onDispose { renderer?.let { synchronized(it) { it.close() } } }
    }
    if (renderer == null) {
        Text("Dosya açılamadı.", Modifier.padding(20.dp))
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth * zoom
        LazyColumn(
            Modifier.fillMaxHeight().horizontalScroll(rememberScrollState()).width(width),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(renderer.pageCount) { index ->
                val page by produceState<Bitmap?>(null, file, index) {
                    value = withContext(Dispatchers.IO) { render(renderer, index) }
                }
                page?.let { Image(it.asImageBitmap(), "Sayfa ${index + 1}", Modifier.width(width), contentScale = ContentScale.FillWidth) }
                    ?: Box(Modifier.width(width).height(400.dp).background(Color.White))
            }
        }
    }
}

/** PdfRenderer aynı anda tek sayfa açabilir. */
private fun render(renderer: PdfRenderer, index: Int): Bitmap? = synchronized(renderer) {
    runCatching {
        renderer.openPage(index).use { page ->
            val width = 1600
            val bitmap = Bitmap.createBitmap(width, width * page.height / page.width, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }.getOrNull()
}
