@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package np.dhukuti

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.value
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_OK
import platform.zlib.uLongVar
import platform.zlib.uncompress
import kotlin.math.abs

// Apple's own PDF reader puts the columns of a statement out of order, so the text is read here, in the order the bank wrote it, as on Android.
// shortcut: only what the banks' files use. Newer PDFs that pack their objects together, and text inside forms, are not read; add them when a bank needs it.

private const val MAX_TEXT = 64 * 1024 * 1024

/** An operator or a keyword. */
private class Op(val s: String)
private class Ref(val n: Int)
private class Stream(val about: Map<*, *>, val data: ByteArray)

/** Splits a PDF, or a part of one, into values: numbers, names that keep their slash, texts as bytes, lists, maps and operators. */
private class Tokens(val b: ByteArray, var p: Int = 0) {
    private var depth = 0
    private fun at(i: Int) = if (i < b.size) (b[i].toInt() and 0xFF).toChar() else '\u0000'
    private fun word(): String { val s = p++; while (p < b.size && at(p) > ' ' && at(p) !in "()<>[]{}/%") p++; return String(b, s, p - s, Charsets.ISO_8859_1) }

    /** Null at the end. */
    fun next(): Any? {
        while (p < b.size && (at(p) <= ' ' || at(p) == '%')) if (at(p) == '%') while (p < b.size && at(p) != '\n' && at(p) != '\r') p++ else p++
        if (p >= b.size) return null
        return when (at(p)) {
            '(' -> text()
            '[' -> { p++; until("]") }
            '<' -> if (at(p + 1) == '<') { p += 2; until(">>").chunked(2).associate { (k, v) -> k to v } } else hex()
            '>' -> { p += if (at(p + 1) == '>') 2 else 1; Op(">>") }
            ']', ')', '{', '}' -> Op(at(p++).toString())
            '/' -> word()
            else -> word().let { w -> w.toDoubleOrNull() ?: Op(w) }
        }
    }

    private fun until(end: String): List<Any?> {
        require(++depth < 50) { "too deep" }
        val l = mutableListOf<Any?>()
        while (true) {
            val v = next() ?: error("cut short")
            if (v is Op && v.s == end) break
            if (v is Op && v.s == "R") { l.removeLast(); l += Ref((l.removeLast() as Double).toInt()) } else l += v
        }
        depth--; return l
    }

    private fun hex(): ByteArray {
        val s = p + 1; while (at(p) != '>') { require(p < b.size) { "cut short" }; p++ }
        val h = String(b, s, p++ - s, Charsets.ISO_8859_1).filter { it > ' ' }
        return h.chunked(2) { it.toString().padEnd(2, '0').toInt(16).toByte() }.toByteArray()
    }

    private fun text(): ByteArray {
        val out = mutableListOf<Byte>(); var open = 1; p++
        while (true) {
            require(p < b.size) { "cut short" }
            var c = at(p++)
            if (c == '(') open++
            if (c == ')' && --open == 0) return out.toByteArray()
            if (c == '\\') {
                c = at(p++)
                if (c in '0'..'7') { var n = c - '0'; repeat(2) { if (at(p) in '0'..'7') n = n * 8 + (at(p++) - '0') }; c = n.toChar() }
                else if (c == '\r' || c == '\n') { if (c == '\r' && at(p) == '\n') p++; continue }   // a long text goes on in the next line
                else c = when (c) { 'n' -> '\n'; 'r' -> '\r'; 't' -> '\t'; 'b' -> '\b'; 'f' -> '\u000C'; else -> c }
            }
            out += c.code.toByte()
        }
    }

    /** What lies between "stream" and "endstream". */
    fun data(about: Map<*, *>): ByteArray {
        if (at(p) == '\r') p++
        if (at(p) == '\n') p++
        fun ends(i: Int) = "endstream".indices.all { at(i + it) == "endstream"[it] }
        val said = (about["/Length"] as? Double)?.toInt()?.let { p + it }?.takeIf { e -> e in p..b.size && (0..2).any { ends(e + it) } }
        val s = p; val e = said ?: (p until b.size).first(::ends)
        p = e; return b.copyOfRange(s, e)
    }
}

private fun inflate(b: ByteArray): ByteArray {
    var room = maxOf(b.size * 8, 4096)
    while (room <= MAX_TEXT) {
        val out = ByteArray(room)
        val (r, n) = memScoped {
            val len = alloc<uLongVar>().apply { value = room.toULong() }
            out.usePinned { o -> b.usePinned { i -> uncompress(o.addressOf(0).reinterpret(), len.ptr, i.addressOf(0).reinterpret(), b.size.toULong()) } } to len.value.toInt()
        }
        if (r == Z_OK) return out.copyOf(n)
        require(r == Z_BUF_ERROR) { "damaged" }
        room *= 2
    }
    error("too large")
}

/** Where a place on the page ends up: x and y become a*x + c*y + e and b*x + d*y + f. */
private class Move(val a: Double = 1.0, val b: Double = 0.0, val c: Double = 0.0, val d: Double = 1.0, val e: Double = 0.0, val f: Double = 0.0) {
    constructor(l: List<Any?>) : this(l[0] as Double, l[1] as Double, l[2] as Double, l[3] as Double, l[4] as Double, l[5] as Double)
    /** This move, then [m]. */
    operator fun plus(m: Move) = Move(a * m.a + b * m.c, a * m.b + b * m.d, c * m.a + d * m.c, c * m.b + d * m.d, e * m.a + f * m.c + m.e, e * m.b + f * m.d + m.f)
}

/** A text and its distance from the left and from the top of the page as it is seen. */
private class Bit(val s: String, val right: Double, val down: Double)

/** Turns a font's codes into letters: by its own table, or as one plain letter a byte when it has none. */
private class Font(table: ByteArray?) {
    private val map = mutableMapOf<Int, String>(); private var wide = 1
    private fun code(b: Any?) = (b as ByteArray).fold(0) { n, x -> n * 256 + (x.toInt() and 0xFF) }
    private fun letters(b: Any?) = (b as ByteArray).toList().chunked(2) { (h, l) -> ((h.toInt() and 0xFF) * 256 + (l.toInt() and 0xFF)).toChar() }.joinToString("")
    init {
        if (table != null) {
            val t = Tokens(table); val l = mutableListOf<Any?>()
            while (true) {
                val v = t.next() ?: break
                if (v !is Op) { l += v; continue }
                when (v.s) {
                    "endcodespacerange" -> wide = (l.last() as ByteArray).size
                    "endbfchar" -> l.chunked(2).forEach { (from, to) -> map[code(from)] = letters(to) }
                    "endbfrange" -> l.chunked(3).forEach { (from, to, first) ->
                        val s = (first as? ByteArray)?.let(::letters)
                        require(code(to) - code(from) < 65536) { "damaged" }
                        for (c in code(from)..code(to)) { val i = c - code(from); map[c] = s?.let { it.dropLast(1) + (it.last() + i) } ?: letters((first as List<*>)[i]) }
                    }
                }
                l.clear()
            }
        }
    }
    fun read(b: ByteArray) = if (map.isEmpty()) String(b, Charsets.ISO_8859_1) else b.toList().chunked(wide) { map[code(it.toByteArray())].orEmpty() }.joinToString("")
}

private class Pdf(file: ByteArray) {
    private val objects = mutableMapOf<Int, Any?>(); private var locked = false
    init {
        val t = Tokens(file); var last = 0.0; var before = 0.0; var now = -1
        while (true) {
            val v = t.next() ?: break
            if (v is Double) { before = last; last = v }
            if (v is Op) when (v.s) {
                "obj" -> { now = before.toInt(); objects[now] = t.next() }
                "stream" -> (objects[now] as? Map<*, *>)?.let { objects[now] = Stream(it, t.data(it)); if ("/Encrypt" in it) locked = true }
                "trailer" -> if ("/Encrypt" in t.next() as Map<*, *>) locked = true
            }
        }
        if (locked) throw Unusable("Locked. Download it without a password")
    }
    private fun get(v: Any?): Any? = if (v is Ref) objects[v.n] else v
    private fun map(v: Any?) = get(v) as? Map<*, *> ?: emptyMap<Any?, Any?>()
    private fun bytes(v: Any?): ByteArray {
        val s = get(v) as Stream; val f = get(s.about["/Filter"]).let { if (it is List<*>) it else listOfNotNull(it) }
        return if (f.isEmpty()) s.data else { require(f == listOf<Any?>("/FlateDecode")) { "packed in an unknown way" }; inflate(s.data) }
    }

    val pages: List<List<Bit>> = buildList {
        val seen = mutableSetOf<Any?>()
        fun walk(ref: Any?, above: Map<Any?, Any?>) {
            val o = above + map(ref)   // a page takes what it doesn't say itself from the group it is in
            if (!seen.add((ref as? Ref)?.n)) return
            if (map(ref)["/Type"] == "/Pages") (get(o["/Kids"]) as List<*>).forEach { walk(it, o) } else add(page(o))
        }
        walk(objects.values.last { it is Map<*, *> && it["/Type"] == "/Catalog" }.let { (it as Map<*, *>)["/Pages"] }, emptyMap())
    }

    private fun page(o: Map<Any?, Any?>): List<Bit> {
        val turn = ((get(o["/Rotate"]) as? Double ?: 0.0).toInt() + 360) % 360
        val fonts = map(map(o["/Resources"])["/Font"]).mapValues { (_, f) -> Font(map(f)["/ToUnicode"]?.let(::bytes)) }
        val parts = get(o["/Contents"]).let { if (it is List<*>) it else listOfNotNull(o["/Contents"]) }
        val t = Tokens(parts.fold(ByteArray(0)) { all, x -> all + bytes(x) + '\n'.code.toByte() })
        val out = mutableListOf<Bit>(); val args = mutableListOf<Any?>(); val kept = mutableListOf<Move>()
        var place = Move(); var line = Move(); var font: Font? = null
        fun show(v: Any?) {
            val f = font ?: return
            val s = (v as? List<*> ?: listOf(v)).joinToString("") { if (it is ByteArray) f.read(it) else if ((it as Double) < -200) " " else "" }
            val at = line + place
            out += when (turn) { 90 -> Bit(s, at.f, at.e); 180 -> Bit(s, -at.e, at.f); 270 -> Bit(s, -at.f, -at.e); else -> Bit(s, at.e, -at.f) }
        }
        while (true) {
            val v = t.next() ?: break
            if (v !is Op) { args += v; continue }
            when (v.s) {
                "q" -> kept += place
                "Q" -> kept.removeLastOrNull()?.let { place = it }
                "cm" -> place = Move(args) + place
                "BT" -> line = Move()
                "Tm" -> line = Move(args)
                "Td", "TD" -> line = Move(e = args[0] as Double, f = args[1] as Double) + line
                "Tf" -> font = fonts[args[0]]
                "Tj", "TJ", "'", "\"" -> show(args.last())
            }
            args.clear()
        }
        return out
    }
}

/** Reads any statement Dhukuti knows. Null when the file is something else. */
fun statement(b: ByteArray): Statement? {
    if (b.size < 5 || String(b, 0, 5, Charsets.ISO_8859_1) != "%PDF-") return esewaFile(b)
    return try {
        val pages = Pdf(b).pages
        bankFile(b, pages.map(::text), pages.map { text(rows(it)) })
    } catch (x: Unusable) { throw x } catch (x: Exception) { null }   // damaged
}

/** As Android's reader does, no space where the bank steps back to the left on the same row: that is how a value is told from the label it comes before. */
private fun text(l: List<Bit>) = l.foldIndexed(StringBuilder()) { i, s, x -> if (i > 0 && !(x.right < l[i - 1].right && abs(x.down - l[i - 1].down) < 5)) s.append(' '); s.append(x.s) }.toString()

/** From top to bottom, and each row from left to right. Texts of one row are not always at exactly the same height. */
private fun rows(l: List<Bit>): List<Bit> {
    val rows = mutableListOf<MutableList<Bit>>()
    for (x in l.sortedBy { it.down }) if (rows.isNotEmpty() && x.down - rows.last()[0].down < 5) rows.last() += x else rows += mutableListOf(x)
    return rows.flatMap { r -> r.sortedBy { it.right } }
}
