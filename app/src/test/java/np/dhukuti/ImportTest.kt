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

    // The banks' PDFs, as the text the PDF library gives for them: some values before their labels, and the row number stuck to the balance.
    private val sid = """S.N Transaction Date Description Withdraw Deposit Balance
Page : 1
SAMPLE PERSON
ACCOUNT STATEMENT
From : 18-12-2026
25-12-2026To : A/C Type : SVZA
A/C No. : 00000000000
Interest rate : 2.75
Accrued Interest : 1.00
Opening Balance : 46,259.50
Closing Balance : 44,719.50
2026-12-18 Opening Balance - - 46,259.50
2026-12-18 00:00:00 Fund Trf frm NABIL BANK LTD - LAW:100000000000 FUN - 100.00 46,359.501
2026-12-23 00:00:00 Fund Trf to NABIL BANK LTD (ESEW- Utility Payment, FUN 1,000.00 - 45,359.502"""
    private val sid2 = """2026-12-24 00:00:00 Fund Trf to NABIL BANK LTD (ESEW- Utility Payment, FUN 100.00 - 45,259.503
2026-12-25 00:00:00 Fund Trf to NABIL BANK LTD (ESEW- Utility Payment, FUN 190.00 - 45,069.504
2026-12-25 00:00:00 Fund Trf to A/C PAYABLE IBFT (IN- 10000001ABcd,Mob FUN 350.00 - 44,719.505
2026-12-25 Closing Balance - - 44,719.50
It is understood and agreed that unless we/the bank receive notice in writing of any exception"""
    private val nabil = """Electronic Account Statement
2026-12-18From Date :
2026-12-25To Date :
Opening Balance : 250.00
Closing Balance : 200.00
S.N Transaction Date Description Cheque Number Withdraw Deposit Balance
2026-12-18 Opening Balance - - 250.00
2026-12-25 00:00:00 eSewa Load
9800000000,
300000003
50.00 - 200.001
2026-12-25 Closing Balance - - 200.00
For a certified statement, please visit your nearest Nabil
branch."""
    private val gime = """Electronic Account Statement
From 18-12-2026 To 25-12-2026
Opening Balance 0.00
Closing Balance 349.75
TXN Date Value Date Description Remarks Withdraw Deposit Balance
2026-12-23 2026-12-23 MOS::ECOMTOPUP ABC0000000:98
00000000:500:FE
500.25 - 349.75
2026-12-23 2026-12-23 WD:1700000000000:GLBBNP
KA
00 - 850.00 850.00
Records: 2 of 2 Page: 1 of 1"""
    private val sanima = """Electronic Account Statement
SAMPLE PERSONAccount Holder's
000000000000000Account Number :
2026-12-18From Date :
2026-12-25To Date :
Currency Code : NPR
Account Interest Rate: 2.75%
Accrued Interest : 1.00
Opening Balance : 20,000.00
Closing Balance : 21,250.00
Transaction Date Description Withdraw Deposit BalanceS.N
2026-12-18 Opening Balance - - 20,000.00
2026-12-25 for rent,ABCDNPKA; 5,010.00 - 21,250.001
2026-12-25 ESEWA,100000002, 740.00 - 26,260.002
2026-12-23 ABCDNPKA-100000003: - 7,000.00 27,000.003
2026-12-25 Closing Balance - - 21,250.00"""
    /** From top to bottom, a value stands after its label. */
    private fun read(b: ByteArray, pages: List<String>) = bankFile(b, pages, pages.map { it.replace(Regex("""(?m)^([\d-]{10})(From|To)( Date)? :"""), "$2$3 : $1") })
    private fun made(s: String) = "%PDF-1.5 /CreationDate(D:$s)".replace("\r", "").toByteArray()
    private val evening = made("20261225211846+05'45'")

    @Test fun readsBankPdfs() {
        val s = read(evening, listOf(sid, sid2))!!
        assertEquals(SID, s.acct); assertEquals(LocalDate.of(2026, 12, 18), s.from); assertEquals(LocalDateTime.of(2026, 12, 25, 21, 18, 46), s.until)
        assertEquals(listOf(10000L, -100000L, -10000L, -19000L, -35000L), s.page.rows.map { it.paisa * it.dir })
        assertEquals(listOf("Nabil Bank Ltd", ESEWA_PAYMENT, ESEWA_PAYMENT, ESEWA_PAYMENT, BANK_TRANSFER), s.page.rows.map { it.name })
        val n = read(evening, listOf(nabil))!!
        assertEquals(Entry(NABIL, LocalDate.of(2026, 12, 25), -1, "eSewa Load", "eSewa Load 9800000000, 300000003", 5000, -1, 20000), n.page.rows.single())
        val g = read(made("20261225153844Z"), listOf(gime))!!
        assertEquals("oldest first", listOf(85000L, -50025L), g.page.rows.map { it.paisa * it.dir }); assertEquals("Ecom Top Up", g.page.rows[1].name)
        assertEquals("Nepal's time", LocalDateTime.of(2026, 12, 25, 21, 23, 44), g.until)
        assertEquals("a file made later holds the whole last day", LocalDateTime.of(2026, 12, 26, 0, 0), read(made("20270102000000Z"), listOf(gime))!!.until)
        assertEquals("nothing says when it was made", LocalDateTime.of(2026, 12, 25, 0, 0), read(ByteArray(9), listOf(gime))!!.until)
        val none = nabil.replace("Closing Balance : 200.00", "Closing Balance : 250.00").lines().filterNot { "50.00 - 200.00" in it || "00:00:00" in it }.joinToString("\n")
        assertEquals("a week without payments", 0, read(evening, listOf(none))!!.page.rows.size)
    }

    /** A year or more of payments. iPhones match text differently, so a long file could run out of room there. */
    @Test fun readsALongBankPdf() {
        val n = 3000; fun row(i: Int) = "2026-12-23 00:00:00 Fund Trf to NABIL BANK LTD (ESEW- Utility Payment, FUN 1.00 - ${n - i}.00$i"
        val s = read(evening, listOf(sid.lines().take(8).joinToString("\n") + "\nOpening Balance : $n.00\nClosing Balance : 0.00", *(1..n).map(::row).chunked(40).map { it.joinToString("\n") }.toTypedArray(), sid2.lines().last()))!!
        assertEquals(n, s.page.rows.size); assertEquals(n * 100L, s.page.rows.sumOf { it.paisa })
    }

    @Test fun refusesDamagedBankPdfs() {
        assertNull(read(evening, listOf("An invoice. Opening Balance 5.00"))); assertNull(read(evening, emptyList()))
        fun refused(vararg p: String) = assertThrows(Unusable::class.java) { read(evening, p.toList()) }
        assertNull("the last page is missing", read(evening, listOf(sid)))
        refused(sid, sid2.lines().last()); refused(sid.replace("46,359.50", "46,358.50"), sid2)   // a page in the middle missing, a digit changed
        for (row in (sid + "\n" + sid2).lines().filter { "00:00:00" in it }) refused((sid + "\n" + sid2).replace(row, ""))
        refused(gime.replace("850.00 850.00", "- 850.00")); refused(gime.replace("2026-12-23 2026-12-23 MOS", "2026-11-23 2026-11-23 MOS"))
    }

    @Test fun bankFilesAndScreensAgree() {
        val today = LocalDate.of(2026, 12, 26); val pdf = read(evening, listOf(sid, sid2))!!.page
        val screen = parseScreen(SID, listOf("Full Statement", "Fri, 25 Dec",
            "Fund Trf to A/C PAYABLE IBFT (IN-10000001ABcd,Mob FUN MOB/SBLQR00110000001ABcd,Mobile Convergent,QR camera,NEW SAMPLE TRADING CENTER\nDr. NPR 350.00\nNPR 44,719.50\nRaise Dispute"), today) { null }!!
        for (screenFirst in listOf(true, false)) {
            val l = Ledger(); l.add(if (screenFirst) screen else pdf); l.add(if (screenFirst) pdf else screen)
            assertEquals(5, l.rows.size); assertEquals(4471950L, l.balance(SID)); assertEquals(0, l.gaps(SID))
            assertEquals("the screen knows the shop", "New Sample Trading Center", l.rows.values.single { it.paisa == 35000L }.name)
        }
        val l = Ledger(); l.add(pdf); assertEquals(0, l.add(pdf))
        val (a, b) = l.rows.values.filter { it.name == ESEWA_PAYMENT }
        l.sort(a.id, "Tea", "", "", true)
        assertNull("one nameless payment says nothing about the next", l.rows.getValue(b.id).cat); assertNull(l.usual(b)); assertTrue(l.rules.isEmpty())
    }

    @Test fun readsSanimasPdf() {
        val s = read(evening, listOf(sanima))!!
        assertEquals(SANIMA, s.acct); assertEquals(LocalDate.of(2026, 12, 18), s.from); assertEquals(LocalDateTime.of(2026, 12, 25, 21, 18, 46), s.until)
        assertEquals("oldest first", listOf(700000L, -74000L, -501000L), s.page.rows.map { it.paisa * it.dir })
        assertEquals("the file leaves out who sent money", listOf(BANK_TRANSFER, ESEWA_PAYMENT, BANK_TRANSFER), s.page.rows.map { it.name })
        assertTrue(s.page.rows.all { it.minute == -1 })
        val l = Ledger(); assertEquals(3, l.add(s.page)); assertEquals(0, l.add(s.page))
        val none = sanima.replace("Closing Balance : 21,250.00", "Closing Balance : 20,000.00").lines().filterNot { Regex(".*00[123]").matches(it) }.joinToString("\n")
        assertEquals("a week without payments", 0, read(evening, listOf(none))!!.page.rows.size)
        for (row in sanima.lines().filter { Regex(".*00[123]").matches(it) }) assertThrows(Unusable::class.java) { read(evening, listOf(sanima.replace(row, ""))) }
        assertThrows(Unusable::class.java) { read(evening, listOf(sanima.replace("26,260.00", "26,261.00"))) }
        assertNull("the heading is missing", read(evening, listOf(sanima.lines().drop(8).joinToString("\n"))))
        assertNull("not in rupees", read(evening, listOf(sanima.replace("NPR", "USD"))))
    }

    @Test fun sanimaFileAndScreenAgree() {
        val pdf = read(evening, listOf(sanima))!!.page
        val screen = parseScreen(SANIMA, listOf("Full Statement", "Opening Balance\nNPR 20,000.00\nClosing Balance\nNPR 21,250.00", "Fri, 25 Dec",
            "for rent,ABCDNPKA;100000001/20000000000001\nNPR 5,010.00\nNPR 21,250.00", "ESEWA,100000002,MOBILE/20000000000002\nNPR 740.00\nNPR 26,260.00",
            "Wed, 23 Dec", "ABCDNPKA-100000003:SAMPLE PERSON\nNPR 7,000.00\nNPR 27,000.00"), LocalDate.of(2026, 12, 26)) { null }!!
        for (screenFirst in listOf(true, false)) {
            val l = Ledger(); fun it() = l.rows.values.single { t -> t.paisa == 74000L }
            l.add(if (screenFirst) screen else pdf); l.sort(it().id, "Tea", "with Maya", "", false); assertEquals(0, l.add(if (screenFirst) pdf else screen))
            assertEquals(3, l.rows.size); assertEquals("Tea", it().cat); assertEquals("with Maya", it().note)
            assertEquals(2125000L, l.balance(SANIMA)); assertEquals(0, l.gaps(SANIMA))
            assertEquals("the screen knows the sender", "Sample Person", l.rows.values.single { it.dir == 1 }.name)
        }
    }

    @Test fun transfersBetweenFilesAreLinked() {
        val l = Ledger(); l.add(file.page); l.add(read(evening, listOf(nabil))!!.page); l.add(read(evening, listOf(gime))!!.page)
        assertEquals("Transfer", l.rows.values.single { it.acct == NABIL }.cat)
        assertTrue(l.rows.values.filter { it.acct == GIME && it.dir == 1 }.all { it.cat == null || it.cat == "Transfer" })
    }
}
