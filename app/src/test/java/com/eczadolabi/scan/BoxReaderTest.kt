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

class BoxReaderDateTest {
    private fun frame(vararg texts: String) = texts.map { TextLine(it, 100, 200, 500, 260, 0f, 0.9f) }

    @Test fun tarihSatiriIlacAdiOlmaz() {
        listOf("SKT: 06/28", "S.K.T 06.2028", "EXP 06-2028", "LOT A1234", "Parti No: 55", "ÜRT 2021", "06/28").forEach {
            assertNull(it, BoxText.nameIn(it))
        }
        assertEquals("ARVELES", BoxText.nameIn("ARVELES"))
        assertEquals("LOTEMAX", BoxText.nameIn("LOTEMAX"))
    }

    @Test fun sonradanGorulenEskiTarihIleriTarihiEzmez() {
        val s = ScanSession()
        repeat(2) { s.add(frame("06/2028"), 960, 1280) { 500f } }
        repeat(3) { s.add(frame("06/2021"), 960, 1280) { 500f } }
        assertEquals("06/2028", s.info().expiry)
    }

    @Test fun tekKarelikYanlisOkumaElenir() {
        val s = ScanSession()
        s.add(frame("06/2038"), 960, 1280) { 500f }
        repeat(3) { s.add(frame("06/2028"), 960, 1280) { 500f } }
        assertEquals("06/2028", s.info().expiry)
    }
}

class LabelTest {
    @Test fun kullanimTarifiAdOlmaz() {
        listOf("SABAH - AKŞAM", "Sabah akşam tok karnına", "Günde 2 kez", "Akşamları", "ŞİFA ECZANESİ", "Hasta: A. Y.")
            .forEach { assertNull(it, BoxText.nameIn(it)) }
        assertEquals("TOKSİN", BoxText.nameIn("TOKSİN"))
    }

    @Test fun listedekiAdEtiketYazisiniGecer() {
        val s = ScanSession { it == "PAROL" }
        val frame = listOf(
            TextLine("Ayşe Yılmaz", 100, 100, 700, 220, 0f, 0.9f),
            TextLine("PAROL", 100, 400, 300, 440, 0f, 0.9f),
        )
        repeat(3) { s.add(frame, 960, 1280) { 500f } }
        assertEquals("PAROL", s.info().name)
    }
}
