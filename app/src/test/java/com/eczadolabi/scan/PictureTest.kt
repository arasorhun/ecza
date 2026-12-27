package com.eczadolabi.scan

import org.junit.Assert.*
import org.junit.Test

class PictureTest {
    private val straight = TextLine("PAROL", 300, 400, 900, 500, 0f, 0.9f)

    @Test fun karsidanBakistaEgimYok() =
        assertEquals(0f, BoxText.skew(intArrayOf(0, 100, 100, 0), intArrayOf(0, 0, 40, 40)), 0.001f)

    @Test fun yandanBakisOlculur() =
        assertTrue(BoxText.skew(intArrayOf(0, 100, 100, 0), intArrayOf(0, 8, 32, 40)) > 0.3f)

    @Test fun egikKareResmiDegistirmez() {
        val best = BoxText.pictureScore(straight, 1440, 1920, 500f)
        // Yakın tutulduğu için yazısı biraz büyük ama yandan görünen kare.
        val angled = BoxText.pictureScore(straight.copy(bottom = 520, skew = 0.25f), 1440, 1920, 500f)
        assertFalse(BoxText.betterPicture(angled, best))
    }

    @Test fun bulanikKaredenNetKareyeGecilir() {
        val blurred = BoxText.pictureScore(straight, 1440, 1920, 120f)
        assertTrue(BoxText.betterPicture(BoxText.pictureScore(straight, 1440, 1920, 500f), blurred))
    }

    @Test fun flasterMalzemeSayilir() {
        assertEquals(BoxText.SUPPLY, BoxText.form(listOf("ESNEK TIBBİ FLASTER", "SURGICAL TAPE", "5m x 5cm")))
        assertNotEquals(BoxText.SUPPLY, BoxText.form(listOf("TRANSDERMAL", "TIBBİ FLASTER")))
        assertEquals("Tablet", BoxText.form(listOf("PAROL 500 mg Tablet")))
    }
}
