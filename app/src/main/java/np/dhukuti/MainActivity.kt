package np.dhukuti

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY3 = DateTimeFormatter.ofPattern("EEE", Locale.UK)
private val DAYFULL = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
internal val DM = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
internal fun clock(m: Int) = "%02d:%02d".format(Locale.US, m / 60, m % 60)
internal fun dayName(d: LocalDate, today: LocalDate) = when (d) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> d.format(DAYFULL) }

class MainActivity : ComponentActivity() {
    private var resumed by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        light = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
        val bars = if (light) SystemBarStyle.light(TRANSPARENT, TRANSPARENT) else SystemBarStyle.dark(TRANSPARENT); enableEdgeToEdge(bars, bars)
        window.isNavigationBarContrastEnforced = false
        setContent {
            MaterialTheme((if (light) lightColorScheme() else darkColorScheme()).copy(primary = Acc, onPrimary = if (light) Card else OnPri, surface = Card, background = Bg, onSurface = Ink, onSurfaceVariant = Ink2, outline = Outline, surfaceContainerHighest = Line)) { Main(resumed, demoScreen(intent)) }
        }
    }
    override fun onResume() { super.onResume(); resumed++ }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    /** Files shared from another app. Android copies them into the clip data for one file and for many. */
    private fun take(i: Intent) {
        if (i.action != Intent.ACTION_SEND && i.action != Intent.ACTION_SEND_MULTIPLE) return
        i.clipData?.let { l -> Import.shared = (0 until l.itemCount).mapNotNull { l.getItemAt(it).uri }.filter { it.scheme == "content" } }
    }
}

internal fun openPage(c: Context, vararg i: Intent) { if (i.none { runCatching { c.startActivity(it) }.isSuccess }) Toast.makeText(c, "Could not open that page", Toast.LENGTH_SHORT).show() }
internal fun openAutostart(c: Context) = openPage(c, Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
internal fun openApp(c: Context, acct: String) = c.packageManager.getLaunchIntentForPackage(APPS.entries.first { it.value == acct }.key)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } ?: Toast.makeText(c, "$acct is not installed", Toast.LENGTH_SHORT).show()
/** When the most recent of these accounts was read. */
internal fun lastRead(l: List<String>, today: LocalDate) = l.mapNotNull(Store::lastRead).maxOrNull()?.let { "Updated ${dayName(it.toLocalDate(), today).replaceFirstChar(Char::lowercase)}, ${clock(it.hour * 60 + it.minute)}" } ?: "Not updated yet"

private fun on(c: Context, setting: String, service: Class<*>) =
    Settings.Secure.getString(c.contentResolver, setting).orEmpty().split(":").any { ComponentName.unflattenFromString(it) == ComponentName(c, service) }

/** Xiaomi keeps Autostart as its own app-op, 10008, which has no public API. Anything but a clear "allowed" counts as off. */
private fun autostart(c: Context) = runCatching {
    AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.java, Int::class.java, String::class.java)
        .invoke(c.getSystemService(AppOpsManager::class.java), 10008, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

private fun typed(s: String) = s.trim().takeIf { Regex("""[\d,]{1,12}(\.\d{1,2})?""").matches(it) }?.let(::paisa)

/** What the sheet is doing: sorting one payment, working through the unsorted ones, or adding by hand. */
private sealed interface Ask { data class One(val id: Long, val split: Boolean = false) : Ask; data class Queue(val ids: List<Long>, val at: Int = 0, val notes: Boolean = false) : Ask; data class Add(val friends: Boolean, val friend: String = "") : Ask; data class Balance(val acct: String) : Ask; data class Keep(val acct: String) : Ask; data class Login(val acct: String) : Ask; data class Guide(val acct: String) : Ask; data class Account(val acct: String) : Ask; data object SignIn : Ask; data object Stop : Ask; data object Wipe : Ask }

@Composable private fun Main(resumed: Int, start: String?) {
    val c = LocalContext.current
    val reader = remember(resumed) { on(c, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, ScreenReader::class.java) }
    val bell = remember(resumed) { on(c, "enabled_notification_listeners", EsewaListener::class.java) }
    val auto = remember(resumed) { autostart(c) }
    val today = remember(resumed, Store.tick) { LocalDate.now() }
    var tab by rememberSaveable { mutableStateOf(start?.takeIf { it != "ask" && it != "split" } ?: if (Store.undecided || BuildConfig.IMPORT_ONLY && Store.ledger.rows.isEmpty()) "setup" else "home") }
    // Where Back leads from the pages that both Home and Settings open.
    var up by rememberSaveable { mutableStateOf("home") }
    var ask by remember { mutableStateOf<Ask?>(when (start) { "ask" -> Ask.Queue(Store.ledger.unsorted().map { it.id }); "split" -> Ask.One(Store.ledger.visible().first { it.shares.isNotEmpty() }.id, true); else -> if (Store.askNotes) Ask.Queue(Store.noteless(), notes = true) else null }) }
    LaunchedEffect(Unit) { Store.askNotes = false }
    var who by rememberSaveable { mutableStateOf("") }
    var file by rememberSaveable { mutableIntStateOf(0) }
    // Whose password is asked for once the warning is accepted.
    var first by rememberSaveable { mutableStateOf(SID) }
    fun warn(acct: String) { first = acct; ask = null; tab = "danger" }
    val scope = rememberCoroutineScope()
    fun open(l: List<Uri>) { if (l.isNotEmpty()) scope.launch { Import.open(c, l); ask = null; tab = "check" } }
    // Any kind of file can be chosen: file managers label old Excel files in different ways, and a wrong one gets a clear answer.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { open(it) }
    val choose = { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { Toast.makeText(c, "Could not open your files", Toast.LENGTH_SHORT).show() }; Unit }
    LaunchedEffect(Import.shared) { val l = Import.shared; if (l.isNotEmpty()) { Import.shared = emptyList(); open(l) } }
    // Android closed the app in between, so the chosen files are gone.
    if (tab in listOf("check", "rows", "done") && Import.files.isEmpty()) tab = "import"
    BackHandler(tab != "home") { tab = when (tab) { "friend" -> "friends"; "danger", "link" -> "sync"; "rows" -> "check"; "check" -> "import"; "sync", "import" -> up; "source" -> "setup"; "terms" -> if (Store.undecided) "setup" else "source"; "first" -> "setup"; else -> "home" } }
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        Box(Modifier.weight(1f)) {
            key(tab) {
                when (tab) {
                    "home" -> Home(today, reader, { up = "home"; tab = it }) { ask = it }
                    "activity" -> Activity(today) { ask = it }
                    "trends" -> Trends(today) { ask = it }
                    "friends" -> Friends({ who = it; tab = "friend" }) { ask = it }
                    "friend" -> Friend(who, { tab = "friends" }) { ask = it }
                    "sync" -> Update(today, reader, { tab = if (it == "home") up else it }) { ask = it }
                    "danger" -> if (BuildConfig.PASSWORDS) Danger({ tab = "sync" }) { Store.setSignsIn(true); tab = "sync"; ask = Ask.Login(first) }
                    "link" -> LinkPage({ tab = "sync" }) { ask = Ask.Account(it) }
                    "accounts" -> Accounts(today, { tab = "home" }, { up = "home"; tab = "link" }) { ask = it }
                    "import" -> ImportAgain(today, { tab = up }, choose) { ask = Ask.Guide(it) }
                    "check" -> ImportCheck({ tab = "import" }, choose, { file = it; tab = "rows" }) { Import.save(); tab = if (Import.added.isEmpty()) "home" else "done" }
                    "rows" -> Import.files.getOrNull(file)?.takeIf { it.stmt != null }?.let { ImportRows(it, today) { tab = "check" } }
                    "done" -> ImportDone({ tab = "home" }) { tab = "home"; ask = Ask.Queue(it) }
                    "terms" -> Terms({ tab = if (Store.undecided) "setup" else "source" }) { setImporting(c, false); tab = "setup"; openPage(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    "source" -> Source({ tab = "setup" }) { if (it) ask = Ask.Stop else tab = "terms" }
                    else -> if (BuildConfig.IMPORT_ONLY || tab == "first") ImportFirst(today, choose, { ask = Ask.Guide(it) }) { tab = "home" }
                    else if (Store.undecided) Choose { if (it) { setImporting(c, true); tab = "first" } else tab = "terms" }
                    else SettingsPage(today, reader, bell, auto, { tab = "home" }, { up = "setup"; tab = it }) { ask = Ask.Guide(ESEWA) }
                }
            }
        }
        if (tab !in listOf("setup", "first", "terms", "source")) Tabs(tab) { tab = it } else Spacer(Modifier.navigationBarsPadding())
    }
    ask?.let { a -> key(a) { when (a) { is Ask.Balance -> BalanceSheet(a.acct) { ask = null }; is Ask.Keep -> KeepSheet(a.acct) { ask = null }; is Ask.Guide -> GuideSheet(a.acct) { ask = null }; is Ask.Stop -> StopSheet({ ask = null }) { setImporting(c, true); ask = null; tab = "setup" }; is Ask.Login -> if (BuildConfig.PASSWORDS) LoginSheet(a.acct) { ask = null }; is Ask.Wipe -> if (BuildConfig.PASSWORDS) WipeSheet { ask = null }
        is Ask.Account -> AccountSheet(a.acct, today, reader, { ask = null }, { tab = "setup" }) { if (Store.signsIn) ask = Ask.Login(a.acct) else if (a.acct in Store.vaultHas) ask = Ask.SignIn else warn(a.acct) }
        is Ask.SignIn -> if (BuildConfig.PASSWORDS) SignInSheet({ ask = null }, { warn(Store.linked.first { it in CAN_SIGN_IN }) }) { ask = Ask.Wipe }
        else -> Sheet(a, today) { ask = it } } } }
}

@Composable private fun Tabs(now: String, go: (String) -> Unit) = Row(Modifier.fillMaxWidth().background(Card).drawBehind { drawRect(Line, size = Size(size.width, 1.dp.toPx())) }.navigationBarsPadding()) {
    listOf(Triple("home", "Home", R.drawable.home to R.drawable.home_f), Triple("trends", "Trends", R.drawable.bar_chart to R.drawable.bar_chart),
        Triple("friends", "Friends", R.drawable.group to R.drawable.group_f), Triple("activity", "Activity", R.drawable.receipt_long to R.drawable.receipt_long_f)).forEach { (k, l, i) ->
        val on = k == now || k == "home" && now in listOf("accounts", "sync", "link", "danger", "import", "check", "rows", "done") || k == "friends" && now == "friend"
        Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { go(k) }.semantics { selected = on }.padding(top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Ic(if (on) i.second else i.first, if (on) Acc else Ink2); Text(l, style = Tiny.copy(color = if (on) Acc else Ink2))
        }
    }
}

@Composable internal fun Alert(icon: Int, title: String, sub: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Ic(icon, OnPill); Column(Modifier.weight(1f)) { Text(title, style = Title.copy(color = OnPill)); Text(sub, style = Lab.copy(color = OnPill)) }; Ic(R.drawable.chevron_right, OnPill)
    }

@Composable private fun Home(today: LocalDate, reader: Boolean, go: (String) -> Unit, ask: (Ask) -> Unit) {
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
                if (IMPORTS.keys.all { Store.upto(it) == null }) need(R.drawable.upload_file, "Import your first statement", "See where your money goes") { go("import") }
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
    val max = s.max(); val lit = day ?: if (max > 0) s.indexOf(max) else -1; val h = 72.dp
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        s.forEachIndexed { i, n ->
            val d = from.plusDays(i.toLong()); val bar = if (n == 0L) 0.dp else maxOf(6.dp, h * (n.toFloat() / max)); val round = RoundedCornerShape(10.dp)
            Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { pick(i) }
                .clearAndSetSemantics { contentDescription = "${d.format(DAYFULL)}, Nrs. ${whole(n)}"; selected = day == i }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(h).background(Slot, round), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth().height(bar).background(OnBrand.copy(alpha = if (i == lit) 0.95f else 0.45f), round)) }
                Text(if (i == 6) "Today" else d.format(DAY3), Modifier.padding(top = 8.dp), style = Sub.copy(color = OnBrand), maxLines = 1, softWrap = false)
            }
        }
    }
}

internal fun title(t: Txn) = if (t.pair != 0L) "${t.acct} to ${Store.ledger.rows[t.pair]?.acct}" else t.name
internal fun sign(t: Txn) = if (t.cat == "Transfer" || t.dir == 0) "" else if (t.dir > 0) "+" else "−"

@Composable private fun Activity(today: LocalDate, ask: (Ask) -> Unit) {
    var f by rememberSaveable { mutableStateOf("All") }
    val l = Store.ledger.visible().filter { when (f) { "Spending" -> it.spend; "Friends" -> it.cat in FRIEND || it.shares.isNotEmpty(); "Income" -> it.cat == "Income"; else -> true } }
    LongScreen("Activity", add = { ask(Ask.Add(false)) }) {
        item { Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { listOf("All", "Spending", "Friends", "Income").forEach { x -> Chip(x, x == f) { f = x } } } }
        if (l.isEmpty()) item { Text("Nothing here yet.", style = Lab) }
        l.groupBy { it.date }.forEach { (d, rows) ->
            val out = rows.filter { it.spend }.sumOf { it.mine }
            item { Split(dayName(d, today), if (out > 0) "−" + full(out) else "") }
            item { ListCard {
                rows.forEach { t ->
                    val time = if (t.minute >= 0) " · " + clock(t.minute) else ""
                    val sub = if (t.shares.isNotEmpty()) (listOf(t.cat to t.mine) + t.shares.toList()).joinToString(" · ") { (n, p) -> "$n ${plain(p)}" } + (if (t.note.isNotBlank()) " · " + t.note else "")
                        else if (t.what.isNotBlank()) "Paid back for ${t.what}" + (if (t.note.isNotBlank()) " · " + t.note else "")
                        else if (t.cat in LOAN && t.note.isNotBlank()) "${t.cat} · ${t.note}"
                        else (if (t.cat == null) "Tap to sort" else t.cat) + " · " + (if (t.pair != 0L) "Your own accounts" else t.acct) + time + (if (t.note.isNotBlank()) " · " + t.note else "")
                    PayRow(t, sub, ask)
                }
            } }
        }
    }
}

@Composable private fun Trends(today: LocalDate, ask: (Ask) -> Unit) {
    val all = Store.ledger.visible()
    fun week(n: Int) = today.minusDays(7L * n + 6)..today.minusDays(7L * n)
    val w = (3 downTo 0).map { n -> val l = all.filter { it.date in week(n) }; Triple(week(n).start, l.filter { it.cat == "Income" }.sumOf { it.mine }, l.filter { it.spend }.sumOf { it.mine }) }
    val income = w.sumOf { it.second }; val spent = w.sumOf { it.third }
    fun groups(n: Int) = all.filter { it.spend && it.date in week(n) }.groupBy { CATS[it.kind ?: UNSORTED]?.group ?: "Other" }.mapValues { (_, l) -> l.sumOf { it.mine } }
    val went = all.filter { it.spend && it.date in week(0) }.groupBy { it.kind ?: UNSORTED }.mapValues { (_, l) -> l.sumOf { it.mine } }.toList().sortedByDescending { it.second }
    val now = groups(0); val prev = groups(1); val had = all.any { it.date in week(1) }
    HeroScreen("Trends", spent, "Spent in the last 4 weeks", listOf(Fig(whole(income), "Income"), Fig(minus(income - spent) + whole(income - spent), "Kept")), add = { ask(Ask.Add(false)) }, chart = { Weeks(w) }) {
        if (went.isNotEmpty()) Box24(pad = 0.dp) {
            Text("Where it went in 7 days", Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp), style = Title)
            went.forEach { (cat, n) ->
                Item({ CatIcon(cat) }, cat, null, 20.dp, below = {
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).background(Line, CircleShape)) { Box(Modifier.fillMaxWidth(n.toFloat() / went[0].second).height(4.dp).background(Meter, CircleShape)) }
                }) { Text(whole(n), style = Amt) }
            }
            Spacer(Modifier.height(16.dp))
        }
        Box24(pad = 0.dp) {
            Text("Compared with last week", Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp), style = Title)
            if (now.isEmpty()) Text("Nothing spent yet.", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = Lab)
            now.toList().sortedByDescending { it.second }.forEach { (g, n) ->
                val d = n - (prev[g] ?: 0)
                Item({ CatIcon(GROUP_ICON[g] ?: g) }, g, if (!had) "No data for last week" else if (prev[g] == null) "None last week" else if (d == 0L) "Same as last week" else "${if (d > 0) "Up" else "Down"} Nrs. ${full(d)}", 20.dp) { Text(full(n), style = Amt) }
            }
            Spacer(Modifier.height(16.dp))
        }
        Foot("Loans and transfers are left out.")
    }
}

/** Each week's start, money in and money out. */
@Composable private fun Weeks(w: List<Triple<LocalDate, Long, Long>>) = Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
    val max = w.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1); val small = Sub.copy(color = OnBrand); val inn = OnBrand; val out = OnBrand.copy(alpha = 0.42f)
    Row {
        w.forEach { (d, a, b) ->
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Week from ${d.format(DM)}: in Nrs. ${whole(a)}, out Nrs. ${whole(b)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.height(116.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
                    listOf(a to inn, b to out).forEach { (n, col) ->
                        Column(Modifier.width(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (n > 0) Text(short(n), Modifier.wrapContentWidth(unbounded = true).padding(bottom = 2.dp), style = small, maxLines = 1, softWrap = false)
                            Box(Modifier.fillMaxWidth().height(if (n == 0L) 0.dp else maxOf(2.dp, 96.dp * (n.toFloat() / max))).background(col, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(out)); Text(d.format(DM), Modifier.padding(top = 8.dp), style = small)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf("In" to inn, "Out" to out).forEach { (l, col) -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).background(col, CircleShape)); Spacer(Modifier.width(6.dp)); Text(l, style = small) } }
    }
}

@Composable private fun Friends(open: (String) -> Unit, ask: (Ask) -> Unit) {
    val f = Store.ledger.friends(); val net = f.values.sum()
    val seen = Store.ledger.visible()
    val n = f.values.count { it != 0L }; val people = if (n == 1) "1 person" else "$n people"
    HeroScreen("Friends", kotlin.math.abs(net), if (n == 0) "Nobody owes anything" else (if (net < 0) "You owe overall" else "Owed to you overall") + ", across $people",
        listOf(Fig(whole(f.values.filter { it > 0 }.sum()), "They owe you"), Fig(whole(-f.values.filter { it < 0 }.sum()), "You owe them")), add = { ask(Ask.Add(true)) }) {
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

@Composable private fun Friend(who: String, back: () -> Unit, ask: (Ask) -> Unit) {
    val l = Store.ledger.history(who); val owed = Store.ledger.friends()[who] ?: 0
    // The last entry was removed or moved to another friend.
    if (l.isEmpty()) { LaunchedEffect(Unit) { back() }; return }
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

private fun minus(p: Long) = if (p < 0) "−" else ""

/** Asks once for the fingerprint that unlocks saved passwords, when one of these accounts has one to use. */
internal fun update(c: Context, l: List<String>) {
    if (BuildConfig.PASSWORDS && Store.signsIn && l.any { it in Store.vaultHas && !Store.bad(it) }) Vault.open(c, "Unlock saved passwords") { Sync.start(l, it) } else Sync.start(l)
}

/** Before a run: when each account was last read. After it: what was found. */
@Composable private fun Update(today: LocalDate, reader: Boolean, go: (String) -> Unit, ask: (Ask) -> Unit) {
    val out = Sync.outcomes; val todo = Store.ledger.unsorted(); val c = LocalContext.current; val own = Store.linked
    val pw = BuildConfig.PASSWORDS && Store.signsIn
    fun begin(l: List<String>) { if (reader) update(c, l) else go("setup") }
    fun leave() { if (!Sync.running) out.clear(); go("home") }
    BackHandler(onBack = ::leave)
    Screen("Update accounts", back = ::leave) {
        if (!reader) Alert(R.drawable.visibility, "Screen reading is off", "Turn it on to update accounts") { go("setup") }
        if (own.isEmpty()) {
            LinkFirst { go("link") }
            if (BuildConfig.PASSWORDS && Store.vaultHas.isNotEmpty()) Btn("Turn off and delete passwords", false, color = Bad) { ask(Ask.Wipe) }
            return@Screen
        }
        if (out.isNotEmpty()) Box24 {
            Text("New payments", style = Lab); Text("${out.values.sumOf { it.fresh }}", style = num(48, 56)); Text("${out.values.count { it.ok }} of ${out.size} account${if (out.size == 1) "" else "s"} updated", style = Sub)
        } else Split("Your accounts", "")
        ListCard {
            own.forEach { a ->
                val o = out[a]
                val sub = o?.text ?: if (pw && Store.bad(a)) "Didn't sign in last time. Enter the password again" else if (Store.lastRead(a) != null && Store.ledger.gaps(a) > 0) "Payments skipped. Open it and scroll slowly" else lastRead(listOf(a), today)
                Item({ if (o == null) Letter(a) else { val p = if (o.ok) Good else Warn; Disc(p.first) { Ic(if (o.ok) R.drawable.check else R.drawable.warning, p.second, 20.dp) } } },
                    a, sub, onClick = { if (o?.ok == false) begin(listOf(a)) else ask(Ask.Account(a)) }) { IconBtn(R.drawable.sync, "Update $a", Acc) { begin(listOf(a)) } }
            }
            if (out.isEmpty()) LinkRow { go("link") }
        }
        if (out.isEmpty()) {
            Btn(if (own.size == 1) "Update ${own[0]}" else "Update all ${own.size}", enabled = reader) { begin(own) }
            ListCard {
                if (BuildConfig.PASSWORDS) Item({ Disc(Info.first) { Ic(if (pw) R.drawable.key else R.drawable.fingerprint, Info.second, 20.dp) } }, "Sign in with", if (pw) "Saved passwords" else "Fingerprint, in each app", onClick = { ask(Ask.SignIn) }) { Ic(R.drawable.chevron_right) }
                Item({ Disc(Info.first) { Ic(R.drawable.upload_file, Info.second, 20.dp) } }, "Import statements", "Add files you downloaded", onClick = { go("import") }) { Ic(R.drawable.chevron_right) }
            }
        } else Column {
            if (todo.isNotEmpty()) Btn(if (todo.size == 1) "Sort 1 payment" else "Sort ${todo.size} payments") { ask(Ask.Queue(todo.map { it.id })) }
            Btn("Done", todo.isEmpty(), onClick = ::leave)
        }
    }
}

@Composable private fun Danger(back: () -> Unit, add: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    Screen("Saved passwords", back = back) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Disc(Bad) { Ic(R.drawable.warning, OnBad, 20.dp) }
            Column { Text("This puts your money at risk", style = Title.copy(color = Bad)); Text("If someone gets past this phone's lock or Dhukuti's, they could sign in to your banks.", style = Sub) }
        }
        ListCard {
            listOf(Triple(R.drawable.account_balance_f, "Your bank may not refund you", "Saving your password may break its terms"), Triple(R.drawable.key, "Locked with your fingerprint", "Passwords stay encrypted on this phone"),
                Triple(R.drawable.visibility, "Reads only", "Never enters a transaction PIN or a code sent to you"), Triple(R.drawable.hourglass_empty, "One try for each app", "A wrong password stops it, so you aren't locked out"))
                .forEach { (i, n, s) -> Item({ Disc(Line) { Ic(i, Ink2, 20.dp) } }, n, s) }
        }
        Row(Modifier.fillMaxWidth().toggleable(sure, role = Role.Switch) { sure = it }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("I understand the risk", Modifier.weight(1f), style = Name); Switch(sure, null) }
        Column { Btn("Add passwords", enabled = sure, onClick = add); Btn("Use fingerprint instead", false, onClick = back) }
    }
}

@Composable private fun LoginSheet(acct: String, close: () -> Unit) = Bottom(close, secret = true) {
    val c = LocalContext.current; var v by remember { mutableStateOf("") }; var show by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("$acct password", style = Head); Text("The one you sign in with, not your transaction PIN", style = Sub) }
    OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), textStyle = Name, singleLine = true, label = { Text("Password", fontFamily = Gs) }, visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { IconBtn(if (show) R.drawable.visibility_off else R.drawable.visibility, if (show) "Hide password" else "Show password") { show = !show } }, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password))
    Text("Without one, we wait for your fingerprint", style = Sub)
    Column { Btn("Save", enabled = v.isNotEmpty()) { Vault.save(c, acct, v, close) }; Btn("Cancel", false, onClick = close) }
}

@Composable private fun WipeSheet(close: () -> Unit) = Bottom(close) {
    Text("Delete saved passwords?", style = Head)
    Text("This deletes every saved password: ${Store.vaultHas.sorted().joinToString(", ")}. They can't be brought back, so you'd have to enter them again. Dhukuti will wait for your fingerprint in each app instead.", style = Lab)
    Column { Btn("Cancel", onClick = close); Btn("Delete passwords", false, color = Bad) { Vault.clear(); Store.setSignsIn(false); close() } }
}

@Composable private fun Accounts(today: LocalDate, back: () -> Unit, link: () -> Unit, ask: (Ask) -> Unit) {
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

@Composable private fun BalanceSheet(acct: String, close: () -> Unit) = AmountSheet("$acct balance", "Balance in Nrs.", "",
    if (Store.importing) "Dhukuti has no statement from $acct, so enter the balance you see in its app." else if (acct == GIME) "Dhukuti reads this from Global IME's home page when amounts are showing. If it's hidden or wrong, enter it here." else "No balance has been read from $acct yet. Enter it here, or open its statement.", close) { Store.type(acct, it) }

@Composable private fun KeepSheet(acct: String, close: () -> Unit) = AmountSheet("Keep in $acct", "Amount to keep in Nrs.", plain(Store.keep(acct)).replace(",", ""),
    "Dhukuti takes this off $acct's balance and your total. Enter 0 to count the whole balance.", close) { Store.setKeep(acct, it) }

@Composable private fun AmountSheet(title: String, hint: String, start: String, about: String, close: () -> Unit, save: (Long) -> Unit) = Bottom(close) {
    var v by remember { mutableStateOf(start) }; val p = typed(v)
    Text(title, style = Head)
    Field(v, { v = it }, hint, KeyboardType.Decimal)
    Text(about, style = Sub)
    Column { Btn("Save", enabled = p != null) { save(p!!); close() }; Btn("Cancel", false, onClick = close) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun Bottom(close: () -> Unit, secret: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(close, Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(true), containerColor = Card, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000), properties = ModalBottomSheetProperties(if (secret) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 20.dp).size(32.dp, 4.dp).background(Outline, CircleShape)) }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), content = content)
    }

@Composable private fun Sheet(a: Ask, today: LocalDate, set: (Ask?) -> Unit) {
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
    Bottom({ set(null) }) {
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
        Column {
            val parts = parts()
            val over = parts.values.sum() > total
            if (over) Text(tooMuch(total), Modifier.padding(bottom = 12.dp), style = Sub.copy(color = Bad))
            if (pick == "Paid back") Btn("Next", enabled = friend.isNotBlank()) { paid = true }
            else Btn("Save", enabled = pick != null && (!loan || friend.isNotBlank()) && (!must || note.isNotBlank()) && (t != null && !edit || p > 0) && !over) {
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

@Composable private fun BackSave(ready: Boolean, back: () -> Unit, save: () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Btn("Back", modifier = Modifier.weight(1f), quiet = true, onClick = back); Btn("Save", enabled = ready, modifier = Modifier.weight(1f), onClick = save)
}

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
