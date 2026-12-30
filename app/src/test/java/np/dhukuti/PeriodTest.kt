package np.dhukuti

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodTest {
    private val today = LocalDate.of(2026, 12, 30)
    private fun d(m: Int, d: Int, y: Int = 2026) = LocalDate.of(y, m, d)

    @Test fun barsCoverEveryDayOnce() {
        for (m in 1..12) for (y in listOf(2024, 2026)) {
            val p = month(d(m, 15, y)); val days = p.parts().flatMap { w -> w.parts().map { it.day!! } }
            assertEquals("$m/$y", generateSequence(p.from) { it.plusDays(1) }.takeWhile { it <= p.to }.toList(), days)
        }
        assertEquals((1..12).map { month(d(it, 1)) }, year(2026).parts())
    }

    @Test fun weeksStartOnSunday() {
        assertEquals(d(12, 27), week(today).from); assertEquals("a Sunday starts its own week", d(12, 27), sunday(d(12, 27))); assertEquals("over New Year", d(1, 2, 2027), week(today).to)
        assertEquals("cut short by the month", listOf(d(12, 1) to d(12, 5), d(12, 6) to d(12, 12)), month(today).parts().take(2).map { it.from to it.to })
    }

    @Test fun oneDayOfAWeek() {
        val p = week(today).copy(day = today); assertTrue(today in p); assertFalse(d(12, 29) in p); assertTrue(d(12, 29) in p.copy(day = null))
        assertTrue(p in week(today).parts())
    }

    @Test fun periodsAreNamed() {
        assertEquals("in 2025", year(2025).said(today)); assertEquals("in December 2026", month(today).said(today)); assertEquals("today", week(today).copy(day = today).said(today))
        assertEquals("on Fri 25 Dec", week(today).copy(day = d(12, 25)).said(today)); assertEquals("on Thu 25 Dec 2025", week(d(12, 25, 2025)).copy(day = d(12, 25, 2025)).said(today))
        assertEquals("from 13 Dec to 19 Dec", week(d(12, 14)).said(today)); assertEquals("from 28 Dec 2025 to 3 Jan", week(d(1, 1)).said(today))
    }
}
