package com.eczadolabi.course

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val start = LocalDate.of(2026, 12, 29).toEpochDay()
    private fun at(day: Int, hour: Int) =
        LocalDate.of(2026, 12, 29).plusDays(day.toLong()).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun araliktakiSaatleriVerir() {
        assertEquals(listOf(at(0, 21), at(1, 9)), Schedule.occurrences(start, 5, "09:00,21:00", 0, at(0, 10), at(1, 10), zone))
    }

    @Test fun dozTamamlanincaBiter() {
        assertEquals(10, Schedule.total(5, "09:00,21:00"))
        assertEquals(emptyList<Long>(), Schedule.occurrences(start, 5, "09:00,21:00", 10, at(0, 0), at(3, 0), zone))
    }

    @Test fun eksikDozdaBirHaftaDahaSurer() {
        assertEquals(1, Schedule.occurrences(start, 2, "09:00", 1, at(8, 0), at(20, 0), zone).size)
        assertEquals(0, Schedule.occurrences(start, 2, "09:00", 1, at(9, 0), at(20, 0), zone).size)
    }

    @Test fun suresizKurDevamEder() {
        assertEquals(1, Schedule.occurrences(start, 0, "09:00", 500, at(100, 0), at(100, 23), zone).size)
    }

    @Test fun yenilemeYediUcBirGunOnceVeGunundeHatirlatir() {
        val date = start + 10
        assertEquals(
            listOf(at(3, 10), at(7, 10), at(9, 10), at(10, 10)),
            Schedule.occurrences(date, Schedule.RENEWAL, "10:00", 0, at(0, 0), at(30, 0), zone),
        )
    }

    @Test fun lensBirGunOncedenBaslarGecikinceBirHaftaSurer() {
        val all = Schedule.occurrences(start, -14, "10:00", 0, at(0, 0), at(40, 0), zone)
        assertEquals(at(13, 10), all.first())
        assertEquals(at(21, 10), all.last())
        assertEquals(9, all.size)
    }

    @Test fun bugunIcilenlerIlkSaatleriKapatir() {
        assertEquals(listOf(at(0, 21)), Schedule.pending(listOf(at(0, 21), at(0, 9)), 1))
    }

    @Test fun baslangictanOnceHatirlatmaz() {
        assertEquals(listOf(at(0, 9)), Schedule.occurrences(start, 1, "09:00", 0, at(-3, 0), at(0, 12), zone))
    }
}
