package com.eczadolabi.drug

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PurposeTest {
    private val db by lazy { File("src/main/assets/ilaclar.tsvz").let { if (it.isFile) it else File("main/assets/ilaclar.tsvz") }.inputStream().use(DrugDb::read) }

    @Test fun agriYazincaParasetamolVeDeksketoprofenCikar() {
        val names = db.catalogue("ağrı").map { it.first.lowercase() }
        assertTrue(names.toString(), "parasetamol" in names)
        assertTrue(names.toString(), names.any { it.startsWith("deksketoprofen") })
    }

    @Test fun opioidGosterilmez() =
        assertTrue(db.catalogue("ağrı", 500).flatMap { it.second }.none { Purpose.restricted(it.atc) })

    @Test fun etkenMaddeyleAranir() =
        assertTrue(db.catalogue("parasetamol").first().second.any { it.name.startsWith("PAROL") })

    @Test fun dolaptakiIlacinGrubu() {
        assertTrue(db.atcOf(emptyList(), "PAROL 500 MG TABLET", "parasetamol").startsWith("N02"))
        assertTrue(Purpose.matches(db.atcOf(emptyList(), "Arveles", ""), Purpose.codes("agri")))
    }
}
