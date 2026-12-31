package np.dhukuti

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** The steps of importing, which are panels here. */
private data object Check : Ask
private data class Rows(val file: Int) : Ask
private data object Done : Ask

/** Goes up by one each time the app comes back to the screen, so "Today" is right the next morning. */
internal var resumed by mutableIntStateOf(0)

@Composable internal fun App() {
    light = !isSystemInDarkTheme()
    MaterialTheme((if (light) lightColorScheme() else darkColorScheme()).copy(primary = Acc, onPrimary = if (light) Card else OnPri, surface = Card, background = Bg, onSurface = Ink, onSurfaceVariant = Ink2, outline = Outline, surfaceContainerHighest = Line)) { Main() }
}

@Composable private fun Main() {
    val today = remember(resumed, Store.tick) { LocalDate.now() }
    var tab by remember { mutableStateOf("home") }
    // The pages open on each tab, so coming back to a tab comes back to where you were.
    val open = remember { mutableStateMapOf<String, List<String>>().apply { if (Store.fresh) put("home", listOf("first")) } }
    val page = open[tab]?.lastOrNull() ?: tab
    var into by remember { mutableStateOf("home") }; var who by remember { mutableStateOf("") }
    var span by rememberSaveable { mutableStateOf<Period?>(null) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    fun up(p: String) = when (p) { "friend" -> "friends"; "import" -> into; else -> "home" }
    fun go(p: String) { if (p in TABS) tab = p else { if (p == "import") into = page; open[tab] = open[tab].orEmpty() + p } }
    fun back() { open[tab] = open[tab].orEmpty().dropLast(1) }
    fun home() { open -= "home"; tab = "home" }
    // Files that were chosen, or shared from another app. Emptied last, as a change to the list stops the reading.
    LaunchedEffect(Import.shared) { val l = Import.shared; if (l.isNotEmpty()) { Store.begin(); Import.open(l, ::statement); ask = Check; Import.shared = emptyList() } }
    Box(Modifier.fillMaxSize().background(Bg)) {
        Pages(page, ::up, { it != "first" }, ::back, ::go, { Tabs(TABS.first { tab == it }) { if (it != tab) tab = it else if (open[it].isNullOrEmpty()) toTop++ else open -= it } }) { p ->
            CompositionLocalProvider(LocalBefore provides when { p in TABS || p == "first" -> null; up(p) == "setup" -> "Settings"; else -> up(p).replaceFirstChar(Char::uppercase) }) {
                when (p) {
                    "home" -> Home(today, false, ::go) { ask = it }
                    "trends" -> Trends(today) { ask = it }
                    "friends" -> Friends({ who = it; go("friend") }) { ask = it }
                    "activity" -> Activity(today, span, { span = it }) { ask = it }
                    "friend" -> Friend(who, ::back) { ask = it }
                    "accounts" -> Accounts(today, ::back, {}) { ask = it }
                    "import" -> ImportAgain(today, ::back, ::chooseFiles) { ask = Ask.Guide(it) }
                    "first" -> First(false, {}, ::chooseFiles, {}, {}, { Store.begin(); home(); ask = Ask.Add(false) }, {}) { Store.begin(); home() }
                    "setup" -> Settings(::back, { go("import") }) { ask = Ask.Guide(SID) }
                }
            }
        }
    }
    // A closed panel stays until it has slid down.
    val smooth = canSlide(); var shown by remember { mutableStateOf<Ask?>(null) }
    if (ask != null) shown = ask else if (shown != null && !smooth()) shown = null
    val close = { ask = null }
    shown?.let { a -> key(a) { CompositionLocalProvider(LocalGone provides if (ask == null) ({ shown = null }) else null) { when (a) {
        is Ask.Dates -> PeriodSheet(span, today, close) { span = it; ask = null }
        is Ask.Balance -> BalanceSheet(a.acct, close)
        is Ask.Keep -> KeepSheet(a.acct, close)
        is Ask.Guide -> GuideSheet(a.acct, close) { ask = null; chooseFiles() }
        is Check -> ImportCheck(close, { ask = null; chooseFiles() }, { ask = Rows(it) }) { Import.save(); home(); ask = if (Import.added.isEmpty()) null else Done }
        is Rows -> Import.files.getOrNull(a.file)?.takeIf { it.stmt != null }?.let { ImportRows(it, today) { ask = Check } }
        is Done -> ImportDone(close) { ask = Ask.Queue(it) }
        else -> Sheet(a, today) { ask = it }
    } } } }
}

@Composable private fun Settings(back: () -> Unit, import: () -> Unit, guide: () -> Unit) = Screen("Settings", back = back) {
    val got = IMPORTS.keys.mapNotNull { a -> reached(a)?.let { "$a up to ${it.format(DM)}" } }.ifEmpty { listOf("Nothing imported yet") }.joinToString(", ")
    @Composable fun row(icon: Int, name: String, sub: String, look: Pair<Color, Color> = Info, go: (() -> Unit)? = null) = Item({ Disc(look.first) { Ic(icon, look.second, 20.dp) } }, name, sub, onClick = go) { if (go != null) Ic(R.drawable.chevron_right) }
    Split("Add payments", "")
    ListCard { row(R.drawable.upload_file, "Import statements", got, go = import); row(R.drawable.question_mark_f, "How to get a statement", "Steps for each app", go = guide) }
    Split("Look", "")
    ListCard { Box(Modifier.padding(12.dp)) { Seg(listOf("Auto", "Light", "Dark"), Store.look) { Store.setLook(it); look() } } }
    Split("Privacy", "")
    ListCard { row(R.drawable.lock, "Stays on this iPhone", "Dhukuti never goes online, and iCloud doesn't back it up", Plain) }
}
