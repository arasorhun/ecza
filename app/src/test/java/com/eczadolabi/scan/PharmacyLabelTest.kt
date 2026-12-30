package com.eczadolabi.scan

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PharmacyLabelTest {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    @Test fun sabahOgleAksamEtiketi() {
        val label = LabelReader.read(listOf(
            "DENİZ YILMAZ    25.11.2026", "PAROL 500 MG 30 TABLE Bitiş Tarihi:05.12.2026", "AĞRI KESİCİ - ATEŞ DÜŞÜRÜCÜ",
            "SABAH-ÖĞLE-AKŞAM 1 TANE AÇ VEYA", "TOK KARNINA BOL SU İLE YUTULUR.", "UYARI : Ağrı ve ateş oldukça kullanınız.",
        ))
        assertEquals("Deniz Yılmaz", label.patient)
        assertEquals(3, label.perDay)
        assertEquals(10, label.days)
        assertTrue(label.asNeeded)
        assertEquals("Aç ya da tok karnına", label.mealText)
    }

    @Test fun hastaSatiriVeCeliskiliTarif() {
        val label = LabelReader.read(listOf(
            "ÖRNEK ECZANESİ 03580000000", "Hasta : DENİZ YILMAZ", "R. Tarih 7.07.2025 İlç Btş.: 16.08.2025",
            "Günde 1 Kez 1 Tablet Aç", "Karnına", "Belirtilen Kadar Hapı Bol Su İle", "İçiniz. Yemeklerle Birlikte Alınır.",
        ))
        assertEquals("Deniz Yılmaz", label.patient)
        assertEquals(1, label.perDay)
        assertEquals(day(2025, 7, 7), label.start)
        assertEquals(40, label.days)
        assertTrue(label.conflicting)
    }

    @Test fun gundeBirDefa() {
        val label = LabelReader.read(listOf(
            "DENİZ YILMAZ 10.09.2025", "Bitiş Tarihi 20.10.2025", "GÜNDE 1 DEFA 1 TANE YEMEĞİN", "ORTASINDA BİR BARDAK SUYLA",
        ))
        assertEquals(1, label.perDay)
        assertEquals(40, label.days)
        assertEquals("Yemekle", label.mealText)
    }

    @Test fun kutuYazisiEtiketSayilmaz() {
        assertFalse(LabelReader.read(listOf("PAROL", "500 mg 30 tablet", "SKT 01.05.2028")).useful)
    }

    @Test fun etiketTarihiSonKullanmaSanilmaz() {
        assertEquals("", BoxText.expiry(listOf("DENİZ YILMAZ 25.11.2026", "Bitiş Tarihi:05.12.2026")))
        assertEquals("05/2028", BoxText.expiry(listOf("SKT 01.05.2028")))
    }
}
