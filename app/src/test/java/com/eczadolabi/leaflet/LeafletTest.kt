package com.eczadolabi.leaflet

import org.junit.Assert.*
import org.junit.Test

class LeafletTest {
    private fun row(name: String) = Leaflet(name, "u")
    private val rows = listOf("PAROL PLUS 250 MG/ 150  MG/ 50 MG TABLET", "PAROL 500 MG TABLET", "PAROL 120 MG/5 ML ORAL SÜSPANSİYON", "PARAFON TABLET").map(::row)

    @Test fun tamAdSorulmadanAcilir() =
        assertEquals("PAROL 500 MG TABLET", LeafletMatch.exact("Parol 500 mg Tablet", rows)?.name)

    @Test fun eksikAdSorulur() {
        assertNull(LeafletMatch.exact("Parol", rows))
        assertEquals(3, LeafletMatch.rank("Parol", rows).size)
        assertEquals("PAROL 500 MG TABLET", LeafletMatch.rank("Parol 500", rows).first().name)
    }

    @Test fun baglantiVeAnahtarOkunur() {
        assertEquals(
            "https://titck.gov.tr/storage/Archive/a%20b.pdf",
            LeafletMatch.link("""<div><a href="https:\/\/titck.gov.tr\/storage\/Archive\/a b.pdf" class="badge">PDF</a></div>"""),
        )
        assertNull(LeafletMatch.link("<a href=\"https://baska.site/x.pdf\">"))
        assertEquals("oGFgz87N1AtCIWlsgDT5nbPo", LeafletMatch.token("""data: { _token: "oGFgz87N1AtCIWlsgDT5nbPo", }"""))
    }

    @Test fun filmKapliFarkiSordurmaz() {
        val list = listOf("ZYRTEC 10 MG FİLM KAPLI TABLET", "ZYRTEC 10 MG/ML ORAL DAMLA", "ZYRTEC 1 MG/ML ŞURUP").map(::row)
        assertEquals(list[0].name, LeafletMatch.exact("ZYRTEC 10 MG FİLM TABLET", list)?.name)
        assertNull(LeafletMatch.exact("Zyrtec", list))
        assertNull(LeafletMatch.exact("ZYRTEC 5 MG FİLM TABLET", list))
    }

    @Test fun hataNedeniAyrilir() {
        assertTrue("İnternete" in LeafletMatch.reason(java.net.UnknownHostException()))
        assertTrue("HTTP 503" in LeafletMatch.reason(java.io.IOException("HTTP 503")))
    }
}
