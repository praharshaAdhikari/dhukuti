package np.dhukuti

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Row layouts follow the real screens of Dec 2026. Every name, number and amount is made up. */
class LedgerTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val sidHistory = listOf("Back", "Payment History", "7 Days", "Fri, 25 Dec",
        "NEW SAMPLE TRADING CENTER\nNPR \n350.0\n2026-12-25 13:25:00 PM", "ESEWA\nNPR \n190.0\n2026-12-25 11:35:00 AM",
        "Thu, 24 Dec", "Sample Masu Pasal\nNPR \n370.0\n2026-12-24 20:21:00 PM", "CHIYA SAMPLE\nNPR \n130.0\n2026-12-24 19:15:00 PM")
    private val sidStatement = listOf("Full Statement", "Opening Balance\nNPR 45,259.50\nClosing Balance\nNPR 44,719.50", "Fri, 25 Dec",
        "Fund Trf to A/C PAYABLE IBFT (IN-10000001ABcd,Mob FUN MOB/SBLQR00110000001ABcd,Mobile Convergent,QR camera,NEW SAMPLE TRADING CENTER\nDr. NPR 350.00\nNPR 44,719.50\nRaise Dispute",
        "Fund Trf to NABIL BANK LTD (ESEW-Utility Payment, FUN MOB/SBLMOB01Utility Payment,9800000001,Shree Sample Pasal,200000002\nDr. NPR 190.00\nNPR 45,069.50\nRaise Dispute")
    private val nabilHistory = listOf("Payment History", "Fri, 25 Dec", "Load eSewa\nNPR \n50.0\n2026-12-25 16:47:00 PM\nSUCCESS")
    private val nabilStatement = listOf("Full Statement", "Opening Balance\nNPR 250.00\nClosing Balance\nNPR 200.00", "Fri, 25 Dec", "eSewa Load 9800000000, 300000003\nNPR 50.00\nNPR 200.00")
    private val esewa = listOf("NPR 12,000 spent on December", "Statement", "Search Statement", "FRI, DEC 25",
        "Money transferred from NABIL BANK LTD.", "50.00", "04:47 PM", "BALANCE", "163.40", "WED, DEC 23",
        "Bank transfer charges", "10.00", "09:56 PM", "BALANCE", "113.40", "Money transferred to GLOBAL IME BANK LTD.", "850.00", "09:56 PM", "BALANCE", "123.40",
        "Some shop", "5.00", "08:00 PM", "BALANCE", "973.40", "Older shop", "2.00", "07:00 PM", "BALANCE", "978.40")
    private val gime = listOf("Back", "View Statement", "Statement Download", "Accounts", "This Month", "All", "MOS::ECOMTOPUP", "-500.25", "09:56 PM | 23 Dec 2026", "349.75",
        "WD:1700000000000:GLBBNPKA", "+850.00", "09:56 PM | 23 Dec 2026", "850.00", "Registration Charge", "-350.00", "12:05 PM | 17 Dec 2026", "0.00", "All Filters")

    private val sanimaStatement = listOf("Back", "Full Statement", "7 Days", "15 Days", "1 Month", "Filter", "Opening Balance\nNPR 20,000.00\nClosing Balance\nNPR 21,250.00", "Fri, 25 Dec",
        "for rent,ABCDNPKA;100000001/20000000000001\nNPR 5,010.00\nNPR 21,250.00", "ESEWA,100000002,MOBILE/20000000000002\nNPR 740.00\nNPR 26,260.00",
        "Wed, 23 Dec", "ABCDNPKA-100000003:SAMPLE PERSON\nNPR 7,000.00\nNPR 27,000.00")

    private fun Ledger.read(acct: String, lines: List<String>) = add(parseScreen(acct, lines, today) { e -> rows.values.firstOrNull { it.balance == e.balance && it.paisa == e.paisa }?.date }!!)

    @Test fun samePaymentOnTwoScreensIsKeptOnceInEitherOrder() {
        for (order in listOf(listOf(sidHistory, sidStatement), listOf(sidStatement, sidHistory))) {
            val l = Ledger(); order.forEach { l.read(SID, it) }; order.forEach { assertEquals(0, l.read(SID, it)) }
            assertEquals(4, l.rows.size)
            val shop = l.rows.values.single { it.paisa == 19000L }
            assertEquals("Shree Sample Pasal", shop.name); assertEquals(11 * 60 + 35, shop.minute); assertEquals(4506950L, shop.balance)
            assertNull("a mixed shop is asked about", shop.cat)
            assertEquals("Meat", l.rows.values.single { it.paisa == 37000L }.cat); assertEquals("Tea", l.rows.values.single { it.paisa == 13000L }.cat)
            assertEquals(0, l.gaps(SID))
        }
    }

    @Test fun ownLoadBecomesOneTransfer() {
        val l = Ledger(); l.read(NABIL, nabilStatement)
        assertEquals("direction comes from the opening balance", -1, l.rows.values.single().dir); assertNull(l.rows.values.single().cat)
        l.read(ESEWA, esewa); l.read(NABIL, nabilHistory)
        assertEquals(1, l.visible().count { it.cat == "Transfer" }); assertEquals(2, l.rows.values.count { it.cat == "Transfer" })
    }

    @Test fun esewaRows() {
        val l = Ledger(); l.read(ESEWA, esewa)
        assertEquals(5, l.rows.size)
        assertEquals("Other", l.rows.values.single { it.paisa == 1000L }.cat)
        assertEquals(-1, l.rows.values.single { it.paisa == 500L }.dir)
        assertEquals("nothing earlier to compare with", 0, l.rows.values.single { it.paisa == 200L }.dir)
        val scrolled = listOf("Statement", "Older shop", "2.00", "07:00 PM", "BALANCE", "978.40", "Oldest shop", "3.00", "06:00 PM", "BALANCE", "980.40")
        assertEquals(1, l.read(ESEWA, scrolled))
        assertEquals(LocalDate.of(2026, 12, 23), l.rows.values.last().date); assertEquals(-1, l.rows.values.single { it.paisa == 200L }.dir)
        val jumped = parseScreen(ESEWA, listOf("Statement", "Far shop", "3.00", "06:00 PM", "BALANCE", "1.00"), today) { null }!!
        assertEquals(0, jumped.rows.size); assertEquals(1, jumped.undated)
    }

    @Test fun globalImeRowsAndCutOffRows() {
        val l = Ledger(); l.add(Page(listOf(Entry(GIME, LocalDate.of(2026, 12, 23), 21 * 60 + 56, "Ecom Top Up", "", 50025, -1))))
        l.read(ESEWA, esewa); assertEquals("the one saved before balances were read is not added again", 2, l.read(GIME, gime))
        val (a, b, c) = l.rows.values.filter { it.acct == GIME }
        assertEquals("Ecom Top Up", a.name); assertEquals(-50025L, a.signed); assertEquals(34975L, a.balance); assertEquals(21 * 60 + 56, a.minute)
        assertEquals(85000L, b.signed); assertEquals("loaded from eSewa, so not income", "Transfer", b.cat)
        assertEquals(LocalDate.of(2026, 12, 17), c.date); assertEquals("Other", c.cat)
        assertEquals(34975L, l.balance(GIME)); assertEquals(0, l.gaps(GIME)); assertEquals(0, l.read(GIME, gime))
        assertEquals("no amount", 0, parseScreen(GIME, listOf("View Statement", "12:05 PM | 17 Dec 2026", "0.00"), today) { null }!!.rows.size)
        assertEquals("no balance yet", 0, parseScreen(GIME, gime.take(9) + "All Filters", today) { null }!!.rows.size)
    }

    @Test fun otherScreensAreIgnored() {
        assertNull(parseScreen(SID, listOf("Send Money", "Amount", "350"), today) { null })
        assertNull(parseScreen(ESEWA, listOf("Home", "BALANCE", "163.40"), today) { null })
    }

    @Test fun failedPaymentIsNotCounted() =
        assertEquals(0, parseScreen(NABIL, listOf("Payment History", "Load eSewa\nNPR \n50.0\n2026-12-25 16:47:00 PM\nFAILED"), today) { null }!!.rows.size)

    @Test fun notificationThenStatementIsOnePayment() {
        val n = parseNotification("NABIL BANK LTD.", "Dear X,\nNPR 50.00 has been loaded from your bank.", today, 16 * 60 + 48)!!
        assertEquals(1, n.dir)
        val l = Ledger(); l.add(Page(listOf(n))); l.read(ESEWA, esewa)
        assertEquals(1, l.rows.values.count { it.paisa == 5000L })
        assertNull(parseNotification("eSewa", "Your OTP is 1234 for Rs. 50", today, 0))
        assertEquals(0, parseNotification("eSewa", "Win up to Rs. 500", today, 0)!!.dir)
    }

    @Test fun sortingFriendsAndRules() {
        val l = Ledger(); l.read(SID, sidStatement)
        val (a, b) = l.unsorted()
        l.sort(a.id, "Lent", "", "Maya", false); assertEquals(mapOf("Maya" to a.paisa), l.friends()); assertFalse(l.rows[a.id]!!.spend)
        l.sort(b.id, "Incense", "", "", true)
        l.add(Page(listOf(Entry(SID, today, 5, b.name, "", 100, -1)))); assertEquals("Incense", l.rows.values.last().cat)
    }

    @Test fun splitPaymentCountsOnlyYourShare() {
        val l = Ledger(); l.add(Page(listOf(Entry(SID, today, 5, "Momo House", "", 60000, -1))))
        val split = mapOf("Hari" to 15000L, "Gita" to 20000L); val id = l.rows.keys.single()
        l.sort(id, "Snacks", "", "", false, split)
        assertEquals(25000L, l.rows[id]!!.mine); assertEquals(split, l.friends()); assertTrue(l.rows[id]!!.spend)
        l.add(Page(listOf(Entry(NABIL, today, 9, "Hari", "", 15000, 1)))); l.sort(l.rows.keys.last(), "Got back", "", "Hari", false)
        assertEquals(0L, l.friends()["Hari"])
        assertEquals("reading the page again keeps the split", 0, l.add(Page(listOf(Entry(SID, today, 5, "Momo House", "", 60000, -1, 100))))); assertEquals(split, l.rows[id]!!.shares)
        assertThrows(IllegalArgumentException::class.java) { l.sort(id, "Snacks", "", "", false, mapOf("Hari" to 60001L)) }
        l.sort(id, "Lent", "", "Sita", false); assertEquals("changing it to a loan drops the split", 60000L, l.rows[id]!!.mine); assertEquals(60000L, l.friends()["Sita"]); assertNull(l.friends()["Gita"])
    }

    @Test fun balanceFollowsTheStatementThenLaterPayments() {
        val l = Ledger(); l.read(SID, sidStatement); assertEquals(4471950L, l.balance(SID))
        l.read(SID, sidHistory); assertEquals("times do not change it", 4471950L, l.balance(SID))
        l.add(Page(listOf(Entry(SID, today, 1000, "Shop", "", 5000, -1)))); assertEquals("paid after the statement", 4466950L, l.balance(SID))
        l.add(Page(listOf(Entry(SID, today, 600, "Early", "", 7000, -1)))); assertEquals("an earlier one is already in it", 4466950L, l.balance(SID))
        val e = Ledger(); e.read(ESEWA, esewa); assertEquals(16340L, e.balance(ESEWA))
        val n = Ledger(); n.read(NABIL, nabilStatement); assertEquals(20000L, n.balance(NABIL)); assertNull(n.balance(GIME))
    }

    @Test fun balanceWithoutTimesUsesTheChain() {
        fun b(id: Long, ago: Long, paisa: Long, dir: Int, bal: Long) = Txn(id, SID, today.minusDays(ago), -1, "x", "", paisa, dir, bal)
        assertEquals("newest row read last", 80L, Ledger(listOf(b(1, 0, 50, -1, 50), b(2, 0, 50, 1, 100), b(3, 0, 20, -1, 80))).balance(SID))
        assertEquals("newest row read first", 80L, Ledger(listOf(b(1, 0, 20, -1, 80), b(2, 0, 50, 1, 100), b(3, 0, 50, -1, 50))).balance(SID))
        assertEquals("a day that ends where it began", 100L, Ledger(listOf(b(1, 1, 20, -1, 100), b(2, 0, 50, -1, 50), b(3, 0, 50, 1, 100))).balance(SID))
    }

    @Test fun typedBalanceCountsOnlyLaterPayments() {
        val l = Ledger(); l.add(Page(listOf(Entry(GIME, today.minusDays(2), 1316, "Old", "", 50025, -1)))); val at = Typed(200000, today, 1110)
        assertNull(l.balance(GIME)); assertEquals("older payments are already in it", 200000L, l.balance(GIME, at))
        l.add(Page(listOf(Entry(GIME, today, 1100, "Before", "", 100, -1), Entry(GIME, today, 1200, "After", "", 30000, -1), Entry(GIME, today.plusDays(1), 5, "In", "", 1000, 1))))
        assertEquals(171000L, l.balance(GIME, at))
    }

    @Test fun globalImeHomeBalance() {
        val home = listOf("Hide amount", "Easy Balance", "Global Normal Savings (NPR)", "2,500.75", "View All Account", "Available Balance", "E-com Card Dollar (USD)", "0.00", "View Statement")
        assertEquals(250075L, homeBalance(GIME, home))
        assertNull("hidden", homeBalance(GIME, home.map { if (it == "2,500.75") "XXXX.XX" else it })); assertNull(homeBalance(NABIL, home))
        assertNull("the payment list names the account too", homeBalance(GIME, gime))
        assertNull(parseScreen(GIME, home, today) { null })
    }

    private fun loan(id: Long, ago: Long, cat: String, paisa: Long, minute: Int = 600, what: String = "") =
        Txn(id, NABIL, today.minusDays(ago), minute, "Gita", "", paisa, if (cat in COMING_IN) 1 else -1, cat = cat, friend = "Gita", what = what)
    private fun owed(vararg t: Txn) = Ledger(t.toList()).friends()["Gita"]

    @Test fun repaymentsNeverTurnADebtRound() {
        assertEquals("paid back, nothing borrowed", 0L, owed(loan(1, 1, "Paid back", 19000)))
        assertEquals("got back, nothing lent", 0L, owed(loan(1, 1, "Got back", 19000)))
        assertEquals(-30000L, owed(loan(1, 2, "Borrowed", 50000), loan(2, 1, "Paid back", 20000)))
        assertEquals("paid too much", 0L, owed(loan(1, 2, "Borrowed", 50000), loan(2, 1, "Paid back", 60000)))
        assertEquals("got too much", 0L, owed(loan(1, 2, "Lent", 50000), loan(2, 1, "Got back", 60000)))
        assertEquals("an old payback leaves a later loan alone", -50000L, owed(loan(1, 2, "Paid back", 19000), loan(2, 1, "Borrowed", 50000)))
        assertEquals("same day, by time", -50000L, owed(loan(1, 1, "Paid back", 19000, 600), loan(2, 1, "Borrowed", 50000, 700)))
        assertEquals("same day, no time", 0L, owed(loan(1, 1, "Paid back", 50000, -1), loan(2, 1, "Borrowed", 50000, 700)))
        assertEquals("paying back does not touch what they owe you", 50000L, owed(loan(1, 2, "Lent", 50000), loan(2, 1, "Paid back", 20000)))
    }

    @Test fun loanReasonOutlivesARepayment() {
        val lent = loan(1, 3, "Lent", 50000).copy(note = "Bike repair"); val back = loan(2, 1, "Got back", 20000)
        assertEquals("Bike repair", Ledger(listOf(lent, back)).reason("Gita", 30000)?.note)
        assertNull("nothing noted on the latest loan", Ledger(listOf(lent, loan(3, 0, "Lent", 100))).reason("Gita", 50100))
        assertNull("the other direction", Ledger(listOf(lent)).reason("Gita", -100))
        assertEquals("Rent", Ledger(listOf(lent, loan(4, 0, "Borrowed", 90000).copy(note = "Rent"))).reason("Gita", -40000)?.note)
        assertTrue(loan(5, 0, "Borrowed", 1).noteless); assertFalse(lent.noteless); assertFalse(back.noteless)
    }

    @Test fun editingALoanMovesItsBalance() {
        val hand = loan(1, 2, "Lent", 50000).copy(acct = CASH, name = "Gita"); val split = loan(3, 0, "Snacks", 60000).copy(friend = "", shares = mapOf("Gita" to 20000L))
        val l = Ledger(listOf(hand, loan(2, 1, "Got back", 10000), split, loan(4, 0, "Lent", 700).copy(friend = "Sita")))
        assertEquals(listOf(3L, 2L, 1L), l.history("Gita").map { it.id }); assertEquals(60000L, l.friends()["Gita"])
        l.edit(1, 30000, "Lent", "Rent", "Gita"); assertEquals(40000L, l.friends()["Gita"]); assertEquals("Rent", l.rows[1]!!.note)
        l.edit(1, 30000, "Borrowed", "", "Hari"); assertEquals(-30000L, l.friends()["Hari"]); assertEquals(20000L, l.friends()["Gita"])
        assertEquals("money in now", 1, l.rows[1]!!.dir); assertEquals("Hari", l.rows[1]!!.name)
        l.sort(1, IGNORED, "", "", false); assertTrue("removed", l.history("Hari").isEmpty()); assertNull(l.friends()["Hari"])
        assertThrows("a bank's amount stays", IllegalArgumentException::class.java) { l.edit(2, 5, "Got back", "", "Gita") }
    }

    /** Sanima's statement gives no time and no direction, and hides names among bank codes. */
    @Test fun readsSanimasStatement() {
        val rows = parseScreen(SANIMA, sanimaStatement, today) { null }!!.rows
        assertEquals(listOf(BANK_TRANSFER, ESEWA_PAYMENT, "Sample Person"), rows.map { it.name })
        assertEquals(listOf(25, 25, 23), rows.map { it.date.dayOfMonth }); assertTrue(rows.all { it.minute == -1 && it.dir == 0 })
        val l = Ledger(); assertEquals(3, l.read(SANIMA, sanimaStatement)); assertEquals(0, l.read(SANIMA, sanimaStatement))
        assertEquals("directions come from the balances", listOf(-501000L, -74000L, 700000L), l.rows.values.map { it.signed })
        assertEquals(2125000L, l.balance(SANIMA)); assertEquals(0, l.gaps(SANIMA))
        assertEquals("Interest", sanimaName("Interest/20000000000004"))
        assertNull("home", parseScreen(SANIMA, listOf("Good Afternoon,\nSAMPLE PERSON", "Statement", "Accounts", "Send Money"), today) { null })
        assertNull("a payment page", parseScreen(SANIMA, listOf("Send Money", "Amount", "Confirm"), today) { null })
    }

    @Test fun sanimaRowCutByTheEdgeIsReadLater() {
        val l = Ledger(); val cut = sanimaStatement.dropLast(1) + "ABCDNPKA-100000003:SAMPLE PERSON\nNPR 7,000.00"
        assertEquals(2, l.read(SANIMA, cut)); assertEquals(1, l.read(SANIMA, sanimaStatement)); assertEquals(3, l.rows.size)
    }

    @Test fun loadFromSanimaToESewaIsOneTransfer() {
        val l = Ledger(); l.read(SANIMA, sanimaStatement)
        l.read(ESEWA, listOf("Statement", "Search Statement", "FRI, DEC 25", "Money transferred from SANIMA BANK LTD.", "740.00", "04:47 PM", "BALANCE", "800.00"))
        assertEquals(2, l.rows.values.count { it.cat == "Transfer" }); assertEquals(3, l.visible().size)
    }

    @Test fun onlySpendingCanBeSplit() {
        for (c in listOf(null, "Snacks", "Other")) assertTrue(canSplit(-1, c))
        for (c in FRIEND + COMING_IN + "Transfer") assertFalse(c, canSplit(-1, c))
        assertFalse("money in", canSplit(1, null))
        val l = Ledger(listOf(Txn(1, ESEWA, today, 600, "Momo House", "Momo House", 60000, 0)))
        assertTrue("the screen did not say which way", canSplit(0, "Snacks")); l.sort(1, "Snacks", "", "", false, mapOf("Hari" to 15000L))
        assertEquals(45000L, l.rows.getValue(1).mine); assertEquals(mapOf("Hari" to 15000L), l.friends())
    }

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

    @Test fun payingAFriendForSnacksIsYourSpending() {
        val l = Ledger(listOf(loan(1, 2, "Borrowed", 50000), loan(2, 1, "Paid back", 25000)))
        assertFalse(l.rows[2]!!.spend); assertEquals(-25000L, l.friends()["Gita"])
        l.sort(2, "Paid back", "Momo", "Gita", false, what = "Snacks")
        assertTrue(l.rows[2]!!.spend); assertEquals("Snacks", l.rows[2]!!.kind); assertEquals(-50000L, l.friends()["Gita"])
        l.sort(2, "Tea", "", "", false, what = "Snacks"); assertEquals("Tea", l.rows[2]!!.kind); assertEquals("", l.rows[2]!!.what)
    }

    @Test fun missedRowsShowAsGaps() {
        val l = Ledger(); fun e(p: Long, b: Long) = Entry(SID, today, -1, "x", "", p, -1, b)
        l.add(Page(listOf(e(100, 900), e(100, 700)), listOf(1000))); assertEquals(1, l.gaps(SID))
        l.add(Page(listOf(e(100, 800)))); assertEquals(0, l.gaps(SID))
    }

    @Test fun amounts() {
        assertEquals("1,23,456.78", full(12345678)); assertEquals("1,23,457", whole(12345678)); assertEquals("350", whole(35000)); assertEquals("0.05", full(-5))
    }

    @Test fun trendsCompareWeeks() {
        fun p(id: Long, ago: Long, rs: Long, cat: String = "Tea") = Txn(id, SID, today.minusDays(ago), 600, "Shop", "Shop", rs * 100, -1, cat = cat)
        val l = listOf(p(1, 0, 50), p(2, 6, 30), p(3, 7, 40), p(4, 13, 5), p(5, 20, 900, "Lent"))
        assertEquals("loans left out, and nothing for the week before the first payment", listOf(null, 0L, 4500L, 8000L), weeks(l, today))
        assertEquals(listOf(null, null, null, null), weeks(emptyList(), today)); assertEquals("only today", listOf(null, null, null, 5000L), weeks(l.take(1), today))
        assertEquals("35 more than last week", against(8000, 4500)); assertEquals("35 less than last week", against(4500, 8000)); assertEquals("None last week", against(1, 0)); assertEquals("Same as last week", against(5, 5)); assertNull(against(5, null)); assertEquals("None the week before", against(1, 0, "the week before"))
    }

    @Test fun friendsChartHasRoomForAnyNumber() {
        assertEquals("settled friends are left out", listOf("B" to listOf(-900L), "A" to listOf(500L)), top(mapOf("A" to 500L, "B" to -900L, "C" to 0L)))
        val five = ('A'..'E').associate { "$it" to 100L }; assertEquals(five.keys.toList(), top(five).map { it.first })
        val l = top((1..40).associate { "F$it" to if (it % 2 == 0) it * 100L else it * -100L })
        assertEquals(listOf("F40", "F39", "F38", "F37", "36 more"), l.map { it.first }); assertEquals("both ways, apart", listOf(34200L, -32400L), l.last().second)
        assertTrue(top(emptyMap()).isEmpty())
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

    @Test fun equalSharesNeverPassTheTotal() {
        assertEquals(20000L, equally(60000, 2)); assertEquals(33333L, equally(100000, 2)); assertEquals(100000L, equally(100000, 0))
        for (total in 0L..50L) for (n in 1..7) { val mine = total - equally(total, n) * n; assertTrue(mine >= equally(total, n)) }
    }

    @Test fun accountsAreAlphabeticalAndFound() {
        for (l in listOf(APPS.values.toList(), IMPORTS.keys.toList(), SOON)) assertEquals(l.sortedWith(String.CASE_INSENSITIVE_ORDER), l)
        assertEquals("a bank is ready or coming soon, never both", emptyList<String>(), SOON.filter { s -> APPS.values.any { s.startsWith(it) } })
        assertTrue(finds(SID, "siddhartha bank ")); assertTrue(finds("NIC Asia Bank", "asia")); assertTrue(finds(GIME, "")); assertFalse(finds(NABIL, "nmb"))
    }

    @Test fun accountsAlreadyInUseAreLinked() {
        val l = Ledger(); l.read(SID, sidStatement)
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
