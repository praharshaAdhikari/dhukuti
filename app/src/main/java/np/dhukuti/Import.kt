package np.dhukuti

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Accounts whose files can be read, and what kind of file each one gives. */
val IMPORTS = mapOf(ESEWA to "Excel file", SID to "PDF file", NABIL to "PDF file", GIME to "PDF file", SANIMA to "PDF file")
private const val MAX_FILE = 8 * 1024 * 1024

/** A chosen file. [rows] are its payments and whether each is new. [gap] names the days missing before it. */
class Picked(val name: String, val stmt: Statement? = null, val problem: String? = null, val rows: List<Pair<Txn, Boolean>> = emptyList(), val gap: String? = null) { val fresh = rows.count { it.second } }

/** The files being imported, kept while the screens turn or redraw. */
object Import {
    var files by mutableStateOf<List<Picked>>(emptyList()); private set
    var added by mutableStateOf<List<Long>>(emptyList()); private set
    /** Files another app sent, waiting to be opened. */
    var shared by mutableStateOf<List<Uri>>(emptyList())
    val good get() = files.filter { it.stmt != null }

    suspend fun open(c: Context, uris: List<Uri>) {
        val read = withContext(Dispatchers.IO) {
            uris.map { u ->
                val name = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null } }.getOrNull() ?: "File"
                val bytes = runCatching { load(c, u) }.getOrNull()
                try { name to bytes?.let { statement(c, it) } to if (bytes == null) "Dhukuti couldn't open this file" else "Not a statement Dhukuti can read" } catch (x: Unusable) { name to null to x.message!! }
            }
        }
        files = check(read.map { (f, why) -> Triple(f.first, f.second, why) }, Store.ledger.copy()) { Store.upto(it) }
    }

    fun save() { added = Store.import(good.map { it.stmt!! }) }

    /** Null when the file is larger than any statement, so choosing a video by mistake does not fill the memory. */
    private fun load(c: Context, u: Uri): ByteArray? = c.contentResolver.openInputStream(u)?.use { s ->
        val b = ByteArray(MAX_FILE); var n = 0
        while (n < b.size) { val r = s.read(b, n, b.size - n); if (r < 0) return b.copyOf(n); n += r }
        null
    }
}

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

private fun span(a: LocalDate, b: LocalDate) = if (a == b) a.format(DM) else if (a.month == b.month && a.year == b.year) "${a.dayOfMonth} to ${b.format(DM)}" else "${a.format(DM)} to ${b.format(DM)}"
private fun payments(n: Int) = if (n == 1) "1 payment" else "$n payments"
internal fun reached(acct: String) = Store.upto(acct)?.minusSeconds(1)?.toLocalDate()

/** The account whose statement is oldest, once it is a week old. */
fun late(today: LocalDate) = IMPORTS.keys.mapNotNull { a -> reached(a)?.let { a to ChronoUnit.DAYS.between(it, today) } }.filter { it.second >= 7 }.maxByOrNull { it.second }

@Composable private fun Apps(today: LocalDate, first: Boolean, guide: (String) -> Unit) = ListCard {
    IMPORTS.forEach { (a, kind) ->
        val at = reached(a); val late = !first && at != null && ChronoUnit.DAYS.between(at, today) >= 7
        val sub = if (first) kind else if (at == null) "Nothing imported yet" else "Up to ${at.format(DM)}" + if (late) ", ${ChronoUnit.DAYS.between(at, today)} days behind" else ""
        Item({ if (late) Mark(false) else Disc(Plain.first) { Text(a.take(1), style = Title) } }, a, sub, onClick = { guide(a) }) { Ic(R.drawable.chevron_right) }
    }
}

@Composable private fun Mark(ok: Boolean) { val c = if (ok) Good.first to Good.second else CATS.getValue(UNSORTED).let { it.bg to it.fg }; Disc(c.first) { Ic(if (ok) R.drawable.check else R.drawable.warning, c.second, 20.dp) } }

@Composable private fun Count(label: String, n: Int, sub: String) = Box24 { Text(label, style = Lab); Text("$n", style = num(48, 56)); Text(sub, style = Sub) }

@Composable fun ImportFirst(today: LocalDate, choose: () -> Unit, guide: (String) -> Unit, later: () -> Unit) = Screen("Set up Dhukuti") {
    Text("Dhukuti reads the statements you download from your payment apps.", style = Name.copy(color = Ink2))
    ListCard {
        listOf(Triple(R.drawable.upload_file, "You choose the files", "Dhukuti can't open or see your bank apps"), Triple(R.drawable.lock, "Stays on this phone", "Dhukuti has no internet access"))
            .forEach { (i, n, s) -> Item({ Disc(Info.first) { Ic(i, Info.second, 20.dp) } }, n, s) }
    }
    Split("How to get a statement", "")
    Apps(today, true, guide)
    Column { Btn("Choose files", onClick = choose); Btn("Not now", false, onClick = later) }
}

@Composable fun ImportAgain(today: LocalDate, back: () -> Unit, choose: () -> Unit, guide: (String) -> Unit) = Screen("Import statements", back = back) {
    Apps(today, false, guide)
    Text("Tap an account to see how to get its statement. You can also share a file to Dhukuti from another app.", Modifier.padding(horizontal = 4.dp), style = Sub)
    Btn("Choose files", onClick = choose)
}

@Composable fun GuideSheet(first: String, close: () -> Unit) = Bottom(close) {
    val c = LocalContext.current; var acct by remember { mutableStateOf(first) }
    Text("Get your $acct statement", style = Head)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { IMPORTS.keys.forEach { Chip(it, it == acct) { acct = it } } }
    Column {
        listOf("Open ${when (acct) { ESEWA -> "Statement"; GIME -> "View Statement"; else -> "Full Statement" }} in $acct", "Pick the last 7 days or more", if (acct == ESEWA) "Download it as an Excel file" else "Download it as a PDF", "Come back here and choose the file").forEachIndexed { i, s ->
            Item({ Disc(Plain.first) { Text("${i + 1}", style = Title) } }, s, null, 0.dp, 56.dp)
        }
    }
    Column {
        Btn("Open $acct") {
            openApp(c, acct)
        }
        Btn("Close", false, onClick = close)
    }
}

@Composable fun ImportCheck(back: () -> Unit, choose: () -> Unit, open: (Int) -> Unit, done: () -> Unit) = Screen("Check your files", back = back) {
    val all = Import.files; val good = Import.good; val n = good.sumOf { it.fresh }; val gap = good.any { it.gap != null }
    val days = good.flatMap { f -> f.rows.map { it.first.date } }
    Count("New payments", n, "From " + (if (good.size == all.size) "" else "${good.size} of ") + (if (all.size == 1) "1 file" else "${all.size} files") + if (days.isEmpty()) "" else ", " + span(days.min(), days.max()))
    ListCard {
        all.forEachIndexed { i, f ->
            val old = f.rows.size - f.fresh
            val sub = f.problem ?: f.gap ?: if (f.rows.isEmpty()) "No payments in this file" else if (f.fresh == 0) "Already saved" else if (f.rows.any { it.first.nameless }) "${f.fresh} new. No shop names in this file" else "${f.fresh} new" + if (old > 0) ", $old already saved" else ""
            Item({ Mark(f.problem == null && f.gap == null) }, f.stmt?.acct ?: f.name, sub, onClick = if (f.rows.isNotEmpty()) ({ open(i) }) else null) { if (f.rows.isNotEmpty()) Ic(R.drawable.chevron_right) }
        }
    }
    Text(when {
        gap -> "Payments from the missing days won't show until you add them. Download the statement again from the first missing day, or import this one and add the rest later."
        good.isEmpty() -> "Tap an account under Import statements to see how to get the right file."
        n == 0 -> "Everything in ${if (good.size == 1) "this file" else "these files"} is already saved."
        good.size < all.size -> "Files with a warning are left out."
        else -> "Nothing is saved until you import. Your files aren't changed."
    }, Modifier.padding(horizontal = 4.dp), style = if (gap) Lab else Sub)
    Column {
        if (good.isEmpty()) Btn("Choose other files", onClick = choose)
        else if (gap) { Btn("Choose another file", onClick = choose); Btn("Import ${payments(n)} anyway", false, onClick = done) }
        else { Btn(if (n == 0) "Done" else "Import ${payments(n)}", onClick = done); Btn("Choose other files", false, onClick = choose) }
    }
}

@Composable fun ImportRows(f: Picked, today: LocalDate, back: () -> Unit) = LongScreen("${f.stmt!!.acct}, ${payments(f.rows.size)}", back = back) {
    f.rows.sortedWith(compareByDescending<Pair<Txn, Boolean>> { it.first.date }.thenByDescending { it.first.minute }.thenByDescending { it.first.id }).groupBy { it.first.date }.forEach { (d, l) ->
        item { Split(dayName(d, today), "") }
        item { ListCard {
            l.forEach { (t, new) ->
                Box(Modifier.alpha(if (new) 1f else 0.55f)) {
                    Item({ CatIcon(t.cat ?: UNSORTED) }, title(t), (if (new) t.cat ?: UNSORTED else "Already saved") + if (t.minute >= 0) " · " + clock(t.minute) else "") {
                        Text(sign(t) + full(t.paisa), style = Amt.copy(color = if (sign(t) == "+") GreenT else Ink), maxLines = 1)
                    }
                }
            }
        } }
    }
}

@Composable fun ImportDone(home: () -> Unit, sort: (List<Long>) -> Unit) = Screen("Import finished", back = home) {
    val left = Store.ledger.unsorted().map { it.id }.filter { it in Import.added }; val n = Import.added.size
    Count("New payments", n, if (left.isEmpty()) "All sorted" else "${n - left.size} sorted, ${left.size} left to sort")
    ListCard { Import.good.forEach { f -> Item({ Mark(true) }, f.stmt!!.acct, if (f.fresh == 0) "Nothing new" else "${f.fresh} new payment" + if (f.fresh == 1) "" else "s") } }
    Column { if (left.isEmpty()) Btn("Done", onClick = home) else { Btn("Sort ${payments(left.size)}") { sort(left) }; Btn("Later", false, onClick = home) } }
}
