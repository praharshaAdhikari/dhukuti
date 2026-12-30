package np.dhukuti

import java.time.LocalDate

/** The approved mock's sample figures, kept in memory only. */
fun demo(): Ledger? {
    val now = LocalDate.now(); var id = 0L
    fun t(ago: Long, name: String, cat: String?, rs: Double, acct: String, h: Int, m: Int, friend: String = "") =
        Txn(++id, acct, now.minusDays(ago), h * 60 + m, name, name, Math.round(rs * 100), if (cat in COMING_IN) 1 else -1, cat = cat, friend = friend, locked = true)
    return Ledger(listOf(
        t(0, "New Sample Trading", null, 350.0, SID, 13, 25), t(0, "Shree Sample Pasal", null, 190.0, SID, 11, 35),
        t(1, "Sample Masu Pasal", "Meat", 370.0, SID, 20, 21), t(1, "Corner Cafe", "Snacks", 70.0, SID, 20, 15), t(1, "Chiya Sample", "Tea", 130.0, SID, 19, 15),
        t(2, "Maya", "Lent", 2000.0, ESEWA, 21, 56, "Maya"), t(2, "Chiya Sample", "Tea", 90.0, SID, 17, 40),
        t(3, "Corner shop", "Incense", 250.0, ESEWA, 18, 5), t(3, "Lunch place", "Meals", 420.0, SID, 13, 10), t(3, "Momo House", "Snacks", 600.0, SID, 14, 5).copy(shares = mapOf("Hari" to 15000L, "Gita" to 20000L)), t(4, "Bike workshop", "Servicing", 1800.0, NABIL, 11, 20),
        t(5, "Tea and samosa", "Snacks", 230.0, ESEWA, 16, 0), t(6, "Petrol pump", "Petrol", 950.0, SID, 9, 15), t(6, "Freelance work", "Income", 12000.0, NABIL, 10, 0),
        t(8, "Sita", "Lent", 1000.0, ESEWA, 10, 0, "Sita"), t(9, "Ramesh", "Borrowed", 1500.0, ESEWA, 10, 0, "Ramesh"),
        t(9, "Khaja Ghar", "Meals", 1650.0, SID, 12, 0), t(10, "Workshop", "Servicing", 1000.0, SID, 12, 0), t(17, "Client", "Income", 15000.0, NABIL, 12, 0), t(18, "Shop", "Groceries", 6100.0, SID, 12, 0),
        // Older months and last year, for picking dates.
        t(41, "Shop", "Groceries", 5200.0, SID, 12, 0), t(47, "Client", "Income", 15000.0, NABIL, 12, 0), t(75, "Workshop", "Servicing", 2400.0, SID, 12, 0), t(130, "Petrol pump", "Petrol", 1900.0, SID, 9, 15),
        t(215, "Shop", "Groceries", 7300.0, SID, 12, 0), t(390, "Khaja Ghar", "Meals", 1250.0, SID, 12, 0), t(420, "Petrol pump", "Petrol", 900.0, SID, 9, 15)))
}

/** Lets a screenshot script open any screen: am start --es screen trends */
fun demoScreen(i: android.content.Intent): String? = i.getStringExtra("screen")?.let {
    if (it != "syncdone") return@let it
    Sync.outcomes.putAll(mapOf(ESEWA to Outcome("2 new payments", true, 2), SID to Outcome("3 new payments", true, 3), NABIL to Outcome("Nothing new", true), GIME to Outcome("Sign-in timed out. Tap to try again", false)))
    "sync"
}
