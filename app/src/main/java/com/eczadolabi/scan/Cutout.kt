package com.eczadolabi.scan

/** Arka planı silinmiş resimde nesnenin kapladığı alan. */
object Cutout {
    /** sol, üst, sağ, alt (sağ ve alt hariç). Nesne yok denecek kadar küçükse null. */
    fun bounds(pixels: IntArray, width: Int, height: Int): IntArray? {
        var left = width
        var top = height
        var right = 0
        var bottom = 0
        var solid = 0
        for (y in 0 until height) for (x in 0 until width) {
            // Saydamlık değeri yarıdan büyükse nesneye ait sayılır.
            if (pixels[y * width + x] ushr 24 < 128) continue
            solid++
            if (x < left) left = x
            if (x >= right) right = x + 1
            if (y < top) top = y
            if (y >= bottom) bottom = y + 1
        }
        return if (solid < width * height / 20) null else intArrayOf(left, top, right, bottom)
    }
}
