package com.eczadolabi.ui

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** "AA/YYYY" -> ay; biçim tutmuyorsa null. */
fun parseExpiry(value: String): YearMonth? {
    val m = Regex("""^(\d{2})/(\d{4})$""").find(value) ?: return null
    val (month, year) = m.destructured
    return month.toInt().takeIf { it in 1..12 }?.let { YearMonth.of(year.toInt(), it) }
}

/**
 * Elle yazılan tarih: 0627, 062027, 06/27, 06.2027 -> "06/2027".
 * Boşsa boş; anlaşılamıyorsa null.
 */
fun normalizeExpiry(input: String): String? {
    if (input.isBlank()) return ""
    val m = Regex("""^\s*(\d{2})\s?[/.\- ]?\s?(20\d{2}|\d{2})\s*$""").find(input) ?: return null
    val (month, year) = m.destructured
    if (month.toInt() !in 1..12) return null
    return "$month/${if (year.length == 2) "20$year" else year}"
}

enum class ExpiryState { NONE, OK, SOON, PAST }

/** İlaç, kutudaki ayın son gününe kadar geçerlidir. 30 gün ve altı "yaklaşan". */
fun expiryState(value: String, today: LocalDate): ExpiryState {
    val month = parseExpiry(value) ?: return ExpiryState.NONE
    val days = ChronoUnit.DAYS.between(today, month.atEndOfMonth())
    return when {
        days < 0 -> ExpiryState.PAST
        days <= 30 -> ExpiryState.SOON
        else -> ExpiryState.OK
    }
}
