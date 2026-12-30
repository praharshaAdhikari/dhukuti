package np.dhukuti

import java.time.LocalDate
import kotlin.math.abs

data class Txn(
    val id: Long, val acct: String, val date: LocalDate, val minute: Int, val name: String, val raw: String,
    val paisa: Long, val dir: Int, val balance: Long? = null, val cat: String? = null, val note: String = "",
    val friend: String = "", val pair: Long = 0, val locked: Boolean = false, val notif: Boolean = false,
    /** What each friend owes you out of this payment. */
    val shares: Map<String, Long> = emptyMap(),
    /** What a Paid back payment was for. Blank means money you had borrowed. */
    val what: String = "",
) {
    /** The category it counts under: snacks a friend bought for you are still your snacks. */
    val kind get() = if (cat == "Paid back" && what.isNotBlank()) what else cat
    /** Your own part: the whole amount unless it was split. */
    val mine get() = paisa - shares.values.sum()
    val signed get() = paisa * dir
    val noteless get() = cat in LOAN && note.isBlank()
    val spend get() = dir == -1 && kind !in FRIEND && kind != "Transfer" && kind != IGNORED
    val key get() = shopKey(name)
    /** The statement didn't say who was paid, so nothing can be learned from the name. */
    val nameless get() = name == BANK_TRANSFER || name == ESEWA_PAYMENT
}

/** A balance typed in, or read from an app's home page, true at that moment. */
data class Typed(val paisa: Long, val date: LocalDate, val minute: Int)

const val BANK_TRANSFER = "Bank transfer"; const val ESEWA_PAYMENT = "eSewa payment"
val FRIEND = listOf("Lent", "Got back", "Borrowed", "Paid back")
val LOAN = listOf("Lent", "Borrowed")
/** Offers and mistaken entries. Kept, so the same notification is not added again, but never shown or counted. */
const val IGNORED = "Not a payment"
val COMING_IN = listOf("Income", "Got back", "Borrowed")
/** Only money you spend can be shared out. A [dir] of 0 is a payment whose screen did not say. */
fun canSplit(dir: Int, cat: String?) = dir <= 0 && cat !in FRIEND && cat !in COMING_IN && cat != "Transfer"

/** Each friend's share when a payment is split equally with [friends] of them. Yours is what is left, so it takes the odd paisa. */
fun equally(total: Long, friends: Int) = total / (friends + 1)
fun shopKey(s: String) = s.lowercase().filter(Char::isLetterOrDigit)

private val WORDS = listOf(
    "Meat" to "masu|meat|chicken|mutton|buff", "Tea" to "chiya|tea|coffee", "Petrol" to "petrol|petroleum|fuel|oil",
    "Servicing" to "workshop|servicing|motors|automobiles?", "Other" to "charges?|fee",
).map { (c, w) -> c to Regex("(?i)\\b($w)\\b") }

/** All payments, with the same payment seen on several screens kept once. Holds no Android code so it can be tested. */
class Ledger(rows: Collection<Txn> = emptyList(), val rules: MutableMap<String, String> = mutableMapOf(), val openings: MutableMap<String, Set<Long>> = mutableMapOf()) {
    val rows = rows.associateByTo(LinkedHashMap()) { it.id }
    private var next = (rows.maxOfOrNull { it.id } ?: 0) + 1

    fun nextId() = next++

    /** Returns how many payments were new. */
    fun add(page: Page): Int = addEach(page).count { it.second }

    /** The id each payment is kept under, and whether it was new. */
    fun addEach(page: Page): List<Pair<Long, Boolean>> {
        val done = page.rows.map { e ->
            val t = find(e); val id = t?.id ?: nextId()
            rows[id] = if (t != null) join(t, e) else Txn(id, e.acct, e.date, e.minute, e.name, e.raw, e.paisa, e.dir, e.balance, notif = e.notif)
            id to (t == null)
        }
        page.rows.firstOrNull()?.let { if (page.extra.isNotEmpty()) openings[it.acct] = openings[it.acct].orEmpty() + page.extra }
        settle()
        return done
    }

    /** A separate copy, to show what an import would add before anything is saved. */
    fun copy() = Ledger(rows.values, rules.toMutableMap(), openings.toMutableMap())

    private fun find(e: Entry): Txn? {
        val same = rows.values.filter { it.acct == e.acct && it.date == e.date && it.paisa == e.paisa && (it.dir == e.dir || it.dir == 0 || e.dir == 0) }
        // The same amount can lead to the same balance twice in a day, after money came in between. The time tells those apart.
        if (e.balance != null) same.firstOrNull { it.balance == e.balance && (it.minute < 0 || e.minute < 0 || it.minute == e.minute) }?.let { return it }
        val open = same.filter { it.balance == null || e.balance == null }
        // shortcut: two payments of the same amount in the same minute count as one until the statement's balances split them.
        // Add a per-screen count if that ever happens.
        open.firstOrNull { it.minute >= 0 && it.minute == e.minute }?.let { return it }
        if (e.notif || open.any { it.notif }) open.firstOrNull { (e.notif || it.notif) && it.minute >= 0 && e.minute >= 0 && abs(it.minute - e.minute) <= 5 }?.let { return it }
        // The statement has the balance but no time; the payment history has the time but no balance.
        val halves = open.filter { (it.minute < 0) != (e.minute < 0) && (it.balance == null) != (e.balance == null) }
        return halves.firstOrNull { shopKey(it.name) == shopKey(e.name) } ?: halves.firstOrNull()
    }

    private fun join(t: Txn, e: Entry): Txn {
        val better = e.balance != null && (t.balance == null || t.nameless)
        return t.copy(
            minute = if (t.minute < 0 || t.notif && better) e.minute.takeIf { it >= 0 } ?: t.minute else t.minute,
            name = if (better) e.name else t.name, raw = if (better) e.raw else t.raw,
            dir = if (t.dir == 0) e.dir else t.dir, balance = t.balance ?: e.balance, notif = t.notif && e.notif,
        )
    }

    private fun balances(acct: String) = rows.values.filter { it.acct == acct }.mapNotNullTo(HashSet()) { it.balance }.apply { addAll(openings[acct].orEmpty()) }

    /** Works out missing directions from balances, links transfers between your own accounts, and fills in sure categories. */
    fun settle() {
        for (acct in rows.values.filter { it.dir == 0 && it.balance != null }.map { it.acct }.toSet()) {
            val b = balances(acct)
            for (t in rows.values.filter { it.acct == acct && it.dir == 0 && it.balance != null }) {
                val out = t.balance!! + t.paisa in b; val inn = t.balance - t.paisa in b
                if (out != inn) rows[t.id] = t.copy(dir = if (out) -1 else 1)
            }
        }
        val free = rows.values.filter { it.pair == 0L && !it.locked && (it.cat == null || it.cat == "Transfer") }
        val used = HashSet<Long>()
        for (o in free.filter { it.dir == -1 }) {
            val i = free.firstOrNull { it.id !in used && it.dir == 1 && it.acct != o.acct && it.paisa == o.paisa && it.date == o.date && near(it, o) && own(o, it) } ?: continue
            used += i.id
            rows[o.id] = o.copy(cat = "Transfer", pair = i.id); rows[i.id] = i.copy(cat = "Transfer", pair = o.id)
        }
        for (t in rows.values.filter { it.cat == null && it.dir == -1 }) guess(t)?.let { rows[t.id] = t.copy(cat = it) }
    }

    private fun near(a: Txn, b: Txn) = a.minute < 0 || b.minute < 0 || abs(a.minute - b.minute) <= 10

    /** eSewa always names the bank on its side. A payment to a shop's eSewa has no matching line there, so it stays a payment. */
    private fun own(o: Txn, i: Txn): Boolean = when {
        i.acct == ESEWA -> i.raw.contains(o.acct, true)
        o.acct == ESEWA -> o.raw.contains(i.acct, true)
        else -> o.raw.contains(i.acct, true) && !o.raw.contains("ESEW", true)
    }

    private fun guess(t: Txn) = rules[t.key] ?: WORDS.firstOrNull { it.second.containsMatchIn(t.name) }?.first

    fun usual(t: Txn): String? = if (t.nameless) null else rows.values.filter { it.id != t.id && it.key == t.key && it.cat != null && (it.dir == t.dir) }.maxByOrNull { it.id }?.cat

    fun sort(id: Long, cat: String, note: String, friend: String, remember: Boolean, shares: Map<String, Long> = emptyMap(), what: String = "") {
        val t = rows[id] ?: return
        require(shares.values.all { it > 0 } && shares.values.sum() <= t.paisa) { "shares do not fit the payment" }
        rows[t.pair]?.let { if (cat != "Transfer") rows[it.id] = it.copy(cat = null, pair = 0) }
        val dir = if (t.dir != 0 || cat == "Transfer") t.dir else if (cat in COMING_IN) 1 else -1
        rows[id] = t.copy(cat = cat, note = note, friend = friend, dir = dir, pair = if (cat == "Transfer") t.pair else 0, locked = true, what = if (cat == "Paid back") what else "")
            .let { if (it.spend) it.copy(shares = shares) else it.copy(shares = emptyMap()) }
        if (remember && !t.nameless) rules[t.key] = cat else rules.remove(t.key)
        settle()
    }

    /** Changes a loan or repayment added by hand. Amounts read from a bank are never changed: balances depend on them. */
    fun edit(id: Long, paisa: Long, cat: String, note: String, friend: String, what: String = "") {
        val t = rows[id] ?: return
        require(t.acct == CASH && paisa > 0 && cat in FRIEND) { "only loans added by hand can be edited" }
        rows[id] = t.copy(paisa = paisa, cat = cat, dir = if (cat in COMING_IN) 1 else -1, note = note, friend = friend, name = if (t.name == t.friend) friend else t.name, what = if (cat == "Paid back") what else "")
    }

    /** Everything between you and one friend, newest first. */
    fun history(friend: String) = visible().filter { it.cat in FRIEND && it.friend == friend || friend in it.shares }

    /** One line per transfer: the receiving half stays hidden behind the sending half. */
    fun visible() = rows.values.filterNot { it.pair != 0L && it.dir == 1 || it.cat == IGNORED }.sortedWith(compareByDescending<Txn> { it.date }.thenByDescending { it.minute }.thenByDescending { it.id })

    fun unsorted() = visible().filter { it.cat == null }

    /** The newest balance a statement showed, or the typed one, with every later payment added or taken off. Null when neither exists. */
    fun balance(acct: String, typed: Typed? = null): Long? {
        val mine = rows.values.filter { it.acct == acct && it.cat != IGNORED }
        val last = newest(rows.values.filter { it.acct == acct && it.balance != null })
        if (last == null) return typed?.let { s -> s.paisa + mine.filter { it.date > s.date || it.date == s.date && it.minute > s.minute }.sumOf { it.signed } }
        return last.balance!! + mine.filter { it.balance == null && (it.date > last.date || it.date == last.date && it.minute > last.minute) }.sumOf { it.signed }
    }

    /** Statement rows have no time, so the day's last row is the one whose balance no other row started from. */
    private fun newest(all: List<Txn>): Txn? {
        val day = all.filter { it.date == all.maxOf { t -> t.date } }.ifEmpty { return null }
        val starts = day.filter { it.dir != 0 }.mapTo(mutableListOf()) { it.balance!! - it.signed }
        // A balance reached twice in a day is used up once for each row that started from it, oldest first.
        val ends = day.sortedWith(compareBy<Txn> { it.minute }.thenByDescending { it.id }).filterNot { starts.remove(it.balance) }
        // No end means the day finished where it began.
        return ends.lastOrNull() ?: newest(all - day.toSet()) ?: day.maxWith(compareBy<Txn> { it.minute }.thenByDescending { it.id })
    }

    /** Payments a statement skipped over: a row whose earlier balance was never seen. The oldest row always has one. */
    fun gaps(acct: String): Int {
        val b = balances(acct)
        val open = rows.values.count { it.acct == acct && it.balance != null && it.dir != 0 && it.balance - it.signed !in b }
        return maxOf(0, open - if (openings[acct].isNullOrEmpty()) 1 else 0)
    }

    /** The latest loan behind a friend's balance, if you noted what it was for. A later repayment does not hide it. */
    fun reason(friend: String, balance: Long): Txn? {
        val cat = if (balance > 0) "Lent" else "Borrowed"
        return visible().firstOrNull { it.cat == cat && it.friend == friend || balance > 0 && friend in it.shares }?.takeIf { it.cat == cat && it.note.isNotBlank() }
    }

    /**
     * Above zero: they owe you. Below zero: you owe them. Only Lent, shares and Borrowed can open a debt;
     * Got back and Paid back close one that is already there and never turn it round.
     */
    fun friends(): Map<String, Long> {
        val all = rows.values.flatMap { t -> if (t.cat in FRIEND && t.friend.isNotBlank()) listOf(Triple(t.friend, t, t.paisa)) else t.shares.map { (n, p) -> Triple(n, t, p) } }
        return all.groupBy { it.first }.mapValues { (_, l) ->
            // Statements give no time. On such a day a debt is taken to come before its repayment.
            val untimed = l.filter { it.second.minute < 0 }.mapTo(HashSet()) { it.second.date }
            fun closes(t: Txn) = t.cat == "Got back" || t.cat == "Paid back"
            l.sortedWith(compareBy({ it.second.date }, { if (it.second.date in untimed) 0 else it.second.minute }, { closes(it.second) })).fold(0L) { b, (_, t, p) ->
                when (t.cat) {
                    "Borrowed" -> b - p
                    "Got back" -> if (b > 0) maxOf(0, b - p) else b
                    "Paid back" -> if (b < 0 && t.what.isBlank()) minOf(0, b + p) else b
                    else -> b + p
                }
            }
        }
    }
}

private fun group(n: Long): String {
    val s = n.toString(); if (s.length <= 3) return s
    return s.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
}
fun full(p: Long) = group(abs(p) / 100) + "." + (abs(p) % 100).toString().padStart(2, '0')
fun whole(p: Long) = group((abs(p) + 50) / 100)
fun plain(p: Long) = if (p % 100 == 0L) whole(p) else full(p)

/** The friends a chart has room for, largest first: what each owes, or below 0 what you owe. Past [room], the last place adds up everyone else, the two ways apart. */
fun top(f: Map<String, Long>, room: Int = 5): List<Pair<String, List<Long>>> {
    val l = f.filterValues { it != 0L }.toList().sortedByDescending { abs(it.second) }
    if (l.size <= room) return l.map { (n, p) -> n to listOf(p) }
    val rest = l.drop(room - 1).map { it.second }
    return l.take(room - 1).map { (n, p) -> n to listOf(p) } + ("${rest.size} more" to listOf(rest.filter { it > 0 }.sum(), rest.filter { it < 0 }.sum()).filter { it != 0L })
}

/** Spending in each 7 days up to [today], oldest first. Null for a week before the first payment, which says nothing about how much is usual. */
fun weeks(all: List<Txn>, today: LocalDate, n: Int = 4): List<Long?> {
    val first = all.minOfOrNull { it.date }
    return (n - 1 downTo 0).map { w -> val end = today.minusDays(7L * w)
        if (first == null || end < first) null else all.filter { it.spend && it.date > end.minusDays(7) && it.date <= end }.sumOf { it.mine } }
}

/** A week's amount against the week before, called [then], or null when there was none to compare with. */
fun against(now: Long, last: Long?, then: String = "last week") = if (last == null) null else if (now == last) "Same as $then" else if (last == 0L) "None $then" else whole(now - last) + (if (now > last) " more" else " less") + " than $then"
