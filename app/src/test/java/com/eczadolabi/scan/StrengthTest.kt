package com.eczadolabi.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class StrengthTest {
    @Test fun bilesikDozButunOkunur() {
        listOf("120mg/2,5mg", "500/30/1.25 MG", "250 mg/5 ml", "500 mg").forEach {
            assertEquals(it, BoxText.strength(listOf("ILAC $it TABLET")))
        }
    }
}
