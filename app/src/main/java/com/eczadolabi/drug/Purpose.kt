package com.eczadolabi.drug

import com.eczadolabi.search.TurkishSearch

/**
 * "ağrı" gibi bir amaç sözcüğünü uluslararası ilaç grubu (ATC) kodlarına çevirir.
 * Yalnız gruplamadır; öneri ya da tedavi bilgisi değildir.
 */
object Purpose {
    private val GROUPS = listOf(
        listOf("agri", "agri kesici", "bas agrisi", "dis agrisi") to listOf("N02B", "M01A"),
        listOf("ates", "ates dusurucu") to listOf("N02BE", "N02BB", "M01AE"),
        listOf("oksuruk", "balgam") to listOf("R05C", "R05D"),
        listOf("grip", "nezle", "soguk alginligi") to listOf("R05X", "N02BE51"),
        listOf("alerji") to listOf("R06A"),
        listOf("mide", "reflu") to listOf("A02"),
        listOf("bulanti", "kusma") to listOf("A04", "A03FA"),
        listOf("ishal") to listOf("A07"),
        listOf("kabizlik") to listOf("A06"),
        listOf("tansiyon") to listOf("C02", "C03", "C07", "C08", "C09"),
        listOf("seker", "diyabet") to listOf("A10"),
        listOf("kolesterol") to listOf("C10"),
        listOf("antibiyotik") to listOf("J01"),
        listOf("bogaz") to listOf("R02"),
        listOf("burun tikanikligi", "burun") to listOf("R01"),
        listOf("astim", "nefes") to listOf("R03"),
        listOf("kas", "kas agrisi") to listOf("M02", "M03"),
        listOf("vitamin") to listOf("A11"),
        listOf("goz") to listOf("S01"),
        listOf("cilt", "yara", "yanik") to listOf("D"),
    )

    /** Güçlü (opioid) ağrı kesiciler ve kodeinli öksürük ilaçları elde olmayanlar arasında gösterilmez. */
    fun restricted(atc: String) = atc.startsWith("N02A") || atc.startsWith("R05DA")

    fun codes(query: String): List<String> {
        val q = TurkishSearch.fold(query.trim())
        if (q.length < 3) return emptyList()
        return GROUPS.filter { (words, _) -> words.any { it.startsWith(q) } }.flatMap { it.second }.distinct()
    }

    fun matches(atc: String, codes: List<String>) = atc.isNotEmpty() && codes.any { atc.startsWith(it) }
}
