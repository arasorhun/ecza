package com.eczadolabi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StockTest {
    private val boxes = listOf(1L)

    @Test fun lensHerTakistaIkiDuser() {
        val stock = Stock(6, 6, 2, 10)
        assertEquals(6, stock.remaining(listOf(5L), boxes))
        assertEquals(2, stock.remaining(listOf(11L, 12L), boxes))
        assertEquals("Az kaldı: 2 adet", stock.warning(listOf(11L, 12L), boxes))
        assertEquals(8, stock.remaining(listOf(11L, 12L), listOf(1L, 20L)))
    }

    @Test fun kullanimMiktariBilinmiyorsaDusmez() {
        val stock = Stock(20, 20, 0, 10)
        assertNull(stock.remaining(listOf(11L), boxes))
    }

    @Test fun tarihiYakinKutudanOnceKullanilir() {
        val stock = Stock(24, 20, 1, 10)
        assertEquals(listOf(4, 20), stock.perBox(24, 2))
        assertEquals(listOf(0, 20), stock.perBox(20, 2))
        assertNull(stock.perBox(41, 2))
    }

    @Test fun sayiGirilmediyseKutununYarisindaUyarir() {
        val stock = Stock(-1, 6, 0, 10)
        assertNull(stock.warning(listOf(11L, 12L), boxes))
        assertEquals("Azalıyor olabilir, kutuyu kontrol edin", stock.warning(listOf(11L, 12L, 13L), boxes))
        assertNull(stock.warning(listOf(11L, 12L, 13L), listOf(1L, 20L)))
    }
}
