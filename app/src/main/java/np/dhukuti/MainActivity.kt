package np.dhukuti

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        window.isNavigationBarContrastEnforced = false
        setContent {
            MaterialTheme(darkColorScheme(primary = Pri, onPrimary = OnPri, surface = Card, background = Bg, onSurface = Ink, onSurfaceVariant = Ink2, outline = Outline, surfaceContainerHighest = Line)) { Main(resumed, demoScreen(intent)) }
        }
    }
    override fun onResume() { super.onResume(); resumed++ }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    /** Files shared from another app. Android copies them into the clip data for one file and for many. */
    private fun take(i: Intent) {
        if (!CAN_IMPORT || i.action != Intent.ACTION_SEND && i.action != Intent.ACTION_SEND_MULTIPLE) return
        i.clipData?.let { l -> Import.shared = (0 until l.itemCount).mapNotNull { l.getItemAt(it).uri }.filter { it.scheme == "content" } }
    }
}

internal fun openPage(c: Context, vararg i: Intent) { if (i.none { runCatching { c.startActivity(it) }.isSuccess }) Toast.makeText(c, "Could not open that page", Toast.LENGTH_SHORT).show() }
internal fun openAutostart(c: Context) = openPage(c, Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
internal fun openApp(c: Context, acct: String) = c.packageManager.getLaunchIntentForPackage(APPS.entries.first { it.value == acct }.key)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } ?: Toast.makeText(c, "$acct is not installed", Toast.LENGTH_SHORT).show()
internal fun lastRead(it: LocalDateTime, today: LocalDate) = "Last read ${dayName(it.toLocalDate(), today).replaceFirstChar(Char::lowercase)}, ${clock(it.hour * 60 + it.minute)}"

private fun on(c: Context, setting: String, service: Class<*>) =
    Settings.Secure.getString(c.contentResolver, setting).orEmpty().split(":").any { ComponentName.unflattenFromString(it) == ComponentName(c, service) }

/** Xiaomi keeps Autostart as its own app-op, 10008, which has no public API. Anything but a clear "allowed" counts as off. */
private fun autostart(c: Context) = runCatching {
    AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.java, Int::class.java, String::class.java)
        .invoke(c.getSystemService(AppOpsManager::class.java), 10008, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

private fun typed(s: String) = s.trim().takeIf { Regex("""[\d,]{1,12}(\.\d{1,2})?""").matches(it) }?.let(::paisa)

/** What the sheet is doing: sorting one payment, working through the unsorted ones, or adding by hand. */
private sealed interface Ask { data class One(val id: Long, val split: Boolean = false) : Ask; data class Queue(val ids: List<Long>, val at: Int = 0, val notes: Boolean = false) : Ask; data class Add(val friends: Boolean, val friend: String = "") : Ask; data class Balance(val acct: String) : Ask; data class Keep(val acct: String) : Ask; data class Login(val acct: String) : Ask; data class Guide(val acct: String) : Ask; data object Stop : Ask }

@Composable private fun Main(resumed: Int, start: String?) {
    val c = LocalContext.current
    val reader = remember(resumed) { on(c, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, ScreenReader::class.java) }
    val bell = remember(resumed) { on(c, "enabled_notification_listeners", EsewaListener::class.java) }
    val auto = remember(resumed) { autostart(c) }
    val today = remember(resumed, Store.tick) { LocalDate.now() }
    var tab by rememberSaveable { mutableStateOf(start?.takeIf { it != "ask" && it != "split" } ?: if (Store.undecided || !BuildConfig.CHOICE && Store.ledger.rows.isEmpty()) "setup" else "home") }
    // Where Back leads from the pages that both Home and Settings open.
    var up by rememberSaveable { mutableStateOf("home") }
    var ask by remember { mutableStateOf<Ask?>(when (start) { "ask" -> Ask.Queue(Store.ledger.unsorted().map { it.id }); "split" -> Ask.One(Store.ledger.visible().first { it.shares.isNotEmpty() }.id, true); else -> if (Store.askNotes) Ask.Queue(Store.noteless(), notes = true) else null }) }
    LaunchedEffect(Unit) { Store.askNotes = false }
    var who by rememberSaveable { mutableStateOf("") }
    var file by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun open(l: List<Uri>) { if (l.isNotEmpty()) scope.launch { Import.open(c, l); ask = null; tab = "check" } }
    // Any kind of file can be chosen: file managers label old Excel files in different ways, and a wrong one gets a clear answer.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { open(it) }
    val choose = { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { Toast.makeText(c, "Could not open your files", Toast.LENGTH_SHORT).show() }; Unit }
    LaunchedEffect(Import.shared) { val l = Import.shared; if (l.isNotEmpty()) { Import.shared = emptyList(); open(l) } }
    // Android closed the app in between, so the chosen files are gone.
    if (tab in listOf("check", "rows", "done") && Import.files.isEmpty()) tab = "import"
    BackHandler(tab != "home") { tab = when (tab) { "friend" -> "friends"; "danger" -> "sync"; "rows" -> "check"; "check" -> "import"; "sync", "import" -> up; "source" -> "setup"; "terms" -> if (Store.undecided) "setup" else "source"; "first" -> "setup"; else -> "home" } }
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Box(Modifier.weight(1f)) {
            key(tab) {
                when (tab) {
                    "home" -> Home(today, reader, { up = "home"; tab = it }) { ask = it }
                    "activity" -> Activity(today) { ask = it }
                    "trends" -> Trends(today)
                    "friends" -> Friends({ who = it; tab = "friend" }) { ask = it }
                    "friend" -> Friend(who, { tab = "friends" }) { ask = it }
                    "sync" -> Update(today, reader, { tab = if (it == "home") up else it }) { ask = it }
                    "danger" -> if (BuildConfig.PASSWORDS) Danger({ tab = "sync" }) { Store.setSignsIn(true); tab = "sync"; ask = Ask.Login(SID) }
                    "accounts" -> Accounts(today, { tab = "home" }) { ask = it }
                    "import" -> ImportAgain(today, { tab = up }, choose) { ask = Ask.Guide(it) }
                    "check" -> ImportCheck({ tab = "import" }, choose, { file = it; tab = "rows" }) { Import.save(); tab = if (Import.added.isEmpty()) "home" else "done" }
                    "rows" -> Import.files.getOrNull(file)?.takeIf { it.stmt != null }?.let { ImportRows(it, today) { tab = "check" } }
                    "done" -> ImportDone({ tab = "home" }) { tab = "home"; ask = Ask.Queue(it) }
                    "terms" -> Terms({ tab = if (Store.undecided) "setup" else "source" }) { setImporting(c, false); tab = "setup"; openPage(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    "source" -> Source({ tab = "setup" }) { if (it) ask = Ask.Stop else tab = "terms" }
                    else -> if (BuildConfig.IMPORT_ONLY || tab == "first") ImportFirst(today, choose, { ask = Ask.Guide(it) }) { tab = "home" }
                    else if (Store.undecided) Choose { if (it) { setImporting(c, true); tab = "first" } else tab = "terms" }
                    else if (BuildConfig.CHOICE) SettingsPage(today, reader, bell, auto, { tab = "home" }, { up = "setup"; tab = it }) { ask = Ask.Guide(ESEWA) }
                    else Setup(today, reader, bell, auto) { tab = "home" }
                }
            }
        }
        if (tab !in listOf("setup", "first", "terms", "source")) Tabs(tab) { tab = it } else Spacer(Modifier.navigationBarsPadding())
    }
    ask?.let { a -> key(a) { when (a) { is Ask.Balance -> BalanceSheet(a.acct) { ask = null }; is Ask.Keep -> KeepSheet(a.acct) { ask = null }; is Ask.Guide -> GuideSheet(a.acct) { ask = null }; is Ask.Stop -> StopSheet({ ask = null }) { setImporting(c, true); ask = null; tab = "setup" }; is Ask.Login -> if (BuildConfig.PASSWORDS) LoginSheet(a.acct) { ask = null }; else -> Sheet(a, today) { ask = it } } } }
}

@Composable private fun Tabs(now: String, go: (String) -> Unit) = Row(Modifier.fillMaxWidth().background(Card).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 12.dp)) {
    listOf(Triple("home", "Home", R.drawable.home to R.drawable.home_f), Triple("activity", "Activity", R.drawable.receipt_long to R.drawable.receipt_long_f),
        Triple("trends", "Trends", R.drawable.bar_chart to R.drawable.bar_chart), Triple("friends", "Friends", R.drawable.group to R.drawable.group_f)).forEach { (k, l, i) ->
        val on = k == now || k == "home" && now in listOf("accounts", "sync", "danger", "import", "check", "rows", "done") || k == "friends" && now == "friend"
        Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { go(k) }.semantics { selected = on }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp, 32.dp).background(if (on) Pill else Color.Transparent, CircleShape), Alignment.Center) { Ic(if (on) i.second else i.first, if (on) OnPill else Ink2) }
            Text(l, style = Tiny.copy(color = if (on) Ink else Ink2))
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
    Screen("Dhukuti", { if (Store.importing) IconBtn(R.drawable.upload_file, "Import statements") { go("import") } else IconBtn(R.drawable.sync, "Update accounts") { go("sync") }; Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { go("setup") }.semantics { contentDescription = "Settings" }, Alignment.Center) { Disc(Pill, 32.dp) { Ic(R.drawable.savings_f, Color.White, 20.dp) } } }) {
        if (Store.importing) {
            if (IMPORTS.keys.all { Store.upto(it) == null }) Alert(R.drawable.upload_file, "Import your first statement", "See where your money goes") { go("import") }
            else late(today)?.let { (a, n) -> Alert(R.drawable.upload_file, "$a is $n days behind", "Import its statement to catch up") { go("import") } }
        } else if (!reader) Alert(R.drawable.visibility, "Screen reading is off", "Turn it on to save new payments") { go("setup") }
        if (todo.isNotEmpty()) Alert(R.drawable.question_mark, if (todo.size == 1) "1 payment to sort" else "${todo.size} payments to sort",
            "Nrs. ${whole(todo.sumOf { it.mine })} " + if (todo.all { it.date == today }) "from today" else "in total") { ask(Ask.Queue(todo.map { it.id })) }
        val bare = Store.noteless()
        if (bare.isNotEmpty()) Alert(R.drawable.handshake_f, if (bare.size == 1) "1 loan needs a note" else "${bare.size} loans need a note", "Add what each one was for") { ask(Ask.Queue(bare, notes = true)) }
        Box24 {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(day?.let { "Spent on " + from.plusDays(it.toLong()).format(DAYFULL) } ?: "Spent in the last 7 days", style = Lab); Text("Daily average", style = Lab)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Box(Modifier.alignByBaseline()) { Hero(shown.sumOf { it.mine }) }
                Box(Modifier.alignByBaseline()) { Money(whole(spend.sumOf { it.mine } / 7), num(24, 32), 13, 4.dp) }
            }
            Days(spend, from, day) { day = if (day == it) null else it }
        }
        val bal = APPS.values.mapNotNull(Store::free)
        ListCard {
            Item({ Disc(CATS.getValue("Tea").bg) { Ic(R.drawable.account_balance_f, CATS.getValue("Tea").fg, 20.dp) } }, "Total balance", if (bal.size == APPS.size) "${bal.size} accounts" else "${bal.size} of ${APPS.size} accounts", onClick = { go("accounts") }) {
                if (bal.isNotEmpty()) Text(minus(bal.sum()) + whole(bal.sum()), style = Amt); Ic(R.drawable.chevron_right)
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) {
            Box24(Modifier.weight(1f), 16.dp) { Stat("Income", all.filter { it.cat == "Income" }.sumOf { it.mine }, "Last 7 days") }
            Box24(Modifier.weight(1f), 16.dp, { go("friends") }) { Stat("Friends owe you", owed.sum(), if (owed.size == 1) "1 person" else "${owed.size} people") }
        }
        Box24(pad = 0.dp) {
            Text("Where it went", Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp), style = Title)
            val g = shown.groupBy { it.kind ?: UNSORTED }.mapValues { (_, l) -> l.sumOf { it.mine } }.toList().sortedByDescending { it.second }
            if (g.isEmpty()) Text(if (day == null) "Nothing spent yet." else "Nothing spent this day.", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = Lab)
            g.forEach { (cat, n) ->
                Item({ CatIcon(cat) }, cat, null, 20.dp, below = {
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).background(Line, CircleShape)) { Box(Modifier.fillMaxWidth(n.toFloat() / g[0].second).height(4.dp).background(Blue, CircleShape)) }
                }) { Text(whole(n), style = Amt) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable private fun Stat(l: String, p: Long, s: String) {
    Text(l, style = Lab, maxLines = 1)
    Box(Modifier.padding(vertical = 4.dp)) { Money(whole(p), if (p >= 10_000_000) num(20, 32) else num(24, 32), 13, 4.dp) }
    Text(s, style = Sub)
}

@Composable private fun Days(spend: List<Txn>, from: LocalDate, day: Int?, pick: (Int) -> Unit) {
    val s = (0..6).map { d -> spend.filter { it.date == from.plusDays(d.toLong()) }.sumOf { it.mine } }
    val max = s.max(); val lit = day ?: if (max > 0) s.indexOf(max) else -1; val h = 132.dp
    Row(Modifier.padding(top = 14.dp).fillMaxWidth()) {
        s.forEachIndexed { i, n ->
            val on = i == lit; val d = from.plusDays(i.toLong()); val bar = if (n == 0L) 0.dp else maxOf(8.dp, h * (n.toFloat() / max))
            Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { pick(i) }
                .clearAndSetSemantics { contentDescription = "${d.format(DAYFULL)}, Nrs. ${whole(n)}"; selected = day == i }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(h + 30.dp).fillMaxWidth(), Alignment.BottomCenter) {
                    Box(Modifier.size(30.dp, h).background(Track, RoundedCornerShape(10.dp)))
                    Box(Modifier.size(30.dp, bar).background(if (on) BarOn else BarOff, RoundedCornerShape(10.dp)))
                    if (on) Box(Modifier.padding(bottom = bar + 6.dp).wrapContentWidth(unbounded = true).height(24.dp).background(Ink, CircleShape).padding(horizontal = 8.dp), Alignment.Center) {
                        Text(whole(n), style = num(13, 16, c = Bg), maxLines = 1, softWrap = false)
                    }
                }
                Text(if (i == 6) "Today" else d.format(DAY3), Modifier.padding(top = 8.dp), style = if (on) Tiny.copy(color = Ink) else Sub, maxLines = 1)
            }
        }
    }
}

internal fun title(t: Txn) = if (t.pair != 0L) "${t.acct} to ${Store.ledger.rows[t.pair]?.acct}" else t.name
internal fun sign(t: Txn) = if (t.cat == "Transfer" || t.dir == 0) "" else if (t.dir > 0) "+" else "−"

@Composable private fun Activity(today: LocalDate, ask: (Ask) -> Unit) {
    var f by rememberSaveable { mutableStateOf("All") }
    val l = Store.ledger.visible().filter { when (f) { "Spending" -> it.spend; "Friends" -> it.cat in FRIEND || it.shares.isNotEmpty(); "Income" -> it.cat == "Income"; else -> true } }
    LongScreen("Activity", { IconBtn(R.drawable.add, "Add a cash payment") { ask(Ask.Add(false)) } }) {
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
                    Item({ CatIcon(t.cat ?: UNSORTED) }, title(t), sub, onClick = { ask(Ask.One(t.id)) }) {
                        Text(sign(t) + full(t.paisa), style = Amt.copy(color = if (sign(t) == "+") GreenT else Ink), maxLines = 1)
                    }
                }
            } }
        }
    }
}

@Composable private fun Trends(today: LocalDate) {
    val all = Store.ledger.visible()
    fun week(n: Int) = today.minusDays(7L * n + 6)..today.minusDays(7L * n)
    val w = (3 downTo 0).map { n -> val l = all.filter { it.date in week(n) }; Triple(week(n).start, l.filter { it.cat == "Income" }.sumOf { it.mine }, l.filter { it.spend }.sumOf { it.mine }) }
    val max = w.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1)
    fun groups(n: Int) = all.filter { it.spend && it.date in week(n) }.groupBy { CATS[it.kind ?: UNSORTED]?.group ?: "Other" }.mapValues { (_, l) -> l.sumOf { it.mine } }
    val now = groups(0); val prev = groups(1); val had = all.any { it.date in week(1) }
    Screen("Trends") {
        Box24 {
            Text("Money in and out", style = Title); Text("Nrs., by week. Friends and transfers left out.", style = Sub)
            Row(Modifier.padding(top = 20.dp)) {
                w.forEach { (d, inn, out) ->
                    Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Week from ${d.format(DM)}: in Nrs. ${whole(inn)}, out Nrs. ${whole(out)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.height(150.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
                            listOf(inn to GreenT, out to BarOn).forEach { (n, col) ->
                                Column(Modifier.width(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (n > 0) Text(short(n), Modifier.wrapContentWidth(unbounded = true).padding(bottom = 2.dp), style = Sub, maxLines = 1, softWrap = false)
                                    Box(Modifier.fillMaxWidth().height(if (n == 0L) 0.dp else maxOf(2.dp, 120.dp * (n.toFloat() / max))).background(col, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)))
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Line)); Text(d.format(DM), Modifier.padding(top = 8.dp), style = Sub)
                    }
                }
            }
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(16.dp)) {
                listOf("In" to GreenT, "Out" to BarOn).forEach { (l, col) -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).background(col, CircleShape)); Spacer(Modifier.width(6.dp)); Text(l, style = Sub.copy(color = Ink2)) } }
            }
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
    }
}

@Composable private fun Friends(open: (String) -> Unit, ask: (Ask) -> Unit) {
    val f = Store.ledger.friends(); val net = f.values.sum()
    val seen = Store.ledger.visible()
    Screen("Friends", { IconBtn(R.drawable.add, "Add a loan") { ask(Ask.Add(true)) } }) {
        Box24 { Text(if (net < 0) "Overall, you owe" else "Overall, you're owed", style = Lab); Hero(kotlin.math.abs(net)) }
        listOf("They owe you" to f.filter { it.value > 0 }, "You owe them" to f.filter { it.value < 0 }).forEach { (h, l) ->
            if (l.isNotEmpty()) {
                Split(h, full(l.values.sum()))
                ListCard {
                    l.toList().sortedByDescending { kotlin.math.abs(it.second) }.forEach { (n, p) ->
                        val why = Store.ledger.reason(n, p); val t = why ?: seen.first { it.cat in FRIEND && it.friend == n && it.what.isBlank() || n in it.shares }; val amt = full(t.paisa) + " "; val on = "on " + t.date.format(DM)
                        val sub = if (why != null) "${why.note} · ${why.date.format(DM)}" else if (n in t.shares) "${t.name}, ${t.date.format(DM)}" else when (t.cat) { "Lent" -> "You lent $amt$on"; "Got back" -> "Paid you $amt$on"; "Borrowed" -> "You borrowed $amt$on"; else -> "You paid back $amt$on" }
                        Item({ Disc(Line) { Text(n.take(1).uppercase(), style = Title) } }, n, sub, onClick = { open(n) }) { Text(full(p), style = Amt) }
                    }
                }
            }
        }
        Foot(if (f.isEmpty()) "Sort a payment as Lent or Paid back, or tap + to add a loan." else "Loans don't count as spending or income.")
    }
}

@Composable private fun Friend(who: String, back: () -> Unit, ask: (Ask) -> Unit) {
    val l = Store.ledger.history(who); val owed = Store.ledger.friends()[who] ?: 0
    // The last entry was removed or moved to another friend.
    if (l.isEmpty()) { LaunchedEffect(Unit) { back() }; return }
    Screen(who, { IconBtn(R.drawable.add, "Add a loan") { ask(Ask.Add(true, who)) } }, back) {
        Box24 { Text(if (owed > 0) "$who owes you" else if (owed < 0) "You owe $who" else "All settled", style = Lab); Hero(kotlin.math.abs(owed)) }
        Split("History", "")
        ListCard {
            l.forEach { t ->
                val share = t.shares[who]
                val sub = t.note.ifBlank { if (share != null) t.name else t.what.ifBlank { t.acct } } + " · " + t.date.format(DM)
                Item({ CatIcon(t.cat ?: UNSORTED) }, if (share != null) "Split" else t.cat!!, sub, onClick = { ask(Ask.One(t.id, share != null)) }) {
                    Text(sign(t) + full(share ?: t.paisa), style = Amt.copy(color = if (sign(t) == "+") GreenT else Ink), maxLines = 1)
                }
            }
        }
    }
}

private fun minus(p: Long) = if (p < 0) "−" else ""

/** Before a run: when each app was last read. After it: what was found. */
@Composable private fun Update(today: LocalDate, reader: Boolean, go: (String) -> Unit, ask: (Ask) -> Unit) {
    val out = Sync.outcomes; val todo = Store.ledger.unsorted()
    val c = LocalContext.current; val pw = BuildConfig.PASSWORDS && Store.signsIn; val has = if (BuildConfig.PASSWORDS) Store.vaultHas else emptySet()
    fun begin(l: List<String>) { if (pw && l.any { it in has && !Store.bad(it) }) Vault.open(c, "Unlock saved passwords") { Sync.start(l, it) } else Sync.start(l) }
    fun leave() { if (!Sync.running) out.clear(); go("home") }
    BackHandler(onBack = ::leave)
    Screen("Update accounts", back = ::leave) {
        if (!reader) Alert(R.drawable.visibility, "Screen reading is off", "Turn it on to update accounts") { go("setup") }
        if (out.isNotEmpty()) Box24 {
            Text("New payments", style = Lab); Text("${out.values.sumOf { it.fresh }}", style = num(48, 56)); Text("${out.values.count { it.ok }} of ${out.size} account${if (out.size == 1) "" else "s"} updated", style = Sub)
        }
        if (out.isEmpty()) {
            if (BuildConfig.PASSWORDS) ListCard {
                @Composable fun mode(icon: Int, p: Pair<Color, Color>, n: String, s: String, on: Boolean, pick: () -> Unit) =
                    Item({ Disc(p.first) { Ic(icon, p.second, 20.dp) } }, n, s, onClick = pick) { Radio(on) }
                mode(R.drawable.fingerprint, Info, "Fingerprint", "You touch the sensor for each app", !pw) { Store.setSignsIn(false) }
                mode(R.drawable.key, CATS.getValue(UNSORTED).let { it.bg to it.fg }, "Saved passwords", "Dangerous. Dhukuti signs in for you", pw) { if (has.isEmpty()) go("danger") else Store.setSignsIn(true) }
            }
            Text("Accounts", Modifier.padding(start = 4.dp, top = 4.dp), style = LabM)
        }
        ListCard {
            APPS.values.forEach { a ->
                val o = out[a]; val edit = o == null && pw && a in CAN_SIGN_IN
                // Settings has no list of apps in this build, so this one opens them and says what was skipped.
                val opens = BuildConfig.CHOICE && o == null; val skipped = opens && Store.lastRead(a) != null && Store.ledger.gaps(a) > 0
                val sub = o?.text ?: (if (!pw) null else if (!edit) "Fingerprint only, its PIN also pays" else if (a !in has) "No password, waits for your fingerprint" else if (Store.bad(a)) "Didn't sign in last time. Enter it again" else "Password saved") ?: (if (skipped) "Payments skipped. Tap and scroll slowly" else null) ?: Store.lastRead(a)?.let { lastRead(it, today) } ?: "Not read yet"
                Item({ if (o == null) Disc(Line) { Text(a.take(1), style = Title) } else { val p = if (o.ok) Good else CATS.getValue(UNSORTED).let { it.bg to it.fg }; Disc(p.first) { Ic(if (o.ok) R.drawable.check else R.drawable.warning, p.second, 20.dp) } } },
                    a, sub, onClick = if (edit) ({ ask(Ask.Login(a)) }) else if (o != null && !o.ok && reader) ({ begin(listOf(a)) }) else if (opens) ({ openApp(c, a) }) else null) { if (edit || opens || o != null && !o.ok) Ic(R.drawable.chevron_right) }
            }
        }
        if (out.isEmpty()) {
            Column {
                Btn("Start", enabled = reader) { begin(APPS.values.toList()) }
                if (BuildConfig.CHOICE) Btn("Import statements instead", false) { go("import") }
                if (has.isNotEmpty()) Btn("Turn off and delete passwords", false, color = Bad) { Vault.clear(); Store.setSignsIn(false) }
            }
            if (has.isEmpty()) Foot("Dhukuti opens each app and waits for your fingerprint. Keep the phone unlocked.")
        } else Column {
            if (todo.isNotEmpty()) Btn(if (todo.size == 1) "Sort 1 payment" else "Sort ${todo.size} payments") { ask(Ask.Queue(todo.map { it.id })) }
            Btn("Done", todo.isEmpty(), onClick = ::leave)
        }
    }
}

@Composable private fun Danger(back: () -> Unit, add: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    Screen("Saved passwords", back = back) {
        val red = CATS.getValue(UNSORTED).bg; val on = Color(0xFFF9DEDC)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(red).padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Ic(R.drawable.warning, on)
            Column { Text("This puts your money at risk", style = Title.copy(color = on)); Text("If someone gets past this phone's lock or Dhukuti's, they could sign in to your banks.", style = Lab.copy(color = on)) }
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

@Composable private fun Accounts(today: LocalDate, back: () -> Unit, ask: (Ask) -> Unit) {
    val l = APPS.values.associateWith(Store::balance); val have = l.keys.mapNotNull(Store::free); val none = l.filterValues { it == null }.keys
    Screen("Accounts", back = back) {
        Box24 {
            Text("Total balance", style = Lab); Hero(have.sum())
            val kept = l.keys.filter { l[it] != null && Store.keep(it) > 0 }
            Text((if (kept.isEmpty()) "In ${have.size} account${if (have.size == 1) "" else "s"}" else "After keeping " + kept.joinToString(" and ") { "${plain(Store.keep(it))} in $it" }) + if (none.isEmpty()) "" else ". ${none.joinToString(" and ")} ${if (none.size == 1) "isn't" else "aren't"} included yet.", style = Sub)
        }
        ListCard {
            l.toList().sortedByDescending { it.second ?: Long.MIN_VALUE }.forEach { (a, p) ->
                fun at(d: LocalDate, m: Int) = dayName(d, today) + ", " + clock(m)
                val typed = Store.typed(a); val hand = p == null || Store.ledger.balance(a) == null
                val keep = Store.keep(a); val free = Store.free(a)
                val sub = if (p == null) "Tap to enter your balance" else if (keep > 0) "${minus(p)}${full(p)} in the bank" else if (hand) typed!!.let { at(it.date, it.minute) } else if (Store.importing) Store.upto(a)?.let { "Up to ${it.minusSeconds(1).format(DM)}" } else Store.lastRead(a)?.let { at(it.toLocalDate(), it.hour * 60 + it.minute) }
                Item({ Disc(Line) { Text(a.take(1), style = Title) } }, a, sub, onClick = if (hand) ({ ask(Ask.Balance(a)) }) else if (a == SID) ({ ask(Ask.Keep(a)) }) else null) { if (free == null) Ic(R.drawable.chevron_right) else Text(minus(free) + full(free), style = Amt) }
            }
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
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), containerColor = Card, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000), properties = ModalBottomSheetProperties(if (secret) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 20.dp).size(32.dp, 4.dp).background(Outline, CircleShape)) }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 16.dp), Arrangement.spacedBy(20.dp), content = content)
    }

@Composable private fun Setup(today: LocalDate, reader: Boolean, bell: Boolean, auto: Boolean, done: () -> Unit) {
    val c = LocalContext.current
    fun open(i: Intent) = openPage(c, i)
    Screen("Set up Dhukuti") {
        Text("Dhukuti reads payments from eSewa, Siddhartha, Nabil, Global IME and Sanima. Everything stays on this phone.", style = Name.copy(color = Ink2))
        ListCard {
            @Composable fun row(icon: Int, n: String, s: String, on: Boolean, label: String, go: () -> Unit) =
                Item({ val p = if (on) Good else Info; Disc(p.first) { Ic(if (on) R.drawable.check else icon, p.second, 20.dp) } }, n, s, minH = 80.dp) { if (on) Text("On", style = Lab) else Chip(label, false, 16.dp, Pri, onClick = go) }
            row(R.drawable.visibility, "Read bank screens", "Only statements, payment history and balances", reader, "Turn on") { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            row(R.drawable.notifications, "eSewa notifications", "Saves payments as they happen", bell, "Turn on") { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            if (Build.MANUFACTURER.equals("Xiaomi", true)) row(R.drawable.bolt, "Keep running", if (auto) "Autostart is on, so Xiaomi won't stop it" else "Turn on Autostart so Xiaomi doesn't stop it", auto, "Open") {
                openAutostart(c)
            }
        }
        Split("Get your last 7 days", "")
        ListCard {
            APPS.forEach { (pkg, a) ->
                val at = Store.lastRead(a); val gaps = Store.ledger.gaps(a); val ok = at != null && gaps == 0
                val how = when (a) { ESEWA -> "Open Statement and scroll down"; GIME -> "Open View Statement and scroll down"; else -> "Open Full Statement, then 7 Days, and scroll down" }
                val sub = when {
                    at == null -> how
                    gaps > 0 -> "Some payments were skipped. Scroll through it again, slowly"
                    else -> "Read ${dayName(at.toLocalDate(), today).replaceFirstChar(Char::lowercase)}, ${clock(at.hour * 60 + at.minute)}" + (Store.readBackTo(a)?.let { ", back to ${it.format(DM)}" } ?: "")
                }
                Item({ val p = if (ok) Good else Plain; Disc(p.first) { if (ok) Ic(R.drawable.check, p.second, 20.dp) else Text(a.take(1), style = Title.copy(color = p.second)) } }, a, sub,
                    onClick = { c.packageManager.getLaunchIntentForPackage(pkg)?.let { open(it) } ?: Toast.makeText(c, "$a is not installed", Toast.LENGTH_SHORT).show() }) { Ic(R.drawable.chevron_right) }
            }
        }
        Btn("Done", onClick = done)
    }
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
    var split by remember { mutableStateOf((a as? Ask.One)?.split == true) }
    val loan = pick in FRIEND; val must = (a as? Ask.Queue)?.notes == true && pick in LOAN
    // Null until chosen; blank is money you borrowed, which is the natural guess when you owe them.
    var what by remember { mutableStateOf(t?.takeIf { it.cat == "Paid back" }?.what) }
    var paid by remember { mutableStateOf(!edit && pick == "Paid back" && friend.isNotBlank()) }
    var sure by remember { mutableStateOf(false) }
    fun who() = friend.trim().let { f -> Store.ledger.friends().keys.firstOrNull { it.equals(f, true) } ?: f }
    val tiles = when { edit || a is Ask.Add && a.friends -> FRIEND; a is Ask.Add -> OUT_TILES - "Transfer" + COMING_IN; t!!.dir > 0 -> COMING_IN + "Transfer"; t.dir < 0 -> OUT_TILES; else -> OUT_TILES + COMING_IN }
    Bottom({ set(null) }) {
        if (edit) {
            Column { Text(if (t!!.cat in LOAN) "Edit loan" else "Edit repayment", style = Head); Text("${dayName(t.date, today)}, ${clock(t.minute)} · ${t.acct}", Modifier.padding(top = 4.dp), style = Sub) }
            Field(amount, { amount = it }, "Amount in Nrs.", KeyboardType.Decimal)
        } else if (t != null) Column {
            Text(title(t), style = Lab)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Money(plain(t.paisa), if (t.paisa >= 1_000_000) num(36, 56) else num(48, 56), 20, 6.dp) }
                if (!split && t.dir < 0 && !loan && pick != "Transfer") Chip("Split", shares.isNotEmpty(), 16.dp, Pri, R.drawable.group) { split = true }
            }
            Text(dayName(t.date, today) + (if (t.minute >= 0) ", " + clock(t.minute) else "") + " · " + t.acct + (if (t.dir > 0) " · Money in" else "") + ((a as? Ask.Queue)?.takeIf { it.ids.size > 1 }?.let { " · ${it.at + 1} of ${it.ids.size}" } ?: ""), style = Sub)
            if (t.notif && t.dir == 0) Text(t.raw, Modifier.padding(top = 12.dp), style = Lab)
        } else {
            Text(if ((a as Ask.Add).friends) "Add a loan" else "Add a cash payment", style = Head)
            Field(amount, { amount = it }, "Amount in Nrs.", KeyboardType.Decimal)
            if (!a.friends) Field(name, { name = it }, "Where or what for")
        }
        if (split && t != null) { SplitPart(t, pick, shares, { split = false }) { Store.sort(t.id, pick!!, note.trim(), "", keep, it); next() }; return@Bottom }
        if (paid) {
            val to = who()
            PaidPart(to, what ?: if ((Store.ledger.friends()[to] ?: 0) < 0) "" else null, { what = it }, note, { note = it }, t != null && !edit || p > 0, { paid = false }) { w ->
                if (edit) Store.edit(t!!.id, p, "Paid back", note.trim(), to, w)
                else if (t != null) Store.sort(t.id, "Paid back", note.trim(), to, what = w) else Store.addByHand(name.trim().ifBlank { to }, p, "Paid back", note.trim(), to, w)
                next()
            }
            return@Bottom
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tiles.chunked(4).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    r.forEach { x ->
                        val on = pick == x
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) Pill else Color.Transparent).clickable(role = Role.RadioButton) { pick = x; paid = x == "Paid back" && friend.isNotBlank() }.semantics { selected = on }.padding(vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                            CatIcon(x, 48.dp); Text(x, style = Tiny.copy(color = if (on) OnPill else Ink2), maxLines = 1)
                        }
                    }
                    repeat(4 - r.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (loan) {
            Field(friend, { friend = it }, "Friend's name")
            val known = Store.ledger.friends().keys.filter { it != friend }
            if (known.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { known.forEach { Chip(it, false) { friend = it } } }
            if (pick != "Paid back") Field(note, { note = it }, if (must) "What was it for?" else if (pick in LOAN) "What was it for? (optional)" else "Note (optional)")
        } else Field(note, { note = it }, "Note (optional)")
        if (t != null && !loan && t.dir <= 0 && t.pair == 0L && t.acct != CASH && !t.nameless) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Remember for this shop", style = Name); Text("Off for shops that sell a bit of everything", style = Sub) }
            Switch(keep, { keep = it }, Modifier.semantics { contentDescription = "Remember for this shop" })
        }
        Column {
            val parts = shares.mapNotNull { (n, s) -> typed(s)?.takeIf { it > 0 }?.let { n to it } }.toMap()
            if (pick == "Paid back") Btn("Next", enabled = friend.isNotBlank()) { paid = true }
            else Btn("Save", enabled = pick != null && (!loan || friend.isNotBlank()) && (!must || note.isNotBlank()) && (t != null && !edit || p > 0)) {
                val who = if (loan) who() else ""
                if (edit) Store.edit(t!!.id, p, pick!!, note.trim(), who)
                else if (t != null) Store.sort(t.id, pick!!, note.trim(), who, keep && !loan, if (t.dir < 0 && !loan && pick != "Transfer") parts else emptyMap()) else Store.addByHand(name.trim().ifBlank { if (loan) who else pick!! }, p, pick!!, note.trim(), who)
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
    Column { Btn("Save", enabled = ready && what != null) { save(what!!) }; Btn("Back", false, onClick = back) }
}

/** Friends' shares are typed in; yours is whatever is left. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SplitPart(t: Txn, pick: String?, shares: SnapshotStateList<Pair<String, String>>, back: () -> Unit, save: (Map<String, Long>) -> Unit) {
    var naming by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }
    val known = Store.ledger.friends().keys
    fun add(n: String) { val x = n.trim(); if (x.isNotEmpty() && shares.none { it.first.equals(x, true) }) shares.add((known.firstOrNull { it.equals(x, true) } ?: x) to ""); naming = false; name = "" }
    val wrong = shares.any { it.second.isNotBlank() && typed(it.second) == null }
    val left = t.paisa - shares.sumOf { typed(it.second) ?: 0 }
    Column {
        Item({ CatIcon(pick ?: UNSORTED) }, "You", pick ?: "Choose a category", 0.dp, onClick = back) { Text((if (left < 0) "−" else "") + plain(kotlin.math.abs(left)), Modifier.padding(end = 16.dp), style = Amt.copy(color = if (left < 0) Bad else Ink)) }
        shares.forEachIndexed { i, (n, s) ->
            Item({ Disc(Line) { Text(n.take(1).uppercase(), style = Title) } }, n, if ((typed(s) ?: 0) > 0) "Owes you" else "Enter their share", 0.dp, 72.dp) {
                OutlinedTextField(s, { shares[i] = n to it }, Modifier.width(112.dp).semantics { contentDescription = "$n's share in Nrs." }, textStyle = Amt.copy(textAlign = TextAlign.End), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
    }
    if (naming) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Box(Modifier.weight(1f)) { Field(name, { name = it }, "Friend's name") }; Chip("Add", false, 16.dp, Pri) { add(name) } }
    else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Add friend", false, 16.dp, Pri, R.drawable.add) { naming = true }
        known.filter { k -> shares.none { it.first == k } }.forEach { Chip(it, false, 16.dp) { add(it) } }
    }
    val bad = if (wrong) "Enter the shares as amounts, like 150 or 150.50." else if (left < 0) "The shares add up to more than Nrs. ${plain(t.paisa)}." else null
    Text(bad ?: "Your spending counts Nrs. ${plain(left)}. Friends owe you Nrs. ${plain(t.paisa - left)}.", style = Sub.copy(color = if (bad != null) Bad else Ink3))
    Column {
        Btn("Save", enabled = bad == null && pick != null && name.isBlank()) { save(shares.mapNotNull { (n, s) -> typed(s)?.takeIf { it > 0 }?.let { n to it } }.toMap()) }
        Btn("Back", false, onClick = back)
    }
}

@Composable private fun Field(v: String, set: (String) -> Unit, hint: String, type: KeyboardType = KeyboardType.Text) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), textStyle = Name, singleLine = true, label = { Text(hint, fontFamily = Gs) }, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = type))
