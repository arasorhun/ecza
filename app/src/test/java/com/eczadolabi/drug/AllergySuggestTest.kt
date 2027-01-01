package com.eczadolabi.drug

import org.junit.Assert.assertEquals
import org.junit.Test

class AllergySuggestTest {
    private val db = DrugDb(listOf(
        Drug("1", "AUGMENTIN 1000 MG TABLET, 14 ADET", "amoksisilin trihidrat ve potasyum klavulanat", "J01CR02", ""),
        Drug("2", "PAROL 500 MG TABLET, 20 ADET", "parasetamol", "N02BE01", ""),
    ))

    @Test fun maddeYazilinca() {
        assertEquals(listOf("amoksisilin"), db.allergySuggestions("amoks").map { it.second })
    }

    @Test fun ilacAdiYazilinca() {
        assertEquals(listOf("PAROL → parasetamol" to "parasetamol"), db.allergySuggestions("parol"))
    }
}
