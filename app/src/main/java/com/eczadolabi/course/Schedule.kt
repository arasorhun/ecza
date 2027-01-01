package com.eczadolabi.course

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Kür hesapları; Android'e bağlı değil, sınanabilir. */
object Schedule {
    /** Bitiş gününden sonra, eksik dozlar için en fazla bu kadar gün daha hatırlatılır. */
    private const val EXTRA_DAYS = 7L

    /** Kür kaydında days bu değerse kayıt reçete yenilemedir; startDay yenileme günüdür. */
    const val RENEWAL = -1

    /** Yenileme gününden kaç gün önce hatırlatılır. */
    private val RENEWAL_BEFORE = longArrayOf(7, 3, 1, 0)

    /** Kayıt lens takibiyse days eksi kullanım süresidir (-30 = aylık); startDay takıldığı gündür. */
    fun isLens(days: Int): Boolean = days <= -2

    /** Değiştirilmediyse bu kadar gün boyunca her gün yeniden hatırlatılır. */
    private const val LENS_LATE_DAYS = 7L

    /** Yalnız öneri; kullanıcı değiştirip onaylar. */
    fun defaultTimes(perDay: Int): List<String> = when (perDay) {
        1 -> listOf("09:00")
        2 -> listOf("09:00", "21:00")
        3 -> listOf("08:00", "14:00", "20:00")
        else -> listOf("08:00", "12:00", "16:00", "20:00")
    }

    fun parse(times: String): List<LocalTime> =
        times.split(",").mapNotNull { runCatching { LocalTime.parse(it.trim()) }.getOrNull() }.sorted().distinct()

    /** days 0 ise süresiz; toplam doz yoktur (0). */
    fun total(days: Int, times: String): Int = days * parse(times).size

    /** Bugünün henüz karşılanmamış saatleri: bugün kaydedilen her içiş sıradaki bir saati kapatır. */
    fun pending(today: List<Long>, takenToday: Int): List<Long> = today.sorted().drop(takenToday)

    /**
     * (after, until] aralığındaki hatırlatma anları. taken toplam doza ulaştıysa hiç yoktur.
     */
    fun occurrences(
        startDay: Long, days: Int, times: String, taken: Int, after: Long, until: Long, zone: ZoneId,
    ): List<Long> {
        val list = parse(times)
        if (isLens(days)) {
            val change = startDay - days
            return (-1L..LENS_LATE_DAYS).flatMap { offset ->
                list.map { LocalDate.ofEpochDay(change + offset).atTime(it).atZone(zone).toInstant().toEpochMilli() }
            }.filter { it > after && it <= until }.sorted()
        }
        if (days == RENEWAL) return RENEWAL_BEFORE.flatMap { before ->
            list.map { LocalDate.ofEpochDay(startDay - before).atTime(it).atZone(zone).toInstant().toEpochMilli() }
        }.filter { it > after && it <= until }.sorted()
        if (list.isEmpty() || until <= after || (days > 0 && taken >= total(days, times))) return emptyList()
        var day = maxOf(LocalDate.ofEpochDay(startDay), java.time.Instant.ofEpochMilli(after).atZone(zone).toLocalDate())
        var last = java.time.Instant.ofEpochMilli(until).atZone(zone).toLocalDate()
        if (days > 0) last = minOf(last, LocalDate.ofEpochDay(startDay + days - 1 + EXTRA_DAYS))
        val result = mutableListOf<Long>()
        while (!day.isAfter(last)) {
            list.forEach {
                val at = day.atTime(it).atZone(zone).toInstant().toEpochMilli()
                if (at > after && at <= until) result += at
            }
            day = day.plusDays(1)
        }
        return result
    }
}
