package np.dhukuti

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Made-up statements from iphone/make_pdfs.py, read with each phone's own kind of PDF reader. */
class PdfTest {
    private fun read(name: String) = pdfStatement(javaClass.getResourceAsStream("/$name.pdf")!!.use { it.readBytes() })!!
    private fun check(name: String, acct: String, amounts: List<Long>, names: List<String>) = read(name).let { s ->
        assertEquals(acct, s.acct); assertEquals(LocalDate.of(2026, 12, 18), s.from); assertEquals(LocalDateTime.of(2026, 12, 25, 21, 18, 46), s.until)
        assertEquals(amounts, s.page.rows.map { it.paisa * it.dir }); assertEquals(names, s.page.rows.map { it.name })
    }

    @Test fun siddhartha() = check("siddhartha", SID, listOf(10000L, -100000L, -10000L, -19000L, -35000L), listOf("Nabil Bank Ltd", ESEWA_PAYMENT, ESEWA_PAYMENT, ESEWA_PAYMENT, BANK_TRANSFER))
    @Test fun nabil() { check("nabil", NABIL, listOf(-5000L), listOf("eSewa Load")); assertEquals("eSewa Load 9800000000, 300000003", read("nabil").page.rows.single().raw) }
    @Test fun globalIme() = check("gime", GIME, listOf(85000L, -50025L), listOf("Wd Glbbnp Ka", "Ecom Top Up"))
    @Test fun sanima() = check("sanima", SANIMA, listOf(700000L, -74000L, -501000L), listOf(BANK_TRANSFER, ESEWA_PAYMENT, BANK_TRANSFER))
}
