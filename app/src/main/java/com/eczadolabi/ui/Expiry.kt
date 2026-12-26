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
