package com.eczadolabi.data

import com.eczadolabi.search.TurkishSearch

/**
 * Kullanıcının bildirdiği alerjiyi ilacın adı, etken maddesi ve ATC koduyla karşılaştırır.
 * Yalnız eşleşmeyi gösterir; uyarı çıkmaması ilacın güvenli olduğu anlamına gelmez.
 */
object Allergy {
    const val PENICILLIN = "Penisilin"
    const val CEPHALOSPORIN = "Sefalosporin"
    const val PAINKILLER = "Aspirin ve ağrı kesiciler"
    const val SULFA = "Sülfa antibiyotikleri"

    private class Group(val atc: List<String>, val words: List<String>)

    private val groups = mapOf(
        PENICILLIN to Group(
            listOf("J01C"),
            listOf("penisilin", "penicillin", "amoksisilin", "amoxicillin", "ampisilin", "ampicillin", "piperasilin", "piperacillin", "sultamisilin", "sultamicillin"),
        ),
        CEPHALOSPORIN to Group(
            listOf("J01DB", "J01DC", "J01DD", "J01DE"),
            listOf("sefaleksin", "cefalexin", "sefuroksim", "cefuroxime", "sefiksim", "cefixime", "seftriakson", "ceftriaxone", "sefaklor", "cefaclor", "sefdinir", "cefdinir", "sefpodoksim", "cefpodoxime", "sefazolin", "cefazolin"),
        ),
        PAINKILLER to Group(
            listOf("M01A", "N02BA", "B01AC06"),
            listOf("asetilsalisilik", "acetylsalicylic", "aspirin", "ibuprofen", "naproksen", "naproxen", "diklofenak", "diclofenac", "ketoprofen", "flurbiprofen", "indometazin", "indomethacin", "piroksikam", "piroxicam", "meloksikam", "meloxicam", "etodolak", "etodolac", "ketorolak", "ketorolac", "nimesulid"),
        ),
        SULFA to Group(
            listOf("J01E"),
            listOf("sulfametoksazol", "sulfamethoxazole", "sulfadiazin", "sulfasetamid", "sulfacetamide", "sulfasalazin"),
        ),
    )
    val common: List<String> get() = groups.keys.toList()

    /** Eşleşen alerjiler. */
    fun matches(allergies: List<String>, name: String, ingredient: String, atc: String): List<String> {
        val text = TurkishSearch.fold("$name $ingredient")
        return allergies.filter { allergy ->
            val group = groups[allergy]
            if (group != null) {
                // M01AX05 glukozamindir; ağrı kesici değildir.
                (atc != "M01AX05" && group.atc.any { atc.startsWith(it) }) || group.words.any { TurkishSearch.fold(it) in text }
            } else {
                val word = TurkishSearch.fold(allergy).trim()
                word.length >= 3 && word in text
            }
        }
    }
}
