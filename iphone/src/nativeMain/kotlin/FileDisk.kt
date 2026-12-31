@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package np.dhukuti

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.posix.EOF
import platform.posix.ENOENT
import platform.posix.errno
import platform.posix.fclose
import platform.posix.fflush
import platform.posix.fileno
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fsync
import platform.posix.fwrite
import platform.posix.rename
import java.time.LocalDate

/** Null when there is no such file, or it's larger than [most]. */
internal fun readFile(path: String, most: Int = Int.MAX_VALUE): ByteArray? {
    val f = fopen(path, "rb") ?: return if (errno == ENOENT) null else error("can't open the file, error $errno")
    val parts = mutableListOf<ByteArray>(); var n = 0; val b = ByteArray(65536)
    try { while (n <= most) { val r = b.usePinned { fread(it.addressOf(0), 1u, b.size.toULong(), f) }.toInt(); if (r <= 0) break; parts += b.copyOf(r); n += r } } finally { fclose(f) }
    if (n > most) return null
    val all = ByteArray(n); var i = 0; for (p in parts) { p.copyInto(all, i); i += p.size }; return all
}

private const val FIRST = "dhukuti 1"; private const val LAST = "end"
private fun safe(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")
private fun line(vararg l: Any?) = l.joinToString("\t") { if (it == null) "\\0" else safe(it.toString()) }
private fun parts(s: String) = s.split("\t").map { x -> if (x == "\\0") null else Regex("""\\(.)""").replace(x) { when (it.groupValues[1]) { "t" -> "\t"; "n" -> "\n"; "r" -> "\r"; else -> it.groupValues[1] } } }

/**
 * Everything in one text file, a line for each payment, rule, opening balance and setting.
 * It's written beside the old one and then takes its place, so a phone that dies halfway still has the old one whole.
 * shortcut: every save writes it all again, about 2 MB after 10,000 payments; use a database if saving is ever felt.
 */
class FileDisk(private val path: String) : Disk {
    private val rows = linkedMapOf<Long, Txn>(); private var rules = emptyMap<String, String>(); private var openings = emptyMap<String, Set<Long>>(); private val kv = linkedMapOf<String, String>()

    /** A file that can't be read stops the app, so it's never replaced by an empty one. */
    override fun read(): Saved {
        val l = readFile(path)?.decodeToString(throwOnInvalidSequence = true)?.split("\n") ?: return Saved()
        check(l.first() == FIRST && l.last() == LAST) { "Dhukuti's saved data is damaged" }
        val learned = mutableMapOf<String, String>(); val opens = mutableMapOf<String, Set<Long>>()
        for (x in l.subList(1, l.size - 1).map(::parts)) when (x[0]) {
            "txn" -> Txn(x[1]!!.toLong(), x[2]!!, LocalDate.parse(x[3]!!), x[4]!!.toInt(), x[5]!!, x[6]!!, x[7]!!.toLong(), x[8]!!.toInt(), x[9]?.toLong(), x[10], x[11]!!, x[12]!!, x[13]!!.toLong(), x[14] == "true", x[15] == "true",
                x.drop(17).chunked(2).associate { (who, p) -> who!! to p!!.toLong() }, x[16]!!).let { rows[it.id] = it }
            "rule" -> learned[x[1]!!] = x[2]!!
            "opening" -> opens[x[1]!!] = x.drop(2).map { it!!.toLong() }.toSet()
            "kv" -> kv[x[1]!!] = x[2]!!
            else -> error("Dhukuti's saved data is from a newer version")
        }
        rules = learned; openings = opens
        return Saved(rows.values.toList(), rules, openings, kv.toMap())
    }

    override fun put(k: String, v: String?) { if (v == null) kv -= k else kv[k] = v; write() }

    override fun save(changed: List<Txn>, all: Ledger) { for (t in changed) rows[t.id] = t; rules = all.rules.toMap(); openings = all.openings.toMap(); write() }

    private fun write() {
        val b = buildList {
            add(FIRST)
            for (t in rows.values) add(line("txn", t.id, t.acct, t.date, t.minute, t.name, t.raw, t.paisa, t.dir, t.balance, t.cat, t.note, t.friend, t.pair, t.locked, t.notif, t.what, *t.shares.flatMap { (who, p) -> listOf(who, p) }.toTypedArray()))
            for ((s, c) in rules) add(line("rule", s, c))
            for ((a, l) in openings) add(line("opening", a, *l.toTypedArray()))
            for ((k, v) in kv) add(line("kv", k, v))
            add(LAST)
        }.joinToString("\n").encodeToByteArray()
        val new = "$path.new"; val f = fopen(new, "wb") ?: error("can't save, error $errno")
        val whole = b.usePinned { fwrite(it.addressOf(0), 1u, b.size.toULong(), f) } == b.size.toULong() && fflush(f) != EOF && fsync(fileno(f)) == 0
        check((fclose(f) == 0) && whole && rename(new, path) == 0) { "can't save, error $errno" }
    }
}
