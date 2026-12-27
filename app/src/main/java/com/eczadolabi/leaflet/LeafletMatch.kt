package com.eczadolabi.leaflet

import com.eczadolabi.search.TurkishSearch
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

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

    /** Ürünü ayırt etmeyen sözcükler: "film tablet" ile "film kaplı tablet" aynıdır. */
    private val FILLER = setOf("film", "kapli")

    private fun key(name: String) = words(name).filter { it !in FILLER }.sorted()

    /** Yanlış prospektüs açılmasın: sorulmadan yalnız marka, doz ve biçim tutuyorsa açılır. */
    fun exact(name: String, rows: List<Leaflet>): Leaflet? =
        rows.filter { words(it.name) == words(name) }.singleOrNull()
            ?: rows.filter { key(it.name) == key(name) && words(it.name).firstOrNull() == words(name).firstOrNull() }.singleOrNull()

    /** Hata iletisi: bağlantı sorunu ile site sorunu ayrı söylenir. */
    fun reason(error: Throwable): String = when (error) {
        is UnknownHostException -> "İnternete ulaşılamadı. Bağlantınızı kontrol edin."
        is SocketTimeoutException -> "TİTCK sitesi zamanında yanıt vermedi. Biraz sonra yeniden deneyin."
        is SSLException -> "TİTCK sitesiyle güvenli bağlantı kurulamadı."
        else -> "TİTCK sitesinden alınamadı (${error.message ?: error.javaClass.simpleName})."
    }
}
