package au.ridefare.app.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Australian national + NSW public holidays. Used only to nudge the demand model. */
object Holidays {
    private val cache = HashMap<Int, Set<LocalDate>>()

    fun isHoliday(d: LocalDate): Boolean = forYear(d.year).contains(d)

    fun name(d: LocalDate): String? = if (isHoliday(d)) "public holiday" else null

    private fun forYear(y: Int): Set<LocalDate> = cache.getOrPut(y) {
        val s = HashSet<LocalDate>()
        fun nextWeekday(d: LocalDate): LocalDate =
            if (d.dayOfWeek == DayOfWeek.SATURDAY) d.plusDays(2)
            else if (d.dayOfWeek == DayOfWeek.SUNDAY) d.plusDays(1) else d

        s += nextWeekday(LocalDate.of(y, 1, 1))                     // New Year's Day
        s += nextWeekday(LocalDate.of(y, 1, 26))                    // Australia Day
        val easter = easterSunday(y)
        s += easter.minusDays(2); s += easter.minusDays(1); s += easter; s += easter.plusDays(1)
        s += LocalDate.of(y, 4, 25)                                 // Anzac Day
        s += LocalDate.of(y, 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.MONDAY)) // King's Birthday
        s += LocalDate.of(y, 10, 1).with(TemporalAdjusters.dayOfWeekInMonth(1, DayOfWeek.MONDAY)) // Labour Day (NSW)
        val xmas = LocalDate.of(y, 12, 25)
        s += xmas
        s += LocalDate.of(y, 12, 26)
        // substitute days when Christmas / Boxing Day fall on a weekend
        if (xmas.dayOfWeek == DayOfWeek.SATURDAY) { s += LocalDate.of(y, 12, 27); s += LocalDate.of(y, 12, 28) }
        if (xmas.dayOfWeek == DayOfWeek.SUNDAY) { s += LocalDate.of(y, 12, 27) }
        if (xmas.dayOfWeek == DayOfWeek.FRIDAY) { s += LocalDate.of(y, 12, 28) }
        s
    }

    /** Anonymous Gregorian algorithm. */
    fun easterSunday(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100
        val d = b / 4; val e = b % 4; val f = (b + 8) / 25
        val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, day)
    }
}
