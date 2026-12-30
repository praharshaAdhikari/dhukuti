package np.dhukuti

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)
private val MON = DateTimeFormatter.ofPattern("MMM", Locale.UK)

/** The days Activity shows: a "Year", a "Month" or a "Week", or one [day] of that week. */
data class Period(val kind: String, val from: LocalDate, val to: LocalDate, val day: LocalDate? = null) : Serializable {
    operator fun contains(d: LocalDate) = if (day != null) d == day else d in from..to
    fun meets(a: LocalDate, b: LocalDate) = from <= b && to >= a

    /** What each bar stands for and opens. A month's first and last weeks stop where the month does, so a bar and what it opens add up to the same. */
    fun parts(): List<Period> = when (kind) {
        "Year" -> (1..12).map { month(from.withMonth(it)) }
        "Month" -> generateSequence(from) { sunday(it).plusDays(7) }.takeWhile { it <= to }.map { Period("Week", it, minOf(sunday(it).plusDays(6), to)) }.toList()
        else -> generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { Period("Week", from, to, it) }.toList()
    }

    /** Follows "Spent". */
    fun said(today: LocalDate): String {
        fun year(d: LocalDate) = if (d.year == today.year) "" else " ${d.year}"
        return if (day != null) (if (day == today) "today" else "on " + day.format(DAYFULL) + year(day)) else when (kind) {
            "Year" -> "in ${from.year}"; "Month" -> "in " + from.format(MONTH)
            else -> "from " + from.format(DM) + (if (from.year != to.year) year(from) else "") + " to " + to.format(DM) + year(to)
        }
    }
}

fun sunday(d: LocalDate): LocalDate = d.minusDays(d.dayOfWeek.value % 7L)
fun week(d: LocalDate) = Period("Week", sunday(d), sunday(d).plusDays(6))
fun month(d: LocalDate) = Period("Month", d.withDayOfMonth(1), d.withDayOfMonth(d.lengthOfMonth()))
fun year(y: Int) = Period("Year", LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))

/** Picks which days Activity shows. Null is the last 4 weeks. */
@Composable internal fun PeriodSheet(now: Period?, today: LocalDate, close: () -> Unit, pick: (Period?) -> Unit) = Bottom(close) {
    val kinds = listOf("Day", "Week", "Month", "Year")
    var kind by remember { mutableStateOf(if (now == null) "Month" else if (now.day != null) "Day" else now.kind) }
    var at by remember { mutableStateOf(now?.let { it.day ?: it.from } ?: today) }
    val spent = remember { Store.ledger.visible().filter { it.spend } }; val first = remember { Store.ledger.visible().minOfOrNull { it.date } ?: today }
    fun total(p: Period) = whole(spent.filter { it.date in p }.sumOf { it.mine })
    Text("Show payments from", Modifier.fillMaxWidth(), style = Title, textAlign = TextAlign.Center)
    Seg(kinds, kinds.indexOf(kind)) { kind = kinds[it] }
    @Composable fun step(label: String, turn: Boolean, on: Boolean, go: () -> Unit) = Box(Modifier.size(48.dp)) { if (on) Box(Modifier.rotate(if (turn) 180f else 0f)) { IconBtn(R.drawable.chevron_right, label, onClick = go) } }
    @Composable fun RowScope.cell(p: Period, name: String, sub: String?, high: Int) { val on = if (p.day != null) p.day == now?.day else p == now; val can = p.day?.let { it in first..today } ?: p.meets(first, today)
        Column(Modifier.weight(1f).height(high.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Pill else if (sub != null) Track else Color.Transparent).clickable(can, role = Role.Button) { pick(p) }
            .clearAndSetSemantics { contentDescription = p.said(today).substringAfter(" ") + (sub?.let { ", Nrs. $it" } ?: ""); selected = on }, Arrangement.Center, Alignment.CenterHorizontally) {
            Text(name, style = LabM.copy(color = if (!can) Ink3.copy(alpha = .5f) else if (on) OnPill else Ink), maxLines = 1)
            if (sub != null) Text(sub, style = Sub.copy(color = if (on) OnPill else Ink3), maxLines = 1)
        }
    }
    val months = kind == "Month"
    if (kind != "Year") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val shown = if (months) year(at.year) else month(at)
        step(if (months) "Year before" else "Month before", true, first < shown.from) { at = shown.from.minusDays(1) }
        Text(if (months) "${at.year}" else at.format(MONTH), Modifier.weight(1f), style = Title, textAlign = TextAlign.Center)
        step(if (months) "Year after" else "Month after", false, today > shown.to) { at = shown.to.plusDays(1) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(if (months || kind == "Year") 4.dp else 0.dp)) {
        when (kind) {
            "Year" -> (first.year..today.year).toList().chunked(2).forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { l.forEach { y -> val p = year(y); cell(p, "$y", total(p), 56) }; if (l.size == 1 && first.year != today.year) Spacer(Modifier.weight(1f)) } }
            "Month" -> year(at.year).parts().chunked(4).forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { l.forEach { p -> cell(p, p.from.format(MON).take(3), total(p), 56) } } }
            else -> {
                val m = month(at); val start = sunday(m.from)
                Row(Modifier.clearAndSetSemantics {}) { "Sun Mon Tue Wed Thu Fri Sat".split(" ").forEach { Text(it, Modifier.weight(1f), style = Sub, textAlign = TextAlign.Center) } }
                // Always six rows, so the arrows above stay under the finger from month to month.
                (0L..5L).forEach { r -> val w = week(start.plusDays(7 * r)); val on = kind == "Week" && now?.day == null && now?.kind == "Week" && sunday(now.from) == w.from
                    if (w.from > m.to) Spacer(Modifier.height(44.dp))
                    else if (kind == "Day") Row { w.parts().forEach { p -> if (p.day!! in m) cell(p, "${p.day.dayOfMonth}", null, 44) else Spacer(Modifier.weight(1f)) } }
                    else { val can = w.meets(first, today)
                        Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Pill else Color.Transparent).clickable(can, role = Role.Button) { pick(w) }.clearAndSetSemantics { contentDescription = "Week " + w.said(today); selected = on }, verticalAlignment = Alignment.CenterVertically) {
                            w.parts().forEach { p -> Text("${p.day!!.dayOfMonth}", Modifier.weight(1f), style = LabM.copy(color = if (!can || p.day > today) Ink3.copy(alpha = .5f) else if (on) OnPill else if (p.day in m) Ink else Ink3), textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
        }
    }
    Btn("Last 4 weeks", quiet = true) { pick(null) }
}
