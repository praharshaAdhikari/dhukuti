package java.time

import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Java's dates on top of Kotlin's: only what the shared files use. */
data class LocalDate(internal val d: kotlinx.datetime.LocalDate) : Comparable<LocalDate> {
    val year get() = d.year; val month get() = Month.of(d.month.number); val dayOfMonth get() = d.day; val dayOfWeek get() = d.dayOfWeek
    fun plusDays(n: Long) = LocalDate(d.plus(n, DateTimeUnit.DAY)); fun minusDays(n: Long) = plusDays(-n)
    fun withMonth(m: Int) = of(year, m, minOf(dayOfMonth, of(year, m, 1).lengthOfMonth())); fun withDayOfMonth(n: Int) = of(year, d.month.number, n)
    fun lengthOfMonth() = withDayOfMonth(1).let { a -> a.d.daysUntil(a.d.plus(1, DateTimeUnit.MONTH)) }
    fun atStartOfDay() = LocalDateTime(d.atTime(0, 0))
    fun isAfter(o: LocalDate) = this > o
    fun format(f: DateTimeFormatter) = f.format(this)
    override fun compareTo(other: LocalDate) = d.compareTo(other.d)
    override fun toString() = d.toString()
    companion object {
        /** Only a placeholder for a day not known yet, so any day long past will do. */
        val MIN = of(1, 1, 1)
        fun of(y: Int, m: Int, d: Int) = LocalDate(kotlinx.datetime.LocalDate(y, m, d))
        fun parse(s: String) = LocalDate(kotlinx.datetime.LocalDate.parse(s))
        fun now() = LocalDateTime.now().toLocalDate()
    }
}

data class LocalDateTime(internal val t: kotlinx.datetime.LocalDateTime) : Comparable<LocalDateTime> {
    val hour get() = t.hour; val minute get() = t.minute
    fun toLocalDate() = LocalDate(t.date)
    fun format(f: DateTimeFormatter) = f.format(toLocalDate())
    fun minusSeconds(n: Long) = LocalDateTime((t.toInstant(TimeZone.UTC) - n.seconds).toLocalDateTime(TimeZone.UTC))
    fun withNano(n: Int) = LocalDateTime(kotlinx.datetime.LocalDateTime(t.date, LocalTime(t.hour, t.minute, t.second, n)))
    fun withSecond(s: Int) = LocalDateTime(kotlinx.datetime.LocalDateTime(t.date, LocalTime(t.hour, t.minute, s, t.nanosecond)))
    override fun compareTo(other: LocalDateTime) = t.compareTo(other.t)
    override fun toString() = t.toString()
    companion object {
        fun of(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) = LocalDateTime(kotlinx.datetime.LocalDateTime(y, mo, d, h, mi, s))
        fun parse(s: String) = LocalDateTime(kotlinx.datetime.LocalDateTime.parse(s))
        fun now() = LocalDateTime(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()))
    }
}

class ZoneOffset(internal val o: UtcOffset) { companion object { fun ofHoursMinutes(h: Int, m: Int) = ZoneOffset(UtcOffset(h, m)) } }

class OffsetDateTime(private val i: Instant, private val o: ZoneOffset) {
    fun withOffsetSameInstant(z: ZoneOffset) = OffsetDateTime(i, z)
    fun toLocalDateTime() = LocalDateTime(i.toLocalDateTime(FixedOffsetTimeZone(o.o)))
    companion object { fun parse(s: String) = OffsetDateTime(Instant.parse(s), ZoneOffset(UtcOffset.ZERO)) }
}

/** British short names, as Android gives them. */
enum class Month(private val short: String) {
    JANUARY("Jan"), FEBRUARY("Feb"), MARCH("Mar"), APRIL("Apr"), MAY("May"), JUNE("Jun"), JULY("Jul"), AUGUST("Aug"), SEPTEMBER("Sept"), OCTOBER("Oct"), NOVEMBER("Nov"), DECEMBER("Dec");
    fun getDisplayName(style: TextStyle, l: Locale) = short
    companion object { fun of(n: Int) = entries[n - 1] }
}
