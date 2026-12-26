package com.eczadolabi.drug

/** TİTCK sayfasındaki en güncel dosya. date: "GG.AA.YYYY". */
data class Release(val url: String, val date: String)

object UpdateRules {
    const val PAGE = "https://titck.gov.tr/dinamikmodul/85"
    private val LINK = Regex("""href="(https://titck\.gov\.tr/storage/[^"]*?(\d{2}\.\d{2}\.\d{4})[^"/]*\.xlsx)"""")

    /** Sayfadaki en yeni tarihli liste; bağlantı yoksa sayfa düzeni değişmiştir. */
    fun latest(html: String): Release? = LINK.findAll(html)
        .map { Release(it.groupValues[1], it.groupValues[2]) }
        .maxByOrNull { sortable(it.date) }

    fun isNewer(date: String, than: String) = sortable(date) > sortable(than)

    /** Yeni liste eskisinden belirgin biçimde küçükse bozuktur. */
    fun acceptable(newCount: Int, currentCount: Int) = newCount >= currentCount * 0.9

    private fun sortable(date: String) = date.split(".").reversed().joinToString("")
}
