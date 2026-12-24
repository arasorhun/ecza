package com.eczadolabi.search

import java.text.Collator
import java.util.Locale

/** "agri" yazınca "Ağrı" bulunsun diye Türkçe harfleri sadeleştirir. */
object TurkishSearch {
    private val tr = Locale("tr", "TR")

    fun fold(text: String): String = text.lowercase(tr).map {
        when (it) {
            'ç' -> 'c'
            'ğ' -> 'g'
            'ı' -> 'i'
            'ö' -> 'o'
            'ş' -> 's'
            'ü' -> 'u'
            'â' -> 'a'
            'î' -> 'i'
            'û' -> 'u'
            else -> it
        }
    }.joinToString("")

    fun <T> filterSorted(items: List<T>, query: String, name: (T) -> String, extra: (T) -> String): List<T> {
        val q = fold(query.trim())
        val collator = Collator.getInstance(tr)
        return items
            .filter { fold(name(it)).contains(q) || fold(extra(it)).contains(q) }
            .sortedWith { a, b -> collator.compare(name(a), name(b)) }
    }
}
