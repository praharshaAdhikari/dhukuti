package np.dhukuti

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** What only the Android app has. The other tests also run in the iPhone version. */
class AppTest {
    private val today = LocalDate.of(2026, 12, 25)

    private fun tap(acct: String, days: Int, used: Map<String, Int>, vararg p: Part) = nextTap(acct, p.toList(), days, used)?.let { (x, _) -> x.text.ifEmpty { "#" + x.id } }
    private fun b(text: String, id: String = "") = Part(text, id, true)

    /** Buttons as the real apps showed them on 25 Dec 2026. */
    @Test fun updateTapsOnlyTheWayToTheStatement() {
        val none = emptyMap<String, Int>()
        assertEquals("#statementIcon", tap(ESEWA, 7, none, b("", "homeIcon"), b("", "statementIcon"), b("Statement"), b("", "supportIcon")))
        assertEquals("the fingerprint button, not the password one", "Login with fingerprint", tap(ESEWA, 7, none, b("Login with eSewa ID", "buttonLoginWithMobile"), b("Login with fingerprint", "frameBiometric"), b("Forgot MPIN?", "buttonForgotMpin")))
        assertEquals("Statement", tap(SID, 7, none, b("Donate PM Relief Fund"), b("Statement"), b("My Accounts"), b("Send Money\nTab 4 of 5")))
        assertEquals("Statement", tap(SANIMA, 7, none, b("Fixed Deposit"), b("Statement"), b("Accounts"), b("Send Money\nTab 4 of 5")))
        assertNull("a payment page is left alone", tap(SANIMA, 7, none, b("Send Money"), b("Confirm"), b("Pay"), b("Next")))
        assertEquals("My Accounts", tap(NABIL, 7, none, b("My Accounts"), b("Load Wallet"), b("Send Money")))
        assertEquals("Statement", tap(NABIL, 7, none, Part("My Accounts", "", false), b("Statement"), b("Share Info")))
        val home = arrayOf(b("Fund Transfer", "btn_transfer_fund"), b("View All", "img_more_services"), b("View All", "view_all_transaction"), b("View Statement", "view_statement"))
        assertEquals("Show amount", tap(GIME, 7, none, b("Show amount", "visibility_button"), *home))
        assertFalse("home names the statement too", isHistory(GIME, home.toList()))
        assertEquals("view_statement", nextTap(GIME, listOf(b("Hide amount", "visibility_button"), *home), 7, none)!!.first.id)
        assertNull("a payment page is left alone", tap(SID, 7, none, b("Send Money"), b("Confirm"), b("Pay"), b("Next")))
        assertNull("a sign-in page is left alone", tap(NABIL, 7, none, b("Password"), b("Forgot Password/Pin?"), b("Scan & Pay")))
        assertNull("not a third time", tap(SID, 7, mapOf("Statement" to 2), b("Statement")))
    }

    @Test fun passwordsGoOnlyToASignInPage() {
        val sid = listOf(b("Password"), b("Remember Me"), b("Login with Fingerprint"), b("Login"), b("Forgot Password?"))
        assertTrue(isSignIn(SID, sid)); assertEquals("not the fingerprint one", "Login", signInButton(sid)!!.text)
        assertTrue(isSignIn(NABIL, listOf(b("Password"), b("Forgot Password/Pin?")))); assertTrue(isSignIn(GIME, listOf(b("Login", "btn_login"), b("Forgot Password", "tv_forgot_password"))))
        assertFalse("its PIN also pays", isSignIn(ESEWA, listOf(b("LOGIN", "buttonLogin"), b("Forgot MPIN?", "buttonForgotMpin")))); assertFalse(ESEWA in CAN_SIGN_IN); assertFalse(SANIMA in CAN_SIGN_IN)
        for (a in CAN_SIGN_IN) assertFalse("a payment page", isSignIn(a, listOf(b("Transaction PIN"), b("Confirm"), b("Login"))))
    }

    /** Siddhartha's page on 25 Dec 2026: the day buttons are there while the list is still loading. */
    @Test fun aStatementStillLoadingIsNotRead() {
        val buttons = listOf("Full Statement", "7 Days", "15 Days", "1 Month", "Filter")
        assertFalse(loaded(null)); assertFalse(loaded(parseScreen(SID, buttons, today) { null })); assertTrue(loaded(parseScreen(SID, sidStatement, today) { null }))
        assertTrue("no payments, but loaded", loaded(parseScreen(SID, buttons + "Opening Balance\nNPR 45,259.50\nClosing Balance\nNPR 45,259.50", today) { null }))
    }

    @Test fun updatePicksARangeThatReachesBackFarEnough() {
        val page = arrayOf(b("Back"), Part("Full Statement", "", false), b("7 Days"), b("15 Days"), b("1 Month"), b("Filter"))
        assertEquals("7 Days", tap(SID, 7, emptyMap(), *page)); assertEquals("15 Days", tap(NABIL, 8, emptyMap(), *page)); assertEquals("1 Month", tap(SID, 90, emptyMap(), *page))
        assertEquals("7 Days", tap(SANIMA, 7, emptyMap(), *page)); assertEquals("1 Month", tap(SANIMA, 20, emptyMap(), *page)); assertNull("once", tap(SANIMA, 7, mapOf(RANGE_TAP to 1), *page))
        assertNull("once", tap(SID, 7, mapOf(RANGE_TAP to 1), *page)); assertNull("nothing on eSewa's statement", tap(ESEWA, 7, emptyMap(), b("Search Statement"), b("Download"), b("REDO", "redoPayment")))
    }

    @Test fun sanimaAdvertIsSkippedOnlyWhenItIsAllThereIs() {
        val skip = b("Skip"); val blank = b("")
        assertEquals(SKIP, nextTap(SANIMA, listOf(blank, blank, skip), 1, emptyMap())?.second)
        assertNull("something else is named", nextTap(SANIMA, listOf(skip, Part("Amount", "", false)), 1, emptyMap()))
        assertNull(nextTap(SANIMA, listOf(skip, b("Confirm")), 1, emptyMap())); assertNull(nextTap(SID, listOf(blank, skip), 1, emptyMap()))
        assertNull("not a third time", nextTap(SANIMA, listOf(skip), 1, mapOf(SKIP to 2)))
    }

    @Test fun nabilNoticeIsSkippedOnlyWhenItIsTheNotice() {
        val skip = Part("Skip", "", true); val other = Part("Don't show this again", "", true)
        assertEquals(SKIP, nextTap(NABIL, listOf(skip, other), 1, emptyMap())?.second)
        assertEquals(null, nextTap(NABIL, listOf(skip), 1, emptyMap()))
        assertEquals(null, nextTap(SID, listOf(skip, other), 1, emptyMap()))
        assertEquals(null, nextTap(NABIL, listOf(skip, other), 1, mapOf(SKIP to 2)))
    }

    @Test fun accountsAreAlphabeticalAndFound() {
        for (l in listOf(APPS.values.toList(), IMPORTS.keys.toList(), SOON)) assertEquals(l.sortedWith(String.CASE_INSENSITIVE_ORDER), l)
        assertEquals("a bank is ready or coming soon, never both", emptyList<String>(), SOON.filter { s -> APPS.values.any { s.startsWith(it) } })
        assertTrue(finds(SID, "siddhartha bank ")); assertTrue(finds("NIC Asia Bank", "asia")); assertTrue(finds(GIME, "")); assertFalse(finds(NABIL, "nmb"))
    }

    @Test fun accountsAlreadyInUseAreLinked() {
        val l = Ledger(); l.add(parseScreen(SID, sidStatement, today) { null }!!)
        assertEquals(listOf(SID), inUse(l.rows.values, emptyMap()))
        assertEquals(listOf(ESEWA, GIME, NABIL, SANIMA), inUse(emptyList(), mapOf("bal.$GIME" to "", "read.$SANIMA" to "", "upto.$ESEWA" to "", "vault.has" to NABIL, "keep.$SID" to "")))
        assertEquals(emptyList<String>(), inUse(emptyList(), mapOf("vault.has" to "")))
    }

    @Test fun textIsReadableInLightAndDark() {
        fun apart(a: Color, b: Color) = listOf(a.luminance(), b.luminance()).sorted().let { (lo, hi) -> (hi + 0.05f) / (lo + 0.05f) }
        try { for (day in listOf(false, true)) {
            light = day
            listOf("ink" to (Ink to Bg), "small" to (Ink3 to Bg), "small on a card" to (Ink3 to Card), "small in a sheet" to (Ink3 to Track), "link" to (Acc to Card), "link on the page" to (Acc to Bg), "red" to (Bad to Card), "income" to (GreenT to Card),
                "chosen" to (OnPill to Pill), "button" to (OnPri to Pri), "tea" to CATS.getValue("Tea").let { it.fg to it.bg }, "income icon" to Good, "to sort" to Warn, "risk" to (OnBad to Bad), *Gold.map { "on the gold" to (OnBrand to it.second) }.toTypedArray()).forEach { (n, c) -> assertTrue("$n, light $day: ${apart(c.first, c.second)}", apart(c.first, c.second) >= 4.5f) }
        } } finally { light = false }
    }
}
