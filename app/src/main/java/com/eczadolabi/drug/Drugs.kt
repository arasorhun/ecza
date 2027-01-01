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

private val SUBSTANCE_SPLIT = Regex("""[,/+;]| ve """)
private val PACK_IN_BRACKETS = Regex("""\s*\(\s*\d+[^()]*\)\s*$""")
private val PACK_AFTER_COMMA = Regex("""\s*,\s*\d+\s*(ADET|TABLET|TB|KAPSÜL|KAPSUL|FİLM|FILM|DRAJE|FLAKON|AMPUL|SAŞE|SASE|POŞET|POSET|ML|G|GR)\b.*$""", RegexOption.IGNORE_CASE)

fun cleanName(name: String): String =
    name.replace(PACK_IN_BRACKETS, "").replace(PACK_AFTER_COMMA, "").trim().ifEmpty { name.trim() }

class DrugDb(val drugs: List<Drug>) {
    // Listede barkodu boş ürünler var; boş barkodlu kayıtlarla eşleşmesinler.
    private val barcodes by lazy { drugs.filter { it.barcode.isNotBlank() }.associateBy { it.barcode } }
    private val folded by lazy { drugs.map { TurkishSearch.fold(it.name) to it } }

    fun byBarcode(barcode: String): Drug? = barcodes[barcode]

    private val brands by lazy { folded.map { it.first.substringBefore(' ').trim(',', '.', '-', '®') }.filter { it.length >= 4 }.toSet() }

    /** Okunan yazıda listedeki bir marka geçiyor mu? */
    fun hasBrand(name: String): Boolean = words(name).any { it in brands }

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

    private val substances by lazy {
        drugs.asSequence().flatMap { substancesOf(it) }.distinctBy { TurkishSearch.fold(it) }
            .map { TurkishSearch.fold(it) to it }.toList()
    }

    /** Alerji yazarken öneri: (listede görünen, kaydedilecek etken madde). İlaç adı yazılırsa etken maddeleri gelir. */
    fun allergySuggestions(query: String, limit: Int = 6): List<Pair<String, String>> {
        val q = TurkishSearch.fold(query.trim())
        if (q.length < 3) return emptyList()
        val direct = substances.filter { q in it.first }
            .sortedWith(compareBy({ !it.first.startsWith(q) }, { it.first.length }))
            .map { it.second to it.second }
        val byName = search(query).flatMap { drug ->
            substancesOf(drug).map { "${drug.shortName.substringBefore(' ')} → $it" to it }
        }
        return (direct.take(limit / 2) + byName + direct.drop(limit / 2)).distinctBy { TurkishSearch.fold(it.second) }.take(limit)
    }

    private fun substancesOf(drug: Drug): List<String> = drug.realIngredient.split(SUBSTANCE_SPLIT).map { part ->
        val words = part.trim().split(" ").filter { it.isNotBlank() }
        words.dropLastWhile { TurkishSearch.fold(it) in salts }.ifEmpty { words }.joinToString(" ")
    }.filter { it.length >= 3 }

    private val salts by lazy {
        listOf("hcl", "hidroklorür", "hidroklorid", "trihidrat", "monohidrat", "dihidrat", "maleat", "sodyum", "potasyum", "mesilat", "besilat", "sitrat", "fumarat")
            .map { TurkishSearch.fold(it) }.toSet()
    }

    /**
     * Kutu yazısından okunan ada benzeyen ürünler (barkod etiketle kapalıysa ya da eski kayıtta).
     * Markanın ilk sözcüğü tutmalı; uzun adlarda tek harf hatası kabul edilir.
     */
    fun similar(name: String, strength: String = "", limit: Int = 4): List<Drug> {
        val words = words(name).filter { w -> w.length >= 4 && w.any(Char::isLetter) }
        if (words.isEmpty()) return emptyList()
        val wanted = words(strength).joinToString("")
        val all = words(name).filter { it.length >= 2 }
        return folded.asSequence()
            .mapNotNull { (full, drug) ->
                val brand = full.substringBefore(' ').trim(',', '.', '-', '®')
                val match = words.maxOf { w ->
                    when {
                        w == brand -> 100
                        w.length >= 5 && brand.length >= 5 && oneEditApart(w, brand) -> 60
                        else -> 0
                    }
                }
                if (match == 0) return@mapNotNull null
                val extra = all.count { it != brand && it in full } * 10
                val dose = if (wanted.isNotEmpty() && wanted in full.replace(" ", "")) 25 else 0
                drug to match + extra + dose
            }
            .sortedWith(compareByDescending<Pair<Drug, Int>> { it.second }.thenBy { it.first.shortName.length })
            .map { it.first }
            .distinctBy { it.shortName }
            .take(limit)
            .toList()
    }

    private fun words(text: String) = TurkishSearch.fold(text).split(' ', '/', '-').filter { it.isNotBlank() }

    private fun oneEditApart(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        return when {
            a.length == b.length -> a.drop(i + 1) == b.drop(i + 1)
            a.length > b.length -> a.drop(i + 1) == b.drop(i)
            else -> a.drop(i) == b.drop(i + 1)
        }
    }

    private val byIngredient by lazy {
        drugs.filter { it.atc.isNotEmpty() && it.ingredient.isNotEmpty() }.associate { TurkishSearch.fold(it.ingredient) to it.atc }
    }
    private val byBrand by lazy {
        drugs.filter { it.atc.isNotEmpty() }.associate { TurkishSearch.fold(it.name).substringBefore(' ') to it.atc }
    }

    /** Dolaptaki bir ilacın grubu: barkoddan, yoksa addan ya da etken maddeden. */
    fun atcOf(barcodes: List<String>, name: String, ingredient: String): String =
        barcodes.firstNotNullOfOrNull { byBarcode(it)?.atc?.ifEmpty { null } }
            ?: byBrand[TurkishSearch.fold(name).substringBefore(' ')]
            ?: byIngredient[TurkishSearch.fold(ingredient)]
            ?: ""

    /**
     * Dolapta olmayanlar: amaç, etken madde ya da ada uyan ürünler, etken maddeye göre toplanmış.
     * Çok markalı (yaygın) etken maddeler önce gelir.
     */
    fun catalogue(query: String, limit: Int = 15): List<Pair<String, List<Drug>>> {
        val q = TurkishSearch.fold(query.trim())
        if (q.length < 3) return emptyList()
        val codes = Purpose.codes(query)
        return folded.asSequence()
            .filter { (name, d) ->
                !Purpose.restricted(d.atc) && d.ingredient.isNotEmpty() &&
                    (Purpose.matches(d.atc, codes) || name.startsWith(q) || TurkishSearch.fold(d.ingredient).startsWith(q))
            }
            .map { it.second }
            .groupBy { TurkishSearch.fold(it.ingredient) }
            .values
            .map { group -> group.first().ingredient to group.distinctBy { it.shortName }.sortedBy { it.shortName } }
            .sortedByDescending { it.second.size }
            .take(limit)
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
