package np.dhukuti

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime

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
