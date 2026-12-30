package java.time.format

import java.time.LocalDate
import java.util.Locale

enum class TextStyle { SHORT }

/** Knows only the parts of a date the app shows. */
class DateTimeFormatter private constructor(private val pattern: String) {
    fun format(d: LocalDate) = Regex("[A-Za-z]+").replace(pattern) {
        when (it.value) {
            "d" -> "${d.dayOfMonth}"; "MMM" -> d.month.getDisplayName(TextStyle.SHORT, Locale.UK); "MMMM" -> d.month.name.lowercase().replaceFirstChar(Char::uppercase); "yyyy" -> "${d.year}".padStart(4, '0'); "EEE" -> d.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase)
            else -> error("unknown date pattern ${it.value}")
        }
    }
    companion object { fun ofPattern(p: String, l: Locale) = DateTimeFormatter(p) }
}
