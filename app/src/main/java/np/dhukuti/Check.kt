package np.dhukuti

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val DM = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

/** A chosen file. [rows] are its payments and whether each is new. [gap] names the days missing before it. */
class Picked(val name: String, val stmt: Statement? = null, val problem: String? = null, val rows: List<Pair<Txn, Boolean>> = emptyList(), val gap: String? = null) { val fresh = rows.count { it.second } }

/** Tries the files on a copy of the ledger, oldest first, so a payment in two of them is new only once. */
fun check(files: List<Triple<String, Statement?, String>>, trial: Ledger, upto: (String) -> LocalDateTime?): List<Picked> {
    val reach = mutableMapOf<String, LocalDateTime>()
    val good = files.filter { it.second != null }.sortedBy { it.second!!.from }.map { (name, s, _) ->
        val had = reach[s!!.acct] ?: upto(s.acct)
        val gap = had?.takeIf { s.from.atStartOfDay() > it }?.let { span(it.toLocalDate(), s.from.minusDays(1)) + if (it.toLocalDate() == s.from.minusDays(1)) " is missing" else " are missing" }
        reach[s.acct] = maxOf(had ?: s.until, s.until)
        Triple(name, s, gap) to trial.addEach(s.page)
    }
    // Looked up at the end, once transfers between all the files have been matched.
    return good.map { (f, ids) -> Picked(f.first, f.second, rows = ids.map { (id, new) -> trial.rows.getValue(id) to new }, gap = f.third) } +
        files.filter { it.second == null }.map { Picked(it.first, problem = it.third) }
}

internal fun span(a: LocalDate, b: LocalDate) = if (a == b) a.format(DM) else if (a.month == b.month && a.year == b.year) "${a.dayOfMonth} to ${b.format(DM)}" else "${a.format(DM)} to ${b.format(DM)}"
