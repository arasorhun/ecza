package com.eczadolabi.data

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.util.UUID

/** Kutu resimleri uygulamaya özel klasörde durur. */
class PhotoStore(context: Context) {
    private val folder = File(context.filesDir, "photos")

    fun file(name: String) = File(folder, name)

    fun write(name: String, bytes: ByteArray) {
        folder.mkdirs()
        file(name).writeBytes(bytes)
    }

    fun save(bitmap: Bitmap): String {
        folder.mkdirs()
        // İçerik WEBP (saydam kenar için); eşitleme ve yedek ".jpg" adını beklediği için uzantı aynı kalır.
        val name = UUID.randomUUID().toString() + ".jpg"
        file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP, 85, it) }
        return name
    }
}
