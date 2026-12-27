package com.eczadolabi.leaflet

import com.eczadolabi.search.TurkishSearch

/** TİTCK KÜB/KT listesindeki bir satır. */
data class Leaflet(val name: String, val url: String)

object LeafletMatch {
    private val LINK = Regex("""https://titck\.gov\.tr/[^"'<>]+?\.pdf""", RegexOption.IGNORE_CASE)
    private val TOKEN = Regex("""_token["']?\s*[:=]\s*["']([A-Za-z0-9]{20,})["']""")
    private val NUMBER = Regex("""\d+([.,]\d+)?""")

    fun token(page: String): String? = TOKEN.find(page)?.groupValues?.get(1)

    /** Sütun değeri HTML parçası ya da düz adres olabilir. */
    fun link(cell: String): String? = LINK.find(cell.replace("\\/", "/"))?.value?.replace(" ", "%20")

    /** Aramaya gönderilecek sözcük: markanın kendisi. */
    fun query(name: String): String = name.trim().substringBefore(' ').trim(',', '.', '®')

    private fun words(name: String) = TurkishSearch.fold(name.replace(Regex("""(?<=\d)(?=\p{L})"""), " "))
        .split(Regex("""[^a-z0-9%]+""")).filter { it.isNotEmpty() }

    private fun numbers(name: String) = NUMBER.findAll(name).map { it.value.replace(',', '.') }.sorted().toList()

    /** Markası tutan satırlar, en benzeyen önce. */
    fun rank(name: String, rows: List<Leaflet>): List<Leaflet> {
        val mine = words(name)
        val brand = mine.firstOrNull() ?: return emptyList()
        return rows.filter { words(it.name).firstOrNull() == brand }
            .sortedByDescending { row ->
                val theirs = words(row.name)
                val shared = mine.count { it in theirs } * 10 - (theirs.size - mine.size).let { if (it < 0) -it else it }
                shared + if (numbers(name) == numbers(row.name)) 100 else 0
            }
    }

    /** Yanlış prospektüs açılmasın: sorulmadan yalnız ad bütünüyle aynıysa açılır. */
    fun exact(name: String, rows: List<Leaflet>): Leaflet? =
        rows.filter { words(it.name) == words(name) }.singleOrNull()
}
