package np.dhukuti

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

const val ESEWA = "eSewa"; const val SID = "Siddhartha"; const val NABIL = "Nabil"; const val GIME = "Global IME"; const val CASH = "Cash"
val APPS = mapOf(
    "com.f1soft.esewa" to ESEWA, "com.f1soft.banksmart.siddhartha" to SID,
    "com.f1soft.nabilmbank" to NABIL, "com.swifttechnology.globalsmart" to GIME,
)

/** One payment as a screen or notification shows it. [dir]: -1 out, 1 in, 0 when the screen does not say. */
data class Entry(
    val acct: String, val date: LocalDate, val minute: Int, val name: String, val raw: String,
    val paisa: Long, val dir: Int, val balance: Long? = null, val notif: Boolean = false,
)

/** [extra] holds balances that belong to no row (the opening balance). [undated] counts rows whose day heading was off screen. */
class Page(val rows: List<Entry>, val extra: List<Long> = emptyList(), val undated: Int = 0)

private val MONEY = Regex("""-?[\d,]+(\.\d{1,2})?""")
private val TIME = Regex("""(\d{1,2}):(\d{2}) ([AP]M)""")
private val DAY = Regex("""(?:MON|TUE|WED|THU|FRI|SAT|SUN), (?:(\d{1,2}) ([A-Z]{3})|([A-Z]{3}) (\d{1,2}))""", RegexOption.IGNORE_CASE)
private val STAMP = Regex("""(\d{4}-\d{2}-\d{2}) (\d{1,2}):(\d{2}):\d{2} [AP]M""")
private val GDAY = Regex("""([A-Z][a-z]{2}), (\d{4}) [A-Z][a-z]+day""")

fun paisa(s: String): Long? = s.replace(",", "").trim().toBigDecimalOrNull()?.abs()?.movePointRight(2)?.toLong()
private fun month(s: String) = (1..12).firstOrNull { java.time.Month.of(it).getDisplayName(TextStyle.SHORT, Locale.US).take(3).equals(s, true) }
private fun date(y: Int, m: Int?, d: Int) = m?.let { runCatching { LocalDate.of(y, it, d) }.getOrNull() }

/** The bank headings carry no year, so take the latest one that is not in the future. */
private fun heading(s: String, today: LocalDate): LocalDate? {
    val g = DAY.matchEntire(s.trim())?.groupValues ?: return null
    val d = (g[1] + g[4]).toInt(); val m = month(g[2] + g[3])
    return date(today.year, m, d)?.let { if (it.isAfter(today)) date(today.year - 1, m, d) else it }
}

private fun minute(s: String): Int? = TIME.matchEntire(s.trim())?.destructured?.let { (h, m, ap) ->
    (h.toInt() % 12 + if (ap == "PM") 12 else 0) * 60 + m.toInt()
}

fun tidy(s: String): String {
    val t = s.replace(Regex("""##\d+"""), "").replace(Regex("""\s+"""), " ").trim(' ', ',', '(')
    if (t != t.uppercase()) return t
    return t.split(" ").joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
        .replace("Esewa", "eSewa").replace("Ime ", "IME ").replace("Qr", "QR")
}

/** Bank descriptions end with the other party, sometimes followed by a reference number. */
private fun party(raw: String): String {
    val parts = raw.split(",").map { it.trim() }.filter { p -> p.any(Char::isLetter) }
    val last = parts.lastOrNull() ?: raw
    return tidy(last.replace(Regex("""\b\d{6,}\b"""), "")).ifBlank { tidy(raw) }
}

/**
 * Reads one screen. [lines] are the visible texts in order. Returns null for any screen that is not a known history page.
 * [known] gives the day of a row seen earlier, for rows whose day heading has scrolled away.
 */
fun parseScreen(acct: String, lines: List<String>, today: LocalDate, known: (Entry) -> LocalDate?): Page? {
    val has = { s: String -> lines.any { it.trim() == s } }
    return when {
        (acct == SID || acct == NABIL) && has("Payment History") -> Page(lines.mapNotNull { history(acct, it) })
        (acct == SID || acct == NABIL) && has("Full Statement") -> statement(acct, lines, today, known)
        acct == ESEWA && has("Statement") -> esewa(lines, today, known)
        acct == GIME && has("All Transactions") -> gime(lines, known)
        else -> null
    }
}

/** Global IME shows its balance only on its home page. Null on other pages, for the dollar card, and while amounts are hidden. */
fun homeBalance(acct: String, lines: List<String>): Long? {
    if (acct != GIME) return null
    val i = lines.indexOfFirst { it.trim().endsWith("(NPR)") }
    if (i < 0 || lines.drop(i + 2).take(2).none { it.trim() == "Available Balance" }) return null
    return lines[i + 1].trim().takeIf(Regex("""[\d,]+\.\d{2}""")::matches)?.let(::paisa)
}

private fun history(acct: String, s: String): Entry? {
    val l = s.split("\n").map { it.trim() }
    if (l.size < 4 || !l[1].startsWith("NPR")) return null
    val t = STAMP.matchEntire(l[3])?.groupValues ?: return null
    if (l.size > 4 && !l[4].equals("SUCCESS", true)) return null   // a failed payment moved no money
    // These apps print a 24-hour time and add AM or PM to it.
    val h = t[2].toInt().let { if (it < 12 && l[3].endsWith("PM")) it + 12 else it }
    return Entry(acct, LocalDate.parse(t[1]), h * 60 + t[3].toInt(), tidy(l[0]), l[0], paisa(l[2]) ?: return null, -1)
}

private class Dated(val known: (Entry) -> LocalDate?) {
    val rows = mutableListOf<Entry>(); private val top = mutableListOf<Entry>(); private var day: LocalDate? = null; var undated = 0
    fun heading(d: LocalDate) { flush(); day = d }
    fun add(e: Entry) { day?.let { rows += e.copy(date = it) } ?: run { top += e } }
    /** Rows above the first heading share one day; one row seen before is enough to date them all. */
    fun flush() { if (top.isNotEmpty()) { val d = top.firstNotNullOfOrNull(known); if (d != null) rows += top.map { it.copy(date = d) } else undated += top.size; top.clear() } }
}

private fun statement(acct: String, lines: List<String>, today: LocalDate, known: (Entry) -> LocalDate?): Page {
    val out = Dated(known); val extra = mutableListOf<Long>()
    for (s in lines) {
        heading(s, today)?.let { out.heading(it); null } ?: Unit
        val l = s.split("\n").map { it.trim() }
        if (l[0] == "Opening Balance" && l.size > 1) { paisa(l[1].removePrefix("NPR"))?.let(extra::add); continue }
        val m = l.getOrNull(1)?.let { Regex("""(?:(Dr|Cr)\. )?NPR ([\d,.]+)""").matchEntire(it) } ?: continue
        val bal = l.getOrNull(2)?.removePrefix("NPR ")?.let(::paisa) ?: continue
        val dir = when (m.groupValues[1]) { "Dr" -> -1; "Cr" -> 1; else -> 0 }
        out.add(Entry(acct, LocalDate.MIN, -1, party(l[0]), l[0], paisa(m.groupValues[2]) ?: continue, dir, bal))
    }
    out.flush()
    return Page(out.rows, extra, out.undated)
}

private fun esewa(lines: List<String>, today: LocalDate, known: (Entry) -> LocalDate?): Page {
    val out = Dated(known); var i = 0
    while (i < lines.size) {
        val d = heading(lines[i], today)
        val time = lines.getOrNull(i + 2)?.let(::minute)
        if (d != null) out.heading(d)
        else if (time != null && lines.getOrNull(i + 3) == "BALANCE" && MONEY.matches(lines[i + 1]) && lines.getOrNull(i + 4)?.let(MONEY::matches) == true) {
            val raw = lines[i]
            val dir = when { Regex("(?i)(transferred|received|loaded) from").containsMatchIn(raw) -> 1; Regex("(?i)transferred to|charges?\\b").containsMatchIn(raw) -> -1; else -> 0 }
            out.add(Entry(ESEWA, LocalDate.MIN, time, tidy(raw.replace(Regex("(?i)^money transferred (from|to) "), "")), raw, paisa(lines[i + 1])!!, dir, paisa(lines[i + 4])))
            i += 5; continue
        }
        i++
    }
    out.flush()
    return Page(out.rows, undated = out.undated)
}

private fun gime(lines: List<String>, known: (Entry) -> LocalDate?): Page {
    val out = Dated(known); val names = mutableListOf<String>(); var amt: String? = null; var time: Int? = null
    fun reset() { names.clear(); amt = null; time = null }
    lines.forEachIndexed { i, raw ->
        val s = raw.trim(); val g = GDAY.matchEntire(s)
        when {
            g != null -> { lines.getOrNull(i - 1)?.trim()?.toIntOrNull()?.let { d -> date(g.groupValues[2].toInt(), month(g.groupValues[1]), d) }?.let(out::heading); reset() }
            s.toIntOrNull() in 1..31 && lines.getOrNull(i + 1)?.let { GDAY.matches(it.trim()) } == true -> {}
            // A row cut by the screen edge has no name, so its leftovers are dropped.
            Regex("""[+-]?[\d,]+\.\d{2}""").matches(s) -> if (names.isNotEmpty()) amt = s
            minute(s) != null -> if (names.isNotEmpty()) time = minute(s)
            else -> { if (amt != null || time != null) reset(); names += s }
        }
        val a = amt; val t = time
        if (a != null && t != null) {
            // The screen's own labels can sit above a cut-off first row; the last two texts are the type and the party.
            val n = names.takeLast(2); val name = if (n.last().contains("##") && n.first().startsWith("Ecom")) n.first() else n.last()
            out.add(Entry(GIME, LocalDate.MIN, t, tidy(name), n.joinToString(", "), paisa(a.trimStart('+'))!!, if (a.startsWith("-")) -1 else 1))
            reset()
        }
    }
    out.flush()
    return Page(out.rows, undated = out.undated)
}

/** Null when the text is not about a payment. dir 0 means it names an amount but not which way it went. */
fun parseNotification(title: String, text: String, date: LocalDate, minute: Int): Entry? {
    val all = "$title $text"
    if (Regex("(?i)\\b(otp|verification code|one.time)\\b").containsMatchIn(all)) return null
    val amt = Regex("""(?i)(?:\brs\.?|\bnpr\.?|\bnrs\.?)\s*([\d,]+(?:\.\d{1,2})?)""").find(text)?.groupValues?.get(1)?.let(::paisa) ?: return null
    val offer = Regex("(?i)\\b(offer|win|up ?to|discount|voucher|chance)\\b").containsMatchIn(all)
    val inn = Regex("(?i)\\b(received|credited|loaded|deposited|transferred from)\\b").containsMatchIn(text)
    val out = Regex("(?i)\\b(paid|sent|debited|withdrawn|transferred to|payment (of|to|for))\\b").containsMatchIn(text)
    val dir = if (offer || inn == out) 0 else if (inn) 1 else -1
    return Entry(ESEWA, date, minute, tidy(title), "$title\n$text", amt, dir, notif = true)
}
