package com.eczadolabi.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AllergyTest {
    @Test fun penisilinGrubuAtcVeEtkenMaddedenTaninir() {
        val mine = listOf(Allergy.PENICILLIN)
        assertEquals(mine, Allergy.matches(mine, "AUGMENTIN", "", "J01CR02"))
        assertEquals(mine, Allergy.matches(mine, "X", "amoksisilin", ""))
        assertEquals(emptyList<String>(), Allergy.matches(mine, "PAROL", "parasetamol", "N02BE01"))
    }

    @Test fun elleYazilanAlerjiAraniyor() {
        assertEquals(listOf("Parasetamol"), Allergy.matches(listOf("Parasetamol"), "PAROL", "parasetamol", ""))
    }
}
