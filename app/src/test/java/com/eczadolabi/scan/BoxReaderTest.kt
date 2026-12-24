package com.eczadolabi.scan

import org.junit.Assert.*
import org.junit.Test

class BoxReaderTest {
    private fun line(text: String, h: Int, top: Int = 200) = TextLine(text, 100, top, 500, top + h, 0f, 0.9f)

    @Test fun nameIsCleaned() {
        assertEquals("BUSCOPAN", BoxText.nameIn("BUSCOPAN® 10 mg"))
        assertNull(BoxText.nameIn("20 film kaplı tablet"))
        assertNull(BoxText.nameIn("06/2027"))
    }

    @Test fun readsStrengthAndForm() {
        assertEquals("500 mg", BoxText.strength(listOf("PAROL 500 mg")))
        assertEquals("120 mg/5 ml", BoxText.strength(listOf("120 mg/5 ml süspansiyon")))
        assertEquals("Tablet", BoxText.form(listOf("20 Film Kaplı Tablet")))
    }

    @Test fun findsIngredient() {
        assertEquals(listOf("Hiyosin-N-butilbromür"), BoxText.ingredients(listOf("BUSCOPAN", "hiyosin-N-butilbromür")))
        assertEquals(listOf("Levosetirizin"), BoxText.ingredients(listOf("Levosetirizin 5 mg")))
        assertEquals(listOf("Xyzol sitrat"), BoxText.ingredients(listOf("Etkin madde: Xyzol sitrat")))
    }

    @Test fun expiryIgnoresProductionDate() {
        assertEquals("06/2027", BoxText.expiry(listOf("ÜRT: 06/2024", "SKT: 06/2027")))
        assertEquals("", BoxText.expiry(listOf("ÜRT 06.2024")))
        assertEquals("01/2028", BoxText.expiry(listOf("03.2025", "01.2028")))
    }

    @Test fun biggestTextWinsAfterThreeFrames() {
        val s = ScanSession()
        val frame = listOf(line("BUSCOPAN", 90), line("Sanofi", 30, 350))
        repeat(2) { s.add(frame, 960, 1280) { 500f } }
        assertFalse(s.info().stable)
        s.add(frame, 960, 1280) { 500f }
        assertEquals("BUSCOPAN", s.info().name)
        assertTrue(s.info().stable)
        assertEquals(listOf("Sanofi"), s.info().alternatives)
    }

    @Test fun sharperFrameReplacesPicture() {
        val s = ScanSession()
        val frame = listOf(line("PAROL", 90))
        assertEquals(setOf("parol"), s.add(frame, 960, 1280) { 80f })
        assertEquals(setOf("parol"), s.add(frame, 960, 1280) { 400f })
        assertTrue(s.add(frame, 960, 1280) { 100f }.isEmpty())
    }

    @Test fun flatImageIsNotSharp() {
        assertEquals(0f, BoxText.sharpness(IntArray(100) { 128 }, 10, 10), 0f)
    }
}
