package com.eczadolabi.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class LensBoxTest {
    @Test fun yilAyGunBicimiSonKullanmaSayilir() {
        assertEquals("05/2028", BoxText.expiry(listOf("Made In UK", "EXP 2028-05-31")))
        assertEquals("05/2028", BoxText.expiry(listOf("(17) 280531")))
    }

    @Test fun kutudakiAdetOkunur() {
        assertEquals(6, BoxText.count(listOf("Biofinity (6)", "sphere")))
        assertEquals(20, BoxText.count(listOf("PAROL 500 mg", "20 Film Kaplı Tablet")))
        assertEquals(0, BoxText.count(listOf("PAROL 500 mg tablet", "Günde 2 kez 1 tablet")))
    }

    @Test fun lensNumaralariOkunur() {
        val specs = BoxText.lensSpecs(listOf("Biofinity (6) sphere", "BC DIA PWR", "8.6 14.0 -2.00"))
        assertEquals("PWR -2.00 · BC 8.6 · DIA 14.0", BoxText.specText(specs))
    }

    @Test fun yeniOkunanNumaraEskisiniGunceller() {
        assertEquals("PWR -2.00 · BC 8.6", BoxText.mergeSpecs("PWR -1.00 · BC 8.6", "PWR -2.00"))
        assertEquals("elle yazılan", BoxText.mergeSpecs("elle yazılan", ""))
    }

    @Test fun lensKutusuTaninir() {
        assertEquals(BoxText.LENS, BoxText.form(listOf("Biofinity (6)", "sphere")))
        assertEquals(BoxText.LENS, BoxText.form(listOf("BC DIA PWR", "8.6 14.0 -2.00")))
    }
}
