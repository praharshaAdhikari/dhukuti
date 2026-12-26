package np.dhukuti

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** The files have the layout of eSewa's Excel statement. Every name, number and amount in them is made up. */
class ImportTest {
    private fun bytes(name: String) = javaClass.getResourceAsStream("/$name.xls")!!.use { it.readBytes() }
    private val file = esewaFile(bytes("esewa"))!!

    @Test fun readsTheStatement() {
        val r = file.page.rows
        assertEquals("the cancelled payment is left out", 7, r.size)
        assertEquals(LocalDate.of(2026, 12, 19), file.from)
        assertEquals("made before its last day ended", LocalDateTime.of(2026, 12, 26, 9, 12, 28), file.until)
        val last = r.last()
        assertEquals(Entry(ESEWA, LocalDate.of(2026, 12, 25), 16 * 60 + 47, "Nabil Bank Ltd.", "Money transferred from NABIL BANK LTD.", 5000, 1, 16340), last)
        assertEquals("Sample Friend", r.single { it.paisa == 66500L }.name)
    }

    @Test fun longFileWithNepaliText() {
        val s = esewaFile(bytes("long"))!!; val r = s.page.rows
        assertEquals(700, r.size); assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), s.until)
        r.forEachIndexed { i, e -> assertEquals((if (i % 5 == 0) "नमुना पसल" else "Sample Shop") + " number $i", e.name); assertEquals((i % 7 + 1) * 100L, e.paisa) }
    }

    @Test fun refusesOtherFiles() {
        assertThrows(Unusable::class.java) { esewaFile(bytes("filtered")) }
        for (b in listOf(ByteArray(0), "%PDF-1.7".toByteArray(), ByteArray(5000), bytes("esewa").copyOf(3000))) assertNull(esewaFile(b))
        // Damage anywhere must end in "not a statement", never a crash or an endless loop.
        val good = bytes("esewa"); val rnd = java.util.Random(1)
        repeat(3000) { val b = good.copyOf(); repeat(4) { b[rnd.nextInt(b.size)] = rnd.nextInt().toByte() }; try { esewaFile(b) } catch (_: Unusable) {} }
    }

    @Test fun nothingIsAddedTwiceOrLost() {
        val l = Ledger()
        assertEquals("two equal payments that end on the same balance both count", 7, l.add(file.page))
        assertEquals(0, l.add(file.page)); assertEquals(16340L, l.balance(ESEWA))
        assertEquals("the later one of the same minute comes first", "Bank transfer charges", l.visible().first { it.date == LocalDate.of(2026, 12, 23) }.name)
        // The same payments already read from eSewa's own screen.
        val seen = Ledger(); seen.add(parseScreen(ESEWA, listOf("Statement", "FRI, DEC 25", "Money transferred from NABIL BANK LTD.", "50.00", "04:47 PM", "BALANCE", "163.40", "WED, DEC 23", "Bank transfer charges", "10.00", "09:56 PM", "BALANCE", "113.40"), LocalDate.of(2026, 12, 26)) { null }!!)
        assertEquals(5, seen.add(file.page))
    }

    /** Going back and forth between files and screen reading: each payment once, with the category you gave it. */
    @Test fun filesAndScreenAgree() {
        val today = LocalDate.of(2026, 12, 26); val day = LocalDate.of(2026, 12, 23)
        fun screen() = parseScreen(ESEWA, listOf("Statement", "WED, DEC 23", "Bank transfer charges", "10.00", "09:56 PM", "BALANCE", "113.40"), today) { null }!!
        for (screenFirst in listOf(true, false)) {
            val l = Ledger(); fun it() = l.rows.values.single { t -> t.date == day && t.balance == 11340L }
            l.add(if (screenFirst) screen() else file.page); val name = it().name
            l.sort(it().id, "Tea", "with Maya", "", true)
            l.add(if (screenFirst) file.page else screen())
            assertEquals(7, l.rows.size); assertEquals("Tea", it().cat); assertEquals("with Maya", it().note); assertEquals("a remembered shop is still known", name, it().name)
        }
        // A payment first saved from eSewa's notification, which has no balance.
        val e = file.page.rows.last(); val l = Ledger()
        l.add(Page(listOf(e.copy(name = "Money received", raw = "x", balance = null, minute = e.minute + 2, notif = true))))
        val id = l.rows.keys.single(); l.sort(id, "Income", "", "", false); l.add(file.page)
        assertEquals(7, l.rows.size); assertEquals("Income", l.rows.getValue(id).cat); assertEquals(e.balance, l.rows.getValue(id).balance)
    }

    @Test fun checkingSavesNothing() {
        val l = Ledger(); val f = Triple("a.xls", file, "")
        val (one, two, bad) = check(listOf(f, f, Triple("b.pdf", null, "no")), l.copy()) { null }
        assertEquals(0, l.rows.size); assertEquals(7, one.fresh); assertEquals("the same file chosen twice", 0, two.fresh); assertEquals("no", bad.problem)
    }

    @Test fun missingDays() {
        fun gap(until: LocalDateTime) = check(listOf(Triple("a.xls", file, "")), Ledger()) { until }[0].gap
        assertEquals("17 to 18 Dec are missing", gap(LocalDateTime.of(2026, 12, 17, 9, 0)))
        assertEquals("the day it was made on is not complete", "18 Dec is missing", gap(LocalDateTime.of(2026, 12, 18, 9, 0)))
        assertNull("18 Dec was complete", gap(LocalDateTime.of(2026, 12, 19, 0, 0)))
        assertNull(gap(LocalDateTime.of(2026, 12, 25, 9, 0)))
    }
}
