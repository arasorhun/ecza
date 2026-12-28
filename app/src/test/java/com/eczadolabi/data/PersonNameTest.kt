package com.eczadolabi.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PersonNameTest {
    @Test fun capitalizesTurkish() {
        assertEquals("İlker", personName("ilker"))
        assertEquals("Işıl", personName("ışıl"))
        assertEquals("Ayşe Nur", personName("  ayşe   nur "))
        assertEquals("", personName("  "))
    }
}
