package com.eczadolabi.drug

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DrugTest {
    private val gs = "\u001D"

    private fun xlsx(vararg rows: List<String>): ByteArrayInputStream {
        val out = ByteArrayOutputStream()
        val xml = rows.mapIndexed { r, cells ->
            "<row>" + cells.mapIndexed { c, v -> "<c r=\"${'A' + c}${r + 1}\" t=\"inlineStr\"><is><t>$v</t></is></c>" }.joinToString("") + "</row>"
        }.joinToString("")
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            it.write("<worksheet><sheetData>$xml</sheetData></worksheet>".toByteArray())
        }
        return ByteArrayInputStream(out.toByteArray())
    }

    private val header = listOf("BARKOD", "ÜRÜN ADI", "ETKİN MADDE", "ATC KODU", "RUHSAT SAHİBİ")

    @Test fun excelOkunurVeSaklanipGeriGelir() {
        val db = Xlsx.read(xlsx(listOf("BAŞLIK"), header, listOf("8699717010109", "PAROL 500 MG TABLET, 20 ADET", "parasetamol", "N02BE01", "ATABAY")))
        val out = ByteArrayOutputStream()
        db.write(out)
        val again = DrugDb.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(db.drugs, again.drugs)
        assertEquals("PAROL 500 MG TABLET", again.byBarcode("8699717010109")!!.shortName)
        assertEquals(1, again.search("parol 500").size)
    }

    @Test(expected = FormatChanged::class) fun baslikDegisirseReddedilir() {
        Xlsx.read(xlsx(listOf("KOD", "AD"), listOf("1", "x")))
    }

    @Test fun adTemizlenir() {
        assertEquals("PAROL-K 500 MG/10MG TABLET", cleanName("PAROL-K 500 MG/10MG TABLET (20 TABLET)"))
        assertEquals("PAROL 120 MG/5 ML ORAL SÜSPANSİYON", cleanName("PAROL 120 MG/5 ML ORAL SÜSPANSİYON"))
        assertEquals("", Drug("", "X", "other cold preparations", "", "").realIngredient)
    }

    @Test fun karekodCozulur() {
        val code = Karekod.parse("010869971701010921ABC123${gs}17270630${gs}10LOT5")!!
        assertEquals("8699717010109", code.barcode)
        assertEquals("06/2027", code.expiry)
        assertEquals("ABC123", code.serial)
        assertEquals("8699717010109", Karekod.parse("8699717010109")!!.barcode)
        assertNull(Karekod.parse("https://ornek.com"))
    }

    @Test fun sayfadanEnYeniDosyaBulunur() {
        val html = """<a href="https://titck.gov.tr/storage/a/Liste18.12.2026_x.xlsx">x</a> <a href="https://titck.gov.tr/storage/a/Liste25.12.2026_y.xlsx">y</a>"""
        assertEquals("25.12.2026", UpdateRules.latest(html)!!.date)
        assertNull(UpdateRules.latest("<html></html>"))
        assertTrue(UpdateRules.isNewer("01.01.2027", "25.12.2026"))
        assertFalse(UpdateRules.acceptable(100, 23000))
    }
}

class SimilarDrugTest {
    private fun drug(name: String) = Drug(name, name, "", "", "")
    private val db = DrugDb(
        listOf("PAROL 500 MG TABLET", "PARAFON TABLET", "ARVELES 25 MG FİLM TABLET", "AUGMENTIN BID 1000 MG FİLM TABLET", "AUGMENTIN BID 625 MG TABLET")
            .map(::drug)
    )

    @Test fun markaTutmali() {
        assertEquals("PAROL 500 MG TABLET", db.similar("PAROL").single().name)
        assertEquals("ARVELES 25 MG FİLM TABLET", db.similar("ARVELE5").single().name)
        assertTrue(db.similar("Sanofi").isEmpty())
        assertTrue(db.similar("").isEmpty())
    }

    @Test fun dozTutanOnce() =
        assertEquals("AUGMENTIN BID 625 MG TABLET", db.similar("Augmentin BID", "625 mg").first().name)
}

class BlankBarcodeTest {
    private val db = DrugDb(listOf(Drug("8699", "PAROL 500 MG", "", "", ""), Drug("", "TAFANEX 25 MG", "", "", "")))

    /** Kullanıcının bildirdiği hata: barkodsuz eski kayıtlar hep aynı ilaca eşleşiyordu. */
    @Test fun bosBarkodEslesmez() {
        assertNull(db.byBarcode(""))
        assertEquals("PAROL 500 MG", db.byBarcode("8699")?.name)
    }

    @Test fun markaTaninir() {
        assertTrue(db.hasBrand("Parol"))
        assertFalse(db.hasBrand("Ayşe Yılmaz"))
    }
}
