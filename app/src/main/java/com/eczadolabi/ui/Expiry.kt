package com.eczadolabi.ui

import java.time.YearMonth

/** "AA/YYYY" biçimini çözer; geçersizse null. */
fun parseExpiry(text: String): YearMonth? {
    val match = Regex("""(0?[1-9]|1[0-2])\s?[/.\-]\s?(20\d\d)""").matchEntire(text.trim()) ?: return null
    return YearMonth.of(match.groupValues[2].toInt(), match.groupValues[1].toInt())
}
