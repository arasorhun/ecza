package com.eczadolabi.drug

import com.eczadolabi.search.TurkishSearch
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** TİTCK Ruhsatlı Ürünler Listesi'ndeki bir ürün (bir ambalaj). */
data class Drug(val barcode: String, val name: String, val ingredient: String, val atc: String, val company: String) {
    /** Kartta görünen ad: kutu adedi atılmış ürün adı. */
    val shortName: String get() = cleanName(name)

    /** Listedeki "other cold preparations" gibi grup adları etken madde değildir. */
    val realIngredient: String
        get() = ingredient.takeUnless { it.lowercase().startsWith("other") || "combination" in it.lowercase() }.orEmpty()
}

private val PACK_IN_BRACKETS = Regex("""\s*\(\s*\d+[^()]*\)\s*$""")
private val PACK_AFTER_COMMA = Regex("""\s*,\s*\d+\s*(ADET|TABLET|TB|KAPSÜL|KAPSUL|FİLM|FILM|DRAJE|FLAKON|AMPUL|SAŞE|SASE|POŞET|POSET|ML|G|GR)\b.*$""", RegexOption.IGNORE_CASE)

fun cleanName(name: String): String =
    name.replace(PACK_IN_BRACKETS, "").replace(PACK_AFTER_COMMA, "").trim().ifEmpty { name.trim() }

class DrugDb(val drugs: List<Drug>) {
    private val barcodes by lazy { drugs.associateBy { it.barcode } }
    private val folded by lazy { drugs.map { TurkishSearch.fold(it.name) to it } }

    fun byBarcode(barcode: String): Drug? = barcodes[barcode]

    /** Ad yazarken öneri: yazılan bütün parçalar geçmeli; aynı ürünün farklı kutuları bir kez çıkar. */
    fun search(query: String, limit: Int = 5): List<Drug> {
        val words = TurkishSearch.fold(query).split(" ").filter { it.isNotBlank() }
        if (words.sumOf { it.length } < 3) return emptyList()
        return folded.asSequence()
            .filter { (name, _) -> words.all { it in name } }
            .sortedBy { (name, _) -> if (name.startsWith(words[0])) 0 else 1 }
            .map { it.second }
            .distinctBy { it.shortName }
            .take(limit)
            .toList()
    }

    fun write(out: OutputStream) {
        GZIPOutputStream(out).bufferedWriter().use { w ->
            drugs.forEach { w.appendLine(listOf(it.barcode, it.name, it.ingredient, it.atc, it.company).joinToString("\t")) }
        }
    }

    companion object {
        fun read(input: InputStream): DrugDb = DrugDb(
            GZIPInputStream(input).bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    line.split("\t").takeIf { it.size == 5 }?.let { Drug(it[0], it[1], it[2], it[3], it[4]) }
                }.toList()
            }
        )
    }
}
