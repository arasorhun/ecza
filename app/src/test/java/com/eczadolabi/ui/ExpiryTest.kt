package com.eczadolabi.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExpiryTest {
    @Test fun aySonunaGoreSiniflanir() {
        val today = LocalDate.of(2026, 12, 26)
        assertEquals(ExpiryState.PAST, expiryState("11/2026", today))
        assertEquals(ExpiryState.SOON, expiryState("12/2026", today))
        assertEquals(ExpiryState.OK, expiryState("02/2027", today))
        assertEquals(ExpiryState.NONE, expiryState("", today))
    }
}

class ExpiryInputTest {
    @Test fun rakamlarTariheCevrilir() {
        for (input in listOf("0627", "062027", "06/27", "06.2027")) assertEquals(input, "06/2027", normalizeExpiry(input))
        assertEquals("", normalizeExpiry(""))
        assertEquals(null, normalizeExpiry("1327"))
        assertEquals(null, normalizeExpiry("06202"))
    }
}
