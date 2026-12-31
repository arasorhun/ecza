package com.eczadolabi.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class LensBoxTest {
    @Test fun yilAyGunBicimiSonKullanmaSayilir() {
        assertEquals("05/2028", BoxText.expiry(listOf("Made In UK", "EXP 2028-05-31")))
        assertEquals("05/2028", BoxText.expiry(listOf("(17) 280531")))
    }

    @Test fun lensKutusuTaninir() {
        assertEquals(BoxText.LENS, BoxText.form(listOf("Biofinity (6)", "sphere")))
        assertEquals(BoxText.LENS, BoxText.form(listOf("BC DIA PWR", "8.6 14.0 -2.00")))
    }
}
