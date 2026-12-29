package com.eczadolabi.data

const val MY_HOME = "Benim evim"

/** Elle eklenen ev de "kullanım kaydı" tablosunda tutulur; böylece eşitlenir ve yedeklenir. */
const val HOME_MARK = "@ev"

/** Kayıtta boş tutulan ev "Benim evim"dir. */
fun homeName(stored: String): String = stored.ifEmpty { MY_HOME }

fun storedHome(shown: String): String = personName(shown).take(30).let { if (it == MY_HOME || it == "Benim Evim") "" else it }

/** Seçilebilecek evler: "Benim evim" her zaman ilk sırada. */
fun homes(stored: List<String>): List<String> = listOf(MY_HOME) + stored.filter { it.isNotEmpty() }.distinct().sorted()
