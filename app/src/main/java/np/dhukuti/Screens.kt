package np.dhukuti

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first

internal val DAY3 = DateTimeFormatter.ofPattern("EEE", Locale.UK)
internal val DAYFULL = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
internal fun clock(m: Int) = "%02d:%02d".format(Locale.US, m / 60, m % 60)
internal fun dayName(d: LocalDate, today: LocalDate) = when (d) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> d.format(DAYFULL) }

/** When the most recent of these accounts was read. */
internal fun lastRead(l: List<String>, today: LocalDate) = l.mapNotNull(Store::lastRead).maxOrNull()?.let { "Updated ${dayName(it.toLocalDate(), today).replaceFirstChar(Char::lowercase)}, ${clock(it.hour * 60 + it.minute)}" } ?: "Not updated yet"

/** What the sheet is doing: sorting one payment, working through the unsorted ones, or adding by hand. */
internal sealed interface Ask { data object Dates : Ask; data class One(val id: Long, val split: Boolean = false) : Ask; data class Queue(val ids: List<Long>, val at: Int = 0, val notes: Boolean = false) : Ask; data class Add(val friends: Boolean, val friend: String = "") : Ask; data class Balance(val acct: String) : Ask; data class Keep(val acct: String) : Ask; data class Login(val acct: String) : Ask; data class Guide(val acct: String) : Ask; data class Account(val acct: String) : Ask; data object SignIn : Ask; data object Stop : Ask; data object Wipe : Ask }

/** The page Back leads to. [up] is where Update accounts was opened from, and [into] where Import was. */
internal fun above(tab: String, up: String, into: String) = when (tab) { "friend" -> "friends"; "danger", "link" -> "sync"; "rows" -> "check"; "check" -> "import"; "sync" -> up; "import" -> into; "source" -> "setup"; "terms" -> "source"; else -> "home" }

@Composable internal fun Tabs(now: String, go: (String) -> Unit) = Row(Modifier.fillMaxWidth().background(Card).drawBehind { drawRect(Line, size = Size(size.width, 1.dp.toPx())) }.navigationBarsPadding()) {
    listOf(Triple("home", "Home", R.drawable.home to R.drawable.home_f), Triple("trends", "Trends", R.drawable.bar_chart to R.drawable.bar_chart),
        Triple("friends", "Friends", R.drawable.group to R.drawable.group_f), Triple("activity", "Activity", R.drawable.receipt_long to R.drawable.receipt_long_f)).forEach { (k, l, i) ->
        val on = k == now || k == "friends" && now == "friend" || k == "home" && now !in TABS && now != "friend"
        Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { go(k) }.semantics { selected = on }.padding(top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Ic(if (on) i.second else i.first, if (on) Acc else Ink2); Text(l, style = Tiny.copy(color = if (on) Acc else Ink2))
        }
    }
}

@Composable internal fun Home(today: LocalDate, reader: Boolean, go: (String) -> Unit, ask: (Ask) -> Unit) {
    var day by rememberSaveable { mutableStateOf<Int?>(null) }
    val from = today.minusDays(6); val all = Store.ledger.visible().filter { it.date in from..today }
    val spend = all.filter { it.spend }; val shown = day?.let { d -> spend.filter { it.date == from.plusDays(d.toLong()) } } ?: spend
    val todo = Store.ledger.unsorted(); val owed = Store.ledger.friends().values.filter { it > 0 }
    val recent = if (day == null) Store.ledger.visible().take(5) else shown
    val bare = Store.noteless(); val bal = Store.accounts.mapNotNull(Store::free)
    HeroScreen("Dhukuti", shown.sumOf { it.mine }, day?.let { "Spent on " + from.plusDays(it.toLong()).format(DAYFULL) } ?: "Spent in 7 days, about Nrs. ${whole(spend.sumOf { it.mine } / 7)} a day",
        listOf(Fig(if (bal.isEmpty()) "–" else minus(bal.sum()) + whole(bal.sum()), "Balance") { go("accounts") }, Fig(whole(all.filter { it.cat == "Income" }.sumOf { it.mine }), "Income"), Fig(whole(owed.sum()), "Friends owe") { go("friends") }),
        lead = { if (Store.importing) IconBtn(R.drawable.upload_file, "Import statements", OnBrand) { go("import") } else IconBtn(R.drawable.sync, "Update accounts", OnBrand) { go("sync") } },
        action = { IconBtn(R.drawable.settings_f, "Settings", OnBrand) { go("setup") } }, add = { ask(Ask.Add(false)) }, chart = { Days(spend, from, day) { day = if (day == it) null else it } }) {
        // Everything that needs you, in one card.
        val asks = buildList<@Composable () -> Unit> {
            fun need(icon: Int, name: String, sub: String, open: () -> Unit) = add { Item({ Disc(Warn.first) { Ic(icon, Warn.second, 20.dp) } }, name, sub, onClick = open) { Ic(R.drawable.chevron_right) } }
            if (Store.importing) {
                if (IMPORTS.keys.all { Store.upto(it) == null }) need(R.drawable.upload_file, "Import your first statement", Store.linked.let { if (it.isEmpty()) "See where your money goes" else names(it) + if (it.size == 1) " is waiting" else " are waiting" }) { go("import") }
                else late(today)?.let { (a, n) -> need(R.drawable.upload_file, "$a is $n days behind", "Import its statement to catch up") { go("import") } }
            } else if (!reader) need(R.drawable.visibility, "Screen reading is off", "Turn it on to save new payments") { go("setup") }
            else if (Store.linked.isEmpty()) need(R.drawable.account_balance_f, "Link your accounts", "Choose the banks and wallets you use") { go("link") }
            if (todo.isNotEmpty()) need(R.drawable.question_mark_f, if (todo.size == 1) "1 payment to sort" else "${todo.size} payments to sort",
                "Nrs. ${whole(todo.sumOf { it.mine })} " + if (todo.all { it.date == today }) "from today" else "in total") { ask(Ask.Queue(todo.map { it.id })) }
            if (bare.isNotEmpty()) need(R.drawable.handshake_f, if (bare.size == 1) "1 loan needs a note" else "${bare.size} loans need a note", "Add what each one was for") { ask(Ask.Queue(bare, notes = true)) }
        }
        if (asks.isNotEmpty()) ListCard { asks.forEach { it() } }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (day == null) "Latest payments" else "Spent this day", Modifier.weight(1f), style = LabM)
            Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button) { go("activity") }.padding(horizontal = 16.dp), Alignment.Center) { Text("See all", style = LabM.copy(color = Acc)) }
        }
        if (recent.isEmpty()) Text(if (day == null) "Nothing here yet." else "Nothing spent this day.", Modifier.padding(horizontal = 16.dp), style = Lab)
        else ListCard { recent.forEach { PayRow(it, (it.cat ?: "Tap to sort") + " · " + dayName(it.date, today), ask) } }
    }
}

@Composable private fun PayRow(t: Txn, sub: String, ask: (Ask) -> Unit) = Item({ CatIcon(t.cat ?: UNSORTED) }, title(t), sub, onClick = { ask(Ask.One(t.id)) }) { Text(sign(t) + full(t.paisa), style = Amt.copy(color = tone(sign(t))), maxLines = 1) }

@Composable private fun Days(spend: List<Txn>, from: LocalDate, day: Int?, pick: (Int) -> Unit) {
    val s = (0..6).map { d -> spend.filter { it.date == from.plusDays(d.toLong()) }.sumOf { it.mine } }
    val lit = day ?: if (s.max() > 0) s.indexOf(s.max()) else -1
    Spots(s.mapIndexed { i, n -> val d = from.plusDays(i.toLong())
        Spot(if (i == 6) "Today" else d.format(DAY3), "${d.format(DAYFULL)}, Nrs. ${whole(n)}", listOf(n to if (i == lit) DARK else SOFT), day == i) { pick(i) } })
}

internal fun title(t: Txn) = if (t.pair != 0L) "${t.acct} to ${Store.ledger.rows[t.pair]?.acct}" else t.name
internal fun sign(t: Txn) = if (t.cat == "Transfer" || t.dir == 0) "" else if (t.dir > 0) "+" else "−"

@Composable internal fun Activity(today: LocalDate, span: Period?, show: (Period?) -> Unit, ask: (Ask) -> Unit) {
    var f by rememberSaveable { mutableStateOf("All") }
    val all = Store.ledger.visible().filter { when (f) { "Spent" -> it.spend; "Loans" -> it.cat in FRIEND || it.shares.isNotEmpty(); "Income" -> it.cat == "Income"; else -> true } }
    // What the gold adds up: the four weeks Trends shows, or the days that were picked.
    fun sum(t: Txn) = when (f) { "Income" -> t.paisa; "Loans" -> if (t.cat in FRIEND) t.paisa else t.shares.values.sum(); else -> if (t.spend) t.mine else 0 }
    val from = today.minusDays(27); val first = Store.ledger.visible().minOfOrNull { it.date } ?: today
    val days = all.groupBy { it.date }.mapValues { (_, r) -> r.sumOf(::sum) }; val l = if (span == null) all else all.filter { it.date in span }
    fun total(p: Period) = days.filterKeys { it in p }.values.sum()
    // Other days are a new list, so it starts at the top. Coming back to the tab keeps its place.
    val s = rememberLazyListState(); var was by rememberSaveable { mutableStateOf(span) }
    LaunchedEffect(span) { if (was != span) { was = span; s.requestScrollToItem(0) } }
    if (span != null && LocalFront.current) BackHandler { show(null) }
    val what = when (f) { "Income" -> "Income"; "Loans" -> "Loans"; else -> "Spent" }
    LongHeroScreen("Activity", total(span ?: Period("Week", from, today)), what + " " + (span?.said(today) ?: "in the last 4 weeks"), listOf("All", "Spent", "Income", "Loans"), f, { f = it }, s,
        if (span == null) null else ({ IconBtn(R.drawable.arrow_back, "Back to the last 4 weeks", OnBrand) { show(null) } }), { IconBtn(R.drawable.calendar, "Choose dates", OnBrand) { ask(Ask.Dates) } }, { ask(Ask.Add(false)) }, {
        val parts = span?.parts() ?: (0L..3L).map { w -> from.plusDays(7 * w).let { Period("Week", it, it.plusDays(6)) } }
        Spots(parts.map { p ->
            // A week in a month or in the last 4 has a bar for each day, the same width even where the month cuts it short.
            val week = span == null || span.kind == "Month"; val dark = span?.day ?: today
            val bars = if (!week) listOf(total(p) to if (dark in p) DARK else SOFT) else (0L..6L).map { (if (span == null) p.from else sunday(p.from)).plusDays(it) }.map { d -> (if (d in p) days[d] ?: 0 else 0) to if (d == dark) DARK else SOFT }
            Spot(if (span?.kind == "Year") p.from.month.name.take(1) else if (week) p.from.format(DM) else p.day!!.format(DAY3), "${p.said(today)}, Nrs. ${whole(total(p))}", bars, span?.day != null && p == span,
                if (p.day?.let { it in first..today } ?: p.meets(first, today)) ({ show(if (p == span) p.copy(day = null) else p) }) else null)
        })
    }) {
        val side = Modifier.padding(horizontal = 16.dp)
        if (l.isEmpty()) item { Text(if (span == null) "Nothing here yet." else if (span.day != null) "Nothing on this day." else "Nothing on these days.", side, style = Lab) }
        l.groupBy { it.date }.forEach { (d, rows) ->
            val out = rows.filter { it.spend }.sumOf { it.mine }
            item { Box(side) { Split(dayName(d, today), if (out > 0) "−" + full(out) else "") } }
            item { Box(side) { ListCard {
                rows.forEach { t ->
                    val time = if (t.minute >= 0) " · " + clock(t.minute) else ""
                    val sub = if (t.shares.isNotEmpty()) (listOf(t.cat to t.mine) + t.shares.toList()).joinToString(" · ") { (n, p) -> "$n ${plain(p)}" } + (if (t.note.isNotBlank()) " · " + t.note else "")
                        else if (t.what.isNotBlank()) "Paid back for ${t.what}" + (if (t.note.isNotBlank()) " · " + t.note else "")
                        else if (t.cat in LOAN && t.note.isNotBlank()) "${t.cat} · ${t.note}"
                        else (if (t.cat == null) "Tap to sort" else t.cat) + " · " + (if (t.pair != 0L) "Your own accounts" else t.acct) + time + (if (t.note.isNotBlank()) " · " + t.note else "")
                    PayRow(t, sub, ask)
                }
            } } }
        }
    }
}

/** One question: is more being spent than before? Tapping a week's bar shows that week instead. */
@Composable internal fun Trends(today: LocalDate, ask: (Ask) -> Unit) {
    var pick by rememberSaveable { mutableStateOf<Int?>(null) }; val at = pick ?: 3
    val all = Store.ledger.visible(); val five = weeks(all, today, 5); val w = five.drop(1); val now = w[3] ?: 0; val last = w[2]; val had = w.filterNotNull()
    fun kinds(ago: Long) = all.filter { it.spend && it.date > today.minusDays(ago + 7) && it.date <= today.minusDays(ago) }.groupBy { it.kind ?: UNSORTED }.mapValues { (_, l) -> l.sumOf { it.mine } }
    val ago = 7L * (3 - at); val went = kinds(ago).toList().sortedByDescending { it.second }; val prev = five[at]; val before = kinds(ago + 7)
    val dates = today.minusDays(ago + 6).format(DM) + " to " + today.minusDays(ago).format(DM)
    HeroScreen("Trends", if (pick != null) w[at] ?: 0 else if (last == null) now else kotlin.math.abs(now - last), if (pick != null) "Spent from $dates" else if (last == null) "Spent this week" else if (now == last) "Same as last week" else (if (now > last) "More" else "Less") + " spent than last week",
        listOf(Fig(whole(now), "This week"), Fig(last?.let(::whole) ?: "–", "Last week"), Fig(if (last == null) "–" else whole(had.sum() / had.size), "Usual week")), add = { ask(Ask.Add(false)) },
        chart = { Spots(listOf("3 weeks ago", "2 weeks ago", "Last week", "This week").mapIndexed { i, l -> Spot(l, "$l, " + (w[i]?.let { "Nrs. ${whole(it)}" } ?: "no payments yet"), listOf((w[i] ?: 0) to if (i == at) DARK else SOFT), pick == i, if (w[i] == null) null else ({ pick = if (pick == i) null else i })) }) }) {
        Split(if (at == 3) "Where it went this week" else "Where it went from $dates", "")
        if (went.isEmpty()) Text(if (at == 3) "Nothing spent yet." else "Nothing spent that week.", Modifier.padding(horizontal = 16.dp), style = Lab)
        else ListCard { went.forEach { (cat, n) ->
            Item({ CatIcon(cat) }, cat, null, below = {
                against(n, prev?.let { before[cat] ?: 0 }, if (at == 3) "last week" else "the week before")?.let { Text(it, style = Sub) }
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).background(Line, CircleShape)) { Box(Modifier.fillMaxWidth(n.toFloat() / went[0].second).height(4.dp).background(Meter, CircleShape)) }
            }) { Text(whole(n), style = Amt) }
        } }
        Foot("A week is 7 days, ending today. Loans and transfers are left out.")
    }
}

@Composable internal fun Friends(open: (String) -> Unit, ask: (Ask) -> Unit) {
    val f = Store.ledger.friends(); val net = f.values.sum()
    val seen = Store.ledger.visible()
    val n = f.values.count { it != 0L }; val people = if (n == 1) "1 person" else "$n people"
    HeroScreen("Friends", kotlin.math.abs(net), if (n == 0) "Nobody owes anything" else (if (net < 0) "You owe overall" else "Owed to you overall") + ", across $people",
        listOf(Fig(whole(f.values.filter { it > 0 }.sum()), "They owe you"), Fig(whole(-f.values.filter { it < 0 }.sum()), "You owe them")), add = { ask(Ask.Add(true)) },
        // Always five places, so one friend's bar isn't as wide as the screen.
        chart = { Spots(top(f).map { (who, l) ->
            Spot(who, l.joinToString(prefix = "$who: ") { (if (it > 0) "owes you" else "you owe") + " Nrs. ${whole(it)}" }, l.map { kotlin.math.abs(it) to if (it > 0) DARK else SOFT }, pick = if (who in f) ({ open(who) }) else null)
        }.let { s -> s + List(5 - s.size) { Spot("", "", emptyList()) } }) }) {
        listOf("They owe you" to f.filter { it.value > 0 }, "You owe them" to f.filter { it.value < 0 }).forEach { (h, l) ->
            if (l.isNotEmpty()) {
                Split(h, "")
                ListCard {
                    l.toList().sortedByDescending { kotlin.math.abs(it.second) }.forEach { (n, p) ->
                        val why = Store.ledger.reason(n, p); val t = why ?: seen.first { it.cat in FRIEND && it.friend == n && it.what.isBlank() || n in it.shares }; val amt = full(t.paisa) + " "; val on = "on " + t.date.format(DM)
                        val sub = if (why != null) "${why.note} · ${why.date.format(DM)}" else if (n in t.shares) "${t.name}, ${t.date.format(DM)}" else when (t.cat) { "Lent" -> "You lent $amt$on"; "Got back" -> "Paid you $amt$on"; "Borrowed" -> "You borrowed $amt$on"; else -> "You paid back $amt$on" }
                        Item({ Disc(Line) { Text(n.take(1).uppercase(), style = Title) } }, n, sub, onClick = { open(n) }) { Text(full(p), style = Amt) }
                    }
                }
            }
        }
        Foot(if (f.isEmpty()) "Sort a payment as Lent or Paid back, or tap + Payment to add a loan." else "Loans don't count as spending or income.")
    }
}

@Composable internal fun Friend(who: String, back: () -> Unit, ask: (Ask) -> Unit) {
    val l = Store.ledger.history(who); val owed = Store.ledger.friends()[who] ?: 0
    // The last entry was removed or moved to another friend.
    if (l.isEmpty()) { if (LocalFront.current) LaunchedEffect(Unit) { back() }; return }
    HeroScreen(who, kotlin.math.abs(owed), if (owed > 0) "$who owes you" else if (owed < 0) "You owe $who" else "All settled", back = back, add = { ask(Ask.Add(true, who)) }) {
        Split("History", "")
        ListCard {
            l.forEach { t ->
                val share = t.shares[who]
                val sub = t.note.ifBlank { if (share != null) t.name else t.what.ifBlank { t.acct } } + " · " + t.date.format(DM)
                Item({ CatIcon(t.cat ?: UNSORTED) }, if (share != null) "Split" else t.cat!!, sub, onClick = { ask(Ask.One(t.id, share != null)) }) {
                    Text(sign(t) + full(share ?: t.paisa), style = Amt.copy(color = tone(sign(t))), maxLines = 1)
                }
            }
        }
    }
}

internal fun minus(p: Long) = if (p < 0) "−" else ""

@Composable internal fun Accounts(today: LocalDate, back: () -> Unit, link: () -> Unit, ask: (Ask) -> Unit) {
    val l = Store.accounts.associateWith(Store::balance); val have = l.keys.mapNotNull(Store::free); val none = l.filterValues { it == null }.keys
    val kept = l.keys.filter { l[it] != null && Store.keep(it) > 0 }
    HeroScreen("Accounts", have.sum(), if (have.isEmpty()) "No balances yet" else "Total balance. " + (if (kept.isEmpty()) "In ${have.size} account${if (have.size == 1) "" else "s"}" else "After keeping " + kept.joinToString(" and ") { "${plain(Store.keep(it))} in $it" }) + if (none.isEmpty()) "" else ". ${none.joinToString(", ")} ${if (none.size == 1) "isn't" else "aren't"} included yet.", back = back) {
        ListCard {
            l.forEach { (a, p) ->
                fun at(d: LocalDate, m: Int) = dayName(d, today) + ", " + clock(m)
                val typed = Store.typed(a); val hand = p == null || Store.ledger.balance(a) == null
                val keep = Store.keep(a); val free = Store.free(a)
                val sub = if (p == null) "Tap to enter your balance" else if (keep > 0) "${minus(p)}${full(p)} in the bank" else if (hand) typed!!.let { at(it.date, it.minute) } else if (Store.importing) Store.upto(a)?.let { "Up to ${it.minusSeconds(1).format(DM)}" } else Store.lastRead(a)?.let { at(it.toLocalDate(), it.hour * 60 + it.minute) }
                Item({ Disc(Line) { Text(a.take(1), style = Title) } }, a, sub, onClick = if (hand) ({ ask(Ask.Balance(a)) }) else if (a == SID) ({ ask(Ask.Keep(a)) }) else null) { if (free == null) Ic(R.drawable.chevron_right) else Text(minus(free) + full(free), style = Amt) }
            }
            if (l.isEmpty()) LinkRow(go = link)
        }
        Foot(if (Store.importing) "Each balance is from the last statement you imported, or the one you entered." else "Each balance is from the last time Dhukuti read that app, plus payments saved since.")
    }
}

@Composable fun LinkRow(name: String = "Link an account", go: () -> Unit) = Item({ Disc(Info.first) { Ic(R.drawable.add, Info.second) } }, name, null, onClick = go) { Ic(R.drawable.chevron_right) }
