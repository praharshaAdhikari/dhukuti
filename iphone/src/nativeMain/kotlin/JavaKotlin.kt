package np.dhukuti

import java.util.Locale
import kotlinx.datetime.isoDayNumber
import kotlin.math.abs
import kotlin.math.floor

// What Kotlin offers on Android only, under the same names, so the shared files need no changes.

internal val kotlinx.datetime.DayOfWeek.value get() = isoDayNumber

internal enum class Charsets { ISO_8859_1, UTF_16LE }
internal fun String(b: ByteArray, c: Charsets) = String(b, 0, b.size, c)
internal fun String(b: ByteArray, from: Int, n: Int, c: Charsets): String {
    fun at(i: Int) = b[from + i].toInt() and 0xFF
    return when (c) { Charsets.ISO_8859_1 -> CharArray(n) { at(it).toChar() }; Charsets.UTF_16LE -> CharArray(n / 2) { (at(2 * it) or (at(2 * it + 1) shl 8)).toChar() } }.concatToString()
}

/** An amount of money. Digits past the wanted decimals are cut off, as Java does; one too large to count is no amount. */
internal class BigDecimal(private val minus: Boolean, private val whole: String, private val part: String) {
    fun abs() = BigDecimal(false, whole, part)
    fun movePointRight(n: Int) = BigDecimal(minus, whole + part.take(n).padEnd(n, '0'), part.drop(n))
    fun toLong() = whole.toLong().let { if (minus) -it else it }
}
private val DECIMAL = Regex("""([+-]?)([0-9]*)(?:\.([0-9]*))?""")
internal fun String.toBigDecimalOrNull(): BigDecimal? = DECIMAL.matchEntire(this)?.destructured?.let { (s, w, p) -> if (w.isEmpty() && p.isEmpty() || w.length > 16) null else BigDecimal(s == "-", w.ifEmpty { "0" }, p) }
internal fun String.toBigDecimal() = toBigDecimalOrNull() ?: throw NumberFormatException("not an amount")

internal fun <K : Comparable<K>, V> sortedMapOf(): MutableMap<K, V> = SortedMap()
/** Its [values] and [entries] come in the order of the keys. */
private class SortedMap<K : Comparable<K>, V>(private val m: MutableMap<K, V> = mutableMapOf()) : MutableMap<K, V> by m {
    override val keys get() = m.keys.sorted().toMutableSet()
    override val values get() = keys.mapTo(mutableListOf()) { m.getValue(it) }
    override val entries get() = m.entries.sortedBy { it.key }.toMutableSet()
}

/** Only the two patterns the app uses: whole numbers padded with zeros, and one decimal. */
internal fun String.format(l: Locale, vararg a: Any): String {
    var i = 0
    return Regex("""%(?:0(\d)d|\.1f)""").replace(this) { m ->
        val v = a[i++]
        if (v is Double) floor(abs(v) * 10 + 0.5).toLong().let { (if (v < 0) "-" else "") + "${it / 10}.${it % 10}" } else v.toString().padStart(m.groupValues[1].toInt(), '0')
    }
}
