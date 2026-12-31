package np.dhukuti

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private fun typed(s: String) = s.trim().takeIf { Regex("""[\d,]{1,12}(\.\d{1,2})?""").matches(it) }?.let(::paisa)

@Composable internal fun BalanceSheet(acct: String, close: () -> Unit) = AmountSheet("$acct balance", "Balance in Nrs.", "",
    if (Store.importing) "Dhukuti has no statement from $acct, so enter the balance you see in its app." else if (acct == GIME) "Dhukuti reads this from Global IME's home page when amounts are showing. If it's hidden or wrong, enter it here." else "No balance has been read from $acct yet. Enter it here, or open its statement.", close) { Store.type(acct, it) }

@Composable internal fun KeepSheet(acct: String, close: () -> Unit) = AmountSheet("Keep in $acct", "Amount to keep in Nrs.", plain(Store.keep(acct)).replace(",", ""),
    "Dhukuti takes this off $acct's balance and your total. Enter 0 to count the whole balance.", close) { Store.setKeep(acct, it) }

@Composable private fun AmountSheet(title: String, hint: String, start: String, about: String, close: () -> Unit, save: (Long) -> Unit) = Bottom(close) {
    var v by remember { mutableStateOf(start) }; val p = typed(v)
    Text(title, style = Head)
    Field(v, { v = it }, hint, KeyboardType.Decimal)
    Text(about, style = Sub)
    Buttons { Finish("Save", p != null) { save(p!!); close() }; if (LocalLeave.current == null) Btn("Cancel", false, onClick = close) }
}

/** On iPhones, what Cancel does. Android has its own Back, so there it's null and no Cancel is shown. */
internal val LocalLeave = compositionLocalOf<(() -> Unit)?> { null }

/** The button that finishes a panel, with Cancel beside it on iPhones. */
@Composable internal fun Finish(text: String, enabled: Boolean = true, onClick: () -> Unit) = LocalLeave.current.let { leave ->
    if (leave == null) Btn(text, enabled = enabled, onClick = onClick)
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Cancel", modifier = Modifier.weight(1f), quiet = true, onClick = leave); Btn(text, enabled = enabled, modifier = Modifier.weight(1f), onClick = onClick) }
}

@Composable internal fun Sheet(a: Ask, today: LocalDate, set: (Ask?) -> Unit) {
    val id = when (a) { is Ask.One -> a.id; is Ask.Queue -> a.ids.getOrNull(a.at); else -> null }
    val t = id?.let { Store.ledger.rows[it] }
    if (a !is Ask.Add && t == null) { SideEffect { set(null) }; return }
    // Move on to the next payment that is still unsorted: a remembered shop may have sorted some already.
    fun next() { val q = a as? Ask.Queue; val n = q?.let { (it.at + 1 until it.ids.size).firstOrNull { i -> Store.ledger.rows[it.ids[i]].let { r -> if (it.notes) r?.noteless == true else r?.cat == null } } }; set(if (n == null) null else q.copy(at = n)) }
    val edit = a is Ask.One && t!!.acct == CASH && t.cat in FRIEND
    var pick by remember { mutableStateOf(t?.let { it.cat ?: Store.ledger.usual(it) }) }
    var note by remember { mutableStateOf(t?.note.orEmpty()) }
    var friend by remember { mutableStateOf(t?.let { it.friend.ifBlank { null } ?: it.name.takeIf { n -> n in Store.ledger.friends() } } ?: (a as? Ask.Add)?.friend.orEmpty()) }
    var keep by remember { mutableStateOf(t != null && t.key in Store.ledger.rules) }
    var name by remember { mutableStateOf("") }; var amount by remember { mutableStateOf(if (edit) plain(t!!.paisa).replace(",", "") else "") }
    val p = typed(amount) ?: 0
    val shares = remember { mutableStateListOf<Pair<String, String>>().apply { t?.shares?.forEach { (n, x) -> add(n to plain(x).replace(",", "")) } } }
    var equal by remember { mutableStateOf(t?.shares.isNullOrEmpty()) }
    var split by remember { mutableStateOf((a as? Ask.One)?.split == true) }
    // Adding by hand starts on what the page you came from is about.
    var kind by remember { mutableIntStateOf(if ((a as? Ask.Add)?.friends == true) 2 else 0) }
    val splits = canSplit(t?.dir ?: -1, pick) && kind == 0; val total = t?.paisa ?: p
    val loan = pick in FRIEND; val must = (a as? Ask.Queue)?.notes == true && pick in LOAN
    // Null until chosen; blank is money you borrowed, which is the natural guess when you owe them.
    var what by remember { mutableStateOf(t?.takeIf { it.cat == "Paid back" }?.what) }
    var paid by remember { mutableStateOf(!edit && pick == "Paid back" && friend.isNotBlank()) }
    var sure by remember { mutableStateOf(false) }
    fun who() = friend.trim().let { f -> Store.ledger.friends().keys.firstOrNull { it.equals(f, true) } ?: f }
    fun parts() = if (!splits) emptyMap() else if (equal) shares.associate { it.first to equally(total, shares.size) }.filterValues { it > 0 } else shares.mapNotNull { (n, s) -> typed(s)?.takeIf { it > 0 }?.let { n to it } }.toMap()
    val byHand = listOf(OUT_TILES - FRIEND.toSet() - "Transfer", COMING_IN, FRIEND)
    val tiles = when { edit -> FRIEND; a is Ask.Add -> byHand[kind]; t!!.dir > 0 -> COMING_IN + "Transfer"; t.dir < 0 -> OUT_TILES; else -> OUT_TILES + COMING_IN }
    // Only iPhones ask before throwing away what was typed, as their panels close with a pull that is easy to do by accident.
    val typed = listOf(note, name, amount, if (t == null) "" else friend, shares.toList()); val was = remember { typed }
    Bottom({ set(null) }, unsaved = if (typed == was) null else if (t != null) "Discard your changes?" to "Your changes to ${title(t)} aren't saved yet." else "Discard this payment?" to listOf(name.trim(), if (p > 0) "Nrs. ${plain(p)}" else "").filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "This payment" } + " isn't saved yet.") {
        if (edit) {
            Column { Text(if (t!!.cat in LOAN) "Edit loan" else "Edit repayment", style = Head); Text("${dayName(t.date, today)}, ${clock(t.minute)} · ${t.acct}", Modifier.padding(top = 4.dp), style = Sub) }
            AmountField(amount) { amount = it }
        } else if (t != null) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title(t), style = LabM)
            Money(plain(t.paisa), if (t.paisa >= 1_000_000) num(36, 56) else num(48, 56), 20, 6.dp)
            Text(dayName(t.date, today) + (if (t.minute >= 0) ", " + clock(t.minute) else "") + " · " + t.acct + (if (t.dir > 0) " · Money in" else "") + ((a as? Ask.Queue)?.takeIf { it.ids.size > 1 }?.let { " · ${it.at + 1} of ${it.ids.size}" } ?: ""), style = Sub)
            if (t.notif && t.dir == 0) Text(t.raw, Modifier.padding(top = 12.dp), style = Lab)
        } else if (split) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Split " + name.trim().ifBlank { "this payment" }, style = LabM); Money(plain(total), num(if (total >= 1_000_000) 36 else 48, 56), 20, 6.dp)
        } else {
            Seg(listOf("Spent", "Received", "Loan"), kind) { kind = it; paid = false; if (pick !in byHand[it]) pick = null }
            AmountField(amount, true) { amount = it }
            if (kind != 2) Field(name, { name = it }, if (kind == 0) "Where or what for" else "Where it came from")
        }
        if (split) {
            SplitPart(total, pick, shares, equal, { equal = it }, parts(), { split = false }) {
                if (t != null) Store.sort(t.id, pick!!, note.trim(), "", keep, it) else Store.addByHand(name.trim().ifBlank { pick!! }, p, pick!!, note.trim(), "", shares = it)
                next()
            }
            return@Bottom
        }
        if (paid) {
            val to = who()
            PaidPart(to, what ?: if ((Store.ledger.friends()[to] ?: 0) < 0) "" else null, { what = it }, note, { note = it }, t != null && !edit || p > 0, { paid = false }) { w ->
                if (edit) Store.edit(t!!.id, p, "Paid back", note.trim(), to, w)
                else if (t != null) Store.sort(t.id, "Paid back", note.trim(), to, what = w) else Store.addByHand(name.trim().takeIf { kind != 2 }.orEmpty().ifBlank { to }, p, "Paid back", note.trim(), to, w)
                next()
            }
            return@Bottom
        }
        val whom = @Composable {
            val known = (listOf((a as? Ask.Add)?.friend ?: t?.friend.orEmpty()) + Store.ledger.friends().keys).filter { it.isNotBlank() }.distinct()
            var naming by remember { mutableStateOf(known.isEmpty() || friend.isNotBlank() && friend !in known) }
            if (known.isNotEmpty()) People(known, { !naming && it == friend }, { friend = it; naming = false }) { friend = ""; naming = true }
            if (naming) Field(friend, { friend = it }, "Friend's name")
        }
        // A loan added by hand starts with who it is, so a friend already chosen can be seen.
        val first = a is Ask.Add && kind == 2
        if (first) whom()
        // As many columns as fill every row, where that is possible.
        val across = if (tiles.size % 4 == 0 || tiles.size % 3 != 0) 4 else 3
        Tiles(tiles, across) { x -> Tile(pick == x, x, { pick = x; paid = x == "Paid back" && friend.isNotBlank() }) { CATS.getValue(x).let { Ic(it.icon, it.fg, 28.dp) } } }
        if (loan) {
            if (!first) whom()
            if (pick != "Paid back") Field(note, { note = it }, if (must) "What was it for?" else if (pick in LOAN) "What was it for? (optional)" else "Note (optional)")
        } else Field(note, { note = it }, "Note (optional)")
        if (splits) Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Track)) {
            val with = parts().keys
            Item({ Ic(R.drawable.group, Acc) }, "Split with friends", if (total <= 0) "Enter the amount first" else if (with.isEmpty()) "Only you" else "With " + with.joinToString(", "), onClick = if (total > 0) ({ split = true }) else null) { Ic(R.drawable.chevron_right) }
        }
        if (t != null && !loan && t.dir <= 0 && t.pair == 0L && t.acct != CASH && !t.nameless) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Remember for this shop", style = Name); Text("Off for shops that sell a bit of everything", style = Sub) }
            Switch(keep, { keep = it }, Modifier.semantics { contentDescription = "Remember for this shop" })
        }
        Buttons {
            val parts = parts()
            val over = parts.values.sum() > total
            if (over) Text(tooMuch(total), Modifier.padding(bottom = 12.dp), style = Sub.copy(color = Bad))
            if (pick == "Paid back") Finish("Next", friend.isNotBlank()) { paid = true }
            else Finish("Save", pick != null && (!loan || friend.isNotBlank()) && (!must || note.isNotBlank()) && (t != null && !edit || p > 0) && !over) {
                val who = if (loan) who() else ""
                if (edit) Store.edit(t!!.id, p, pick!!, note.trim(), who)
                else if (t != null) Store.sort(t.id, pick!!, note.trim(), who, keep && !loan, parts) else Store.addByHand(name.trim().takeIf { kind != 2 }.orEmpty().ifBlank { if (loan) who else pick!! }, p, pick!!, note.trim(), who, shares = parts)
                next()
            }
            if (t != null && (t.notif || t.acct == CASH)) Btn(if (t.acct != CASH) "Not a payment" else if (sure) "Tap again to remove" else "Remove", false) { if (t.acct == CASH && !sure) sure = true else { Store.sort(t.id, IGNORED); next() } }
            if (a is Ask.Queue) Btn("Later", false) { next() }
        }
    }
}

/** Paying a friend for something they bought you is spending; returning borrowed money is not. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun PaidPart(to: String, what: String?, pick: (String) -> Unit, note: String, setNote: (String) -> Unit, ready: Boolean, back: () -> Unit, save: (String) -> Unit) {
    Item({ CatIcon("Paid back") }, "Paid back", "To $to", 0.dp, onClick = back) {}
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("What was it for?", style = Lab)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Money I borrowed", what == "") { pick("") }
            (OUT_TILES - FRIEND.toSet() - "Transfer").forEach { x -> Chip(x, what == x) { pick(x) } }
        }
    }
    Field(note, setNote, "Note (optional)")
    if (what != null) Text(if (what == "") "Lowers what you owe $to. Not counted as spending." else "Counts as $what in your spending. What you owe $to stays the same.", style = Sub)
    BackSave(ready && what != null, back) { save(what!!) }
}

private fun tooMuch(total: Long) = "The shares add up to more than Nrs. ${plain(total)}."

/** Split equally, or with each share typed in. Yours is whatever is left. */
@Composable private fun SplitPart(total: Long, pick: String?, shares: SnapshotStateList<Pair<String, String>>, equal: Boolean, setEqual: (Boolean) -> Unit, parts: Map<String, Long>, back: () -> Unit, save: (Map<String, Long>) -> Unit) {
    var naming by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }
    val known = Store.ledger.friends().keys
    fun add(n: String) { val x = n.trim(); if (x.isNotEmpty() && shares.none { it.first.equals(x, true) }) shares.add((known.firstOrNull { it.equals(x, true) } ?: x) to ""); naming = false; name = "" }
    val wrong = !equal && shares.any { it.second.isNotBlank() && typed(it.second) == null }
    val left = total - parts.values.sum()
    People((known + shares.map { it.first }).distinct(), { n -> shares.any { it.first == n } }, { n -> if (!shares.removeAll { it.first == n }) add(n) }) { naming = true }
    if (naming) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Box(Modifier.weight(1f)) { Field(name, { name = it }, "Friend's name") }; Chip("Add", false, 16.dp, Acc) { add(name) } }
    Seg(listOf("Equally", "Set amounts"), if (equal) 0 else 1) {
        // Typing starts from the equal shares.
        if (equal && it == 1) shares.indices.forEach { i -> shares[i] = shares[i].first to plain(equally(total, shares.size)).replace(",", "") }
        setEqual(it == 0)
    }
    ListCard(Track) {
        Item({ CatIcon(pick ?: UNSORTED) }, "You", pick ?: "Go back to choose a category") { Text((if (left < 0) "−" else "") + plain(kotlin.math.abs(left)), Modifier.padding(end = if (equal) 0.dp else 16.dp), style = Amt.copy(color = if (left < 0) Bad else Ink)) }
        shares.forEachIndexed { i, (n, s) ->
            Item({ Disc(Line) { Text(n.take(1).uppercase(), style = Title) } }, n, if ((parts[n] ?: 0) > 0) "Owes you" else "Enter their share") {
                if (equal) Text(plain(parts[n] ?: 0), style = Amt)
                else OutlinedTextField(s, { shares[i] = n to it }, Modifier.width(112.dp).semantics { contentDescription = "$n's share in Nrs." }, textStyle = Amt.copy(textAlign = TextAlign.End), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
    }
    val bad = if (wrong) "Enter the shares as amounts, like 150 or 150.50." else if (left < 0) tooMuch(total) else null
    Text(bad ?: "Your spending counts Nrs. ${plain(left)}. Friends owe you Nrs. ${plain(total - left)}.", Modifier.fillMaxWidth(), style = Sub.copy(color = if (bad != null) Bad else Ink3), textAlign = TextAlign.Center)
    BackSave(total > 0 && bad == null && pick != null && name.isBlank(), back) { save(parts) }
}

@Composable private fun BackSave(ready: Boolean, back: () -> Unit, save: () -> Unit) = Buttons { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Btn("Back", modifier = Modifier.weight(1f), quiet = true, onClick = back); Btn("Save", enabled = ready, modifier = Modifier.weight(1f), onClick = save)
} }

@Composable fun Seg(names: List<String>, now: Int, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().background(Bg, CircleShape).padding(4.dp)) {
    names.forEachIndexed { i, n ->
        Box(Modifier.weight(1f).height(48.dp).clip(CircleShape).background(if (i == now) Pill else Color.Transparent).clickable(role = Role.Tab) { pick(i) }.semantics { selected = i == now }, Alignment.Center) { Text(n, style = LabM.copy(color = if (i == now) OnPill else Ink2)) }
    }
}

@Composable private fun <T> Tiles(all: List<T>, across: Int, tile: @Composable RowScope.(T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    all.chunked(across).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { tile(it) }; repeat(across - r.size) { Spacer(Modifier.weight(1f)) } } }
}

@Composable private fun RowScope.Tile(on: Boolean, name: String, onClick: () -> Unit, icon: @Composable () -> Unit) =
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) Pill else Track).clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.padding(horizontal = 4.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        icon(); Text(name, style = Tiny.copy(color = if (on) OnPill else Ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

/** Friends as tiles, with New at the end for someone who isn't there yet. */
@Composable private fun People(names: List<String>, on: (String) -> Boolean, tap: (String) -> Unit, new: () -> Unit) = Tiles(names + null, (5 downTo 3).firstOrNull { (names.size + 1) % it == 0 } ?: 5) { n ->
    if (n == null) Tile(false, "New", new) { Box(Modifier.size(40.dp).border(1.dp, Outline, CircleShape), Alignment.Center) { Ic(R.drawable.add, Acc) } }
    else Tile(on(n), n, { tap(n) }) { Disc(if (on(n)) Pri else Line) { Text(n.take(1).uppercase(), style = Title.copy(color = if (on(n)) OnPri else Ink)) } }
}

/** The amount, typed straight into the large figure. Tapping anywhere on its row starts typing. */
@Composable private fun AmountField(v: String, now: Boolean = false, set: (String) -> Unit) {
    val focus = remember { FocusRequester() }; val style = num(if (v.length > 7) 36 else 56, 64); val keys = LocalSoftwareKeyboardController.current
    if (now) LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) { focus.requestFocus(); keys?.show() }, Arrangement.Center) {
        Text("Nrs.", Modifier.alignByBaseline(), style = num(22, 26, FontWeight.Medium, Ink2)); Spacer(Modifier.width(6.dp))
        BasicTextField(v, { if (it.length <= 12) set(it) }, Modifier.alignByBaseline().width(IntrinsicSize.Min).focusRequester(focus).semantics { contentDescription = "Amount in Nrs." }, textStyle = style, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), cursorBrush = SolidColor(Acc)) { box -> Box { if (v.isEmpty()) Text("0", style = style.copy(color = Outline)); box() } }
    }
}

@Composable internal fun Field(v: String, set: (String) -> Unit, hint: String, type: KeyboardType = KeyboardType.Text) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), textStyle = Name, singleLine = true, label = { Text(hint, fontFamily = Gs) }, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = type))
