package com.eczadolabi.search

import org.junit.Assert.assertEquals
import org.junit.Test

class TurkishSearchTest {
    private val items = listOf("Zinco", "Ağrı Kesici", "İbuprofen", "Çinko", "Cipro")
    private fun search(q: String) = TurkishSearch.filterSorted(items, q, { it }, { "" })

    @Test fun findsWithoutTurkishLetters() {
        assertEquals(listOf("Ağrı Kesici"), search("agri"))
        assertEquals(listOf("İbuprofen"), search("IBU"))
    }

    @Test fun sortsInTurkishOrder() {
        assertEquals(listOf("Ağrı Kesici", "Cipro", "Çinko", "İbuprofen", "Zinco"), search(""))
    }
}
