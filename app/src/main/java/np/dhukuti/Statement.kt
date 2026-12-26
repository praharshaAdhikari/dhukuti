package np.dhukuti

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** One statement file. It holds every payment from the start of [from] up to [until], which is when it was made or when its last day ended. */
class Statement(val acct: String, val page: Page, val from: LocalDate, val until: LocalDateTime)

/** A file Dhukuti knows but should not import, with what to tell the user. */
class Unusable(message: String) : Exception(message)

private val JAVA_DATE = Regex("""\w{3} (\w{3}) (\d{1,2}) [\d:]+ \S+ (\d{4})""")

/**
 * eSewa's Excel statement. Null when the file is anything else. One row it cannot make sense of fails the whole file,
 * because an import that quietly drops a payment is worse than none.
 */
fun esewaFile(bytes: ByteArray): Statement? = try { esewaRows(xls(bytes)) } catch (x: Unusable) { throw x } catch (x: Exception) { null }

private fun esewaRows(rows: List<Map<Int, String>>): Statement? {
    val head = rows.indexOfFirst { "Reference Code" in it.values && "Balance (NPR)" in it.values }
    if (head < 0) return null
    val col = rows[head].entries.associate { (c, name) -> name to c }
    fun about(label: String) = rows.take(head).firstNotNullOf { r -> r.entries.firstOrNull { it.value == label }?.let { r[it.key + 1] } }
    fun day(label: String) = JAVA_DATE.matchEntire(about(label))!!.destructured.let { (m, d, y) -> LocalDate.of(y.toInt(), month(m)!!, d.toInt()) }
    fun time(s: String) = LocalDateTime.parse(s.take(19).replace(' ', 'T'))
    if (about("Channel") != "ALL" || about("Dr/Cr") != "ALL") throw Unusable("Some payments are filtered out. Download it with no filters")
    val list = rows.drop(head + 1).takeWhile { !it[col.getValue("Reference Code")].isNullOrBlank() }.mapNotNull { r ->
        fun cell(name: String) = r.getValue(col.getValue(name)).trim()
        if (cell("Status") != "COMPLETE") return@mapNotNull null   // pending and cancelled payments moved no money
        val at = time(cell("Date Time")); val raw = cell("Description")
        val out = paisa(cell("Dr."))!!; val inn = paisa(cell("Cr."))!!
        require((out == 0L) != (inn == 0L)) { "one side must be empty" }
        val name = tidy(raw.replace(Regex("(?i)^(money transferred (from|to)|fund transferred (from|to)|paid for) "), ""))
        Entry(ESEWA, at.toLocalDate(), at.hour * 60 + at.minute, name, raw, out + inn, if (out > 0) -1 else 1, paisa(cell("Balance (NPR)"))!!)
    }
    // The file is newest first. Oldest first gives payments of the same minute the right order.
    return Statement(ESEWA, Page(list.reversed()), day("From Date"), minOf(day("To Date").plusDays(1).atStartOfDay(), time(about("Generated On"))))
}

private const val SUM = """-?[\d,]+\.\d{2}"""
private const val DATE = """(\d{4}-\d{2}-\d{2}|\d{2}-\d{2}-\d{4})"""
/** Day, then a midnight time or a second day, description, out, in, balance. The opening and closing lines have one day only, so they don't match.
 * Two banks number their rows, and the number comes straight after the balance: 45,259.503 is row 3. */
private val ROW = Regex("""(\d{4}-\d{2}-\d{2}) (?:00:00:00|\d{4}-\d{2}-\d{2}) (.+?) ($SUM|-) ($SUM|-) ($SUM)(?=\d{0,5}(?: |$))""")
/** Sanima gives one day only, so its opening and closing lines are left out by name. */
private val SANIMA_ROW = Regex("""(\d{4}-\d{2}-\d{2}) (?!(?:Opening|Closing) Balance - - )(.+?) ($SUM|-) ($SUM|-) ($SUM)(?=\d{0,5}(?: |$))""")
private val MADE = Regex("""\(D:(\d{4})(\d\d)(\d\d)(\d\d)(\d\d)(\d\d)(?:Z|([+-]\d\d)'?(\d\d))""")

/**
 * A bank's PDF statement, from the text of its [pages]. Its heading is read from [sorted], as some banks write a value before its label. Null when it is anything else. Every amount must lead from the opening
 * balance to the closing one, or the whole file is refused.
 * shortcut: Siddhartha, Global IME and Sanima don't print their name as text, so their files are known by their wording and columns.
 * Another bank with the very same layout would be taken for them; compare the pictures if that happens.
 */
fun bankFile(bytes: ByteArray, pages: List<String>, sorted: List<String> = pages): Statement? {
    fun flat(l: List<String>) = l.joinToString(" ").replace(Regex("""\s+"""), " ")
    val text = flat(pages); val head = flat(sorted)
    val acct = when {
        "your nearest Nabil branch" in text -> NABIL
        "TXN Date Value Date Description Remarks Withdraw Deposit Balance" in text -> GIME
        "A/C Type" in text && "unless we/the bank receive notice in writing" in text -> SID
        "Account Holder's" in text && "Currency Code : NPR" in text && "Transaction Date Description Withdraw Deposit Balance" in text -> SANIMA
        else -> return null
    }
    fun find(label: String, value: String) = Regex("\\b$label ?:? ?$value").find(head)?.groupValues?.get(1)
    fun day(label: String) = find("$label(?: Date)?", DATE)?.let { d -> runCatching { LocalDate.parse(if (d[2] == '-') d.split("-").reversed().joinToString("-") else d) }.getOrNull() }
    fun sum(s: String) = s.replace(",", "").toBigDecimal().movePointRight(2).toLong()
    val from = day("From") ?: return null; val to = day("To") ?: return null
    val open = find("Opening Balance", "($SUM)")?.let(::sum) ?: return null; val close = find("Closing Balance", "($SUM)")?.let(::sum) ?: return null
    val broken = Unusable("Dhukuti can't read every payment in this file")
    val list = (if (acct == SANIMA) SANIMA_ROW else ROW).findAll(text).map { m ->
        val (d, about, out, inn, bal) = m.destructured
        if ((out == "-") == (inn == "-")) throw broken
        Entry(acct, LocalDate.parse(d), -1, payee(acct, about), about, sum(if (out == "-") inn else out), if (out == "-") 1 else -1, sum(bal))
    }.toList()
    fun adds(l: List<Entry>) = l.fold(open as Long?) { b, e -> e.balance.takeIf { b != null && b + e.paisa * e.dir == it } } == close
    // Global IME and Sanima list the newest first.
    val rows = if (adds(list)) list else list.reversed().takeIf(::adds) ?: throw broken
    if (rows.any { it.date < from || it.date > to }) throw broken
    // Without the moment it was made, the last day may still have had payments to come.
    return Statement(acct, Page(rows, listOf(open)), from, minOf(to.plusDays(1).atStartOfDay(), made(bytes) ?: to.atStartOfDay()))
}

/** When a PDF was made, in Nepal's time. */
private fun made(b: ByteArray): LocalDateTime? = MADE.find(String(b, Charsets.ISO_8859_1))?.destructured?.let { (y, mo, d, h, mi, s, zh, zm) ->
    runCatching { OffsetDateTime.parse("$y-$mo-${d}T$h:$mi:$s" + if (zh.isEmpty()) "Z" else "$zh:$zm").withOffsetSameInstant(ZoneOffset.ofHoursMinutes(5, 45)).toLocalDateTime() }.getOrNull()
}

/** Siddhartha's file cuts each description off before the shop's name. */
private fun payee(acct: String, raw: String) = when {
    acct == GIME -> gimeName(raw.removeSuffix(" 00"))
    acct == SANIMA -> sanimaName(raw)
    acct == SID && "(ESEW" in raw -> ESEWA_PAYMENT
    acct == SID && "PAYABLE IBFT" in raw -> BANK_TRANSFER
    acct == SID -> Regex("""Fund Trf (?:to|frm) (.+?) -""").find(raw)?.let { tidy(it.groupValues[1]) } ?: party(raw)
    else -> party(raw)
}

/**
 * The first sheet of an old binary Excel file, which Android cannot read itself: each row as column number to text.
 * shortcut: text cells only, and files up to about 7 MB. eSewa writes every cell as text; add number cells when a bank needs them.
 */
internal fun xls(b: ByteArray): List<Map<Int, String>> {
    val d = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    require(d.getInt(0) == 0xE011CFD0.toInt()) { "not an old Excel file" }
    // The file is a small file system: a table says which block follows which.
    val size = 1 shl d.getShort(30).toInt(); fun at(block: Int) = (block + 1) * size
    val next = (0 until 109).map { d.getInt(76 + 4 * it) }.filter { it >= 0 }.flatMap { t -> (0 until size / 4).map { d.getInt(at(t) + 4 * it) } }
    fun file(start: Int): ByteArray {
        val out = ByteArrayOutputStream(); var s = start; var n = 0
        while (s >= 0) { require(n++ < next.size) { "blocks go in a circle" }; out.write(b, at(s), minOf(size, b.size - at(s))); s = next[s] }
        return out.toByteArray()
    }
    val dir = ByteBuffer.wrap(file(d.getInt(48))).order(ByteOrder.LITTLE_ENDIAN)
    val entry = (0 until dir.capacity() step 128).first { e -> String(dir.array(), e, 18, Charsets.UTF_16LE) == "Workbook\u0000" }
    require(dir.getInt(entry + 120) >= d.getInt(56)) { "too small to be a statement" }
    val w = ByteBuffer.wrap(file(dir.getInt(entry + 116))).order(ByteOrder.LITTLE_ENDIAN)

    val table = mutableListOf<ByteArray>(); var last = 0; var ends = 0; var p = 0
    val texts by lazy { Texts(table).all() }
    val rows = sortedMapOf<Int, MutableMap<Int, String>>()
    while (ends < 2) {   // the workbook's own part ends first, then the first sheet
        val kind = w.getShort(p).toInt() and 0xFFFF; val len = w.getShort(p + 2).toInt() and 0xFFFF; val body = p + 4
        if (kind == 0xFC || kind == 0x3C && last == 0xFC) table += w.array().copyOfRange(body, body + len)
        if (kind == 0xFD) rows.getOrPut(w.getShort(body).toInt() and 0xFFFF) { sortedMapOf() }[w.getShort(body + 2).toInt()] = texts[w.getInt(body + 6)]
        if (kind == 0x0A) ends++
        if (kind != 0x3C) last = kind
        p = body + len
    }
    return rows.values.toList()
}

/** Excel keeps every text once, in a table cut into parts of 8 KB. A text cut in two repeats its width flag at the start of the next part. */
private class Texts(val parts: List<ByteArray>) {
    private var part = 0; private var i = 0
    private fun byte(): Int { while (i >= parts[part].size) { part++; i = 0 }; return parts[part][i++].toInt() and 0xFF }
    private fun short() = byte() or (byte() shl 8)
    private fun int() = short() or (short() shl 16)
    fun all(): List<String> { int(); val n = int(); return buildList { repeat(n) { add(text()) } } }
    private fun text(): String {
        val n = short(); var flags = byte()
        val styles = if (flags and 8 != 0) short() else 0; val extra = if (flags and 4 != 0) int() else 0
        val s = StringBuilder()
        repeat(n) {
            if (i >= parts[part].size) { part++; i = 0; flags = byte() }
            s.append((if (flags and 1 != 0) short() else byte()).toChar())
        }
        repeat(styles * 4 + extra) { byte() }
        return s.toString()
    }
}
