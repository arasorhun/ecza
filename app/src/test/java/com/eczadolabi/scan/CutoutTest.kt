package com.eczadolabi.scan

import org.junit.Assert.*
import org.junit.Test

class CutoutTest {
    private val solid = -0x1000000

    @Test fun nesneninSinirlariBulunur() {
        val pixels = IntArray(100)
        for (y in 2 until 6) for (x in 1 until 9) pixels[y * 10 + x] = solid
        assertArrayEquals(intArrayOf(1, 2, 9, 6), Cutout.bounds(pixels, 10, 10))
    }

    @Test fun bosYaDaCokKucukSonucKullanilmaz() {
        assertNull(Cutout.bounds(IntArray(100), 10, 10))
        assertNull(Cutout.bounds(IntArray(100).also { it[55] = solid }, 10, 10))
    }
}
