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
