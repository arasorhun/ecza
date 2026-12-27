package com.eczadolabi.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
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
}

/** Kullanma talimatını uygulama içinde gösterir. */
@Composable
fun LeafletScreen(name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val source = remember { LeafletSource(context) }
    val scope = rememberCoroutineScope()
    var state by remember(name) { mutableStateOf<LeafletState>(LeafletState.Loading) }
    var zoom by remember { mutableStateOf(1f) }

    fun open(leaflet: Leaflet) {
        state = LeafletState.Loading
        scope.launch {
            state = try {
                LeafletState.Show(withContext(Dispatchers.IO) { source.download(name, leaflet) })
            } catch (e: Exception) {
                LeafletState.Failed("Prospektüs indirilemedi. İnternet bağlantınızı kontrol edin.")
            }
        }
    }

    LaunchedEffect(name) {
        val saved = source.cached(name)
        if (saved != null) {
            state = LeafletState.Show(saved)
            return@LaunchedEffect
        }
        try {
            val rows = withContext(Dispatchers.IO) { LeafletMatch.rank(name, source.search(name)) }
            val exact = LeafletMatch.exact(name, rows)
            when {
                exact != null -> open(exact)
                rows.isNotEmpty() -> state = LeafletState.Choose(rows.take(12))
                else -> state = LeafletState.Failed("Bu ilaç TİTCK'nın KT listesinde bulunamadı.")
            }
        } catch (e: Exception) {
            state = LeafletState.Failed("TİTCK'dan alınamadı. İnternet bağlantınızı kontrol edin.")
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
                TextButton({ zoom = (zoom - 0.5f).coerceAtLeast(1f) }) { Text("A−") }
                TextButton({ zoom = (zoom + 0.5f).coerceAtMost(3f) }) { Text("A+") }
            }
        }
        when (val s = state) {
            LeafletState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is LeafletState.Show -> Pages(s.file, zoom)
            is LeafletState.Choose -> Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Kutunuzdaki hangisi?", style = MaterialTheme.typography.titleMedium)
                s.rows.forEach { row -> OutlinedButton({ open(row) }, Modifier.fillMaxWidth()) { Text(row.name) } }
            }
            is LeafletState.Failed -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.message)
                Button(
                    { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LeafletSource.webPage(name)))) },
                    Modifier.fillMaxWidth().height(56.dp),
                ) { Text("TİTCK sayfasında ara") }
            }
        }
    }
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
