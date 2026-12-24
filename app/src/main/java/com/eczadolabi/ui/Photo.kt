package com.eczadolabi.ui

import android.graphics.BitmapFactory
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
fun Photo(name: String, modifier: Modifier) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(PhotoStore(context).file(name).path)?.asImageBitmap()
        }
    }
    image?.let { Image(it, "Kutu resmi", modifier, contentScale = ContentScale.Crop) }
}
