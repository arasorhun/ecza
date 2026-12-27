package com.eczadolabi.ui

import android.graphics.BitmapFactory
import kotlin.math.abs
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.eczadolabi.data.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Photo(name: String, modifier: Modifier, backdrop: Color = Color.Transparent) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(PhotoStore(context).file(name).path)?.asImageBitmap()
        }
    }
    image?.let { Image(it, "Kutu resmi", modifier.background(backdrop), contentScale = ContentScale.Crop) }
}

/** Kutu resmini tam ekran gösterir; iki parmakla yakınlaştırılır. */
@Composable
fun PhotoViewer(name: String, onClose: () -> Unit) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
            Box(
                Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var swiped = 0f
                        var pinched = false
                        do {
                            val event = awaitPointerEvent()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (event.changes.size > 1) pinched = true
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            val limit = size.width * (scale - 1f) / 2f
                            val moved = offset + pan
                            offset = Offset(moved.x.coerceIn(-limit, limit), moved.y.coerceIn(-limit, limit))
                            // Yakınlaştırılmamışken aşağı ya da yukarı kaydırınca kapanır.
                            if (scale < 1.1f && !pinched) swiped += pan.y
                        } while (event.changes.any { it.pressed })
                        if (abs(swiped) > 40.dp.toPx()) onClose()
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Photo(
                    name,
                    Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                    },
                )
            }
            BigButton("Kapat", onClose)
        }
    }
}
