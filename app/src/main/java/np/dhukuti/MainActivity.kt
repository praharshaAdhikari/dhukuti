package np.dhukuti

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
        i.clipData?.let { l -> val c = applicationContext; Import.shared = (0 until l.itemCount).mapNotNull { l.getItemAt(it).uri }.filter { it.scheme == "content" }.map { chosen(c, it) } }
    }
}

private fun chosen(c: Context, u: Uri): Chosen = {
    val name = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null } }.getOrNull() ?: "File"
    name to runCatching { load(c, u) }.getOrNull()
}

/** Null when the file is too large. */
private fun load(c: Context, u: Uri): ByteArray? = c.contentResolver.openInputStream(u)?.use { s ->
    val b = ByteArray(MAX_FILE); var n = 0
    while (n < b.size) { val r = s.read(b, n, b.size - n); if (r < 0) return b.copyOf(n); n += r }
    null
}

internal fun openPage(c: Context, vararg i: Intent) { if (i.none { runCatching { c.startActivity(it) }.isSuccess }) Toast.makeText(c, "Could not open that page", Toast.LENGTH_SHORT).show() }
internal fun openAutostart(c: Context) = openPage(c, Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
internal fun openApp(c: Context, acct: String) = c.packageManager.getLaunchIntentForPackage(APPS.entries.first { it.value == acct }.key)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } ?: Toast.makeText(c, "$acct is not installed", Toast.LENGTH_SHORT).show()
private fun on(c: Context, setting: String, service: Class<*>) =
    Settings.Secure.getString(c.contentResolver, setting).orEmpty().split(":").any { ComponentName.unflattenFromString(it) == ComponentName(c, service) }

/** Xiaomi keeps Autostart as its own app-op, 10008, which has no public API. Anything but a clear "allowed" counts as off. */
private fun autostart(c: Context) = runCatching {
    AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.java, Int::class.java, String::class.java)
        .invoke(c.getSystemService(AppOpsManager::class.java), 10008, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

@Composable private fun Main(resumed: Int, start: String?) {
    val c = LocalContext.current
    val reader = remember(resumed) { on(c, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, ScreenReader::class.java) }
    val bell = remember(resumed) { on(c, "enabled_notification_listeners", EsewaListener::class.java) }
    val auto = remember(resumed) { autostart(c) }
    val today = remember(resumed, Store.tick) { LocalDate.now() }
    var tab by rememberSaveable { mutableStateOf(start?.takeIf { it != "ask" && it != "split" } ?: if (Store.undecided || BuildConfig.IMPORT_ONLY && Store.ledger.rows.isEmpty()) "setup" else "home") }
    // Where Back leads from the pages that can be opened from more than one place.
    var up by rememberSaveable { mutableStateOf("home") }; var into by rememberSaveable { mutableStateOf("home") }
    var ask by remember { mutableStateOf<Ask?>(when (start) { "ask" -> Ask.Queue(Store.ledger.unsorted().map { it.id }); "split" -> Ask.One(Store.ledger.visible().first { it.shares.isNotEmpty() }.id, true); else -> if (Store.askNotes) Ask.Queue(Store.noteless(), notes = true) else null }) }
    LaunchedEffect(Unit) { Store.askNotes = false }
    // The days picked on Activity, or null for the last 4 weeks.
    var span by rememberSaveable { mutableStateOf<Period?>(null) }
    var who by rememberSaveable { mutableStateOf("") }
    var file by rememberSaveable { mutableIntStateOf(0) }
    // Whose password is asked for once the warning is accepted.
    var first by rememberSaveable { mutableStateOf(SID) }
    fun warn(acct: String) { first = acct; ask = null; tab = "danger" }
    val scope = rememberCoroutineScope()
    fun open(l: List<Chosen>) { if (l.isNotEmpty()) scope.launch { Import.open(l) { statement(c, it) }; ask = null; tab = "check" } }
    // Any kind of file can be chosen: file managers label old Excel files in different ways, and a wrong one gets a clear answer.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> open(l.map { chosen(c, it) }) }
    val choose = { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { Toast.makeText(c, "Could not open your files", Toast.LENGTH_SHORT).show() }; Unit }
    LaunchedEffect(Import.shared) { val l = Import.shared; if (l.isNotEmpty()) { Import.shared = emptyList(); into = "home"; open(l) } }
    // Android closed the app in between, so the chosen files are gone.
    if (tab in listOf("check", "rows", "done") && Import.files.isEmpty()) tab = "import"
    // What an update found is cleared once its page has slid away, so it doesn't change on the way out.
    fun leave() { tab = up; scope.launch { delay(SLIDE + 100L); if (tab != "sync" && !Sync.running) Sync.outcomes.clear() } }
    val above = { t: String -> above(t, up, into, Store.undecided) }
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        Pages(tab, above, { it !in listOf("setup", "first", "terms", "source") }, { if (tab == "sync") leave() else tab = above(tab) }, { tab = it }, { Tabs(tab) { tab = it } }) { page ->
            when (page) {
                "home" -> Home(today, reader, { up = "home"; into = "home"; tab = it }) { ask = it }
                "activity" -> Activity(today, span, { span = it }) { ask = it }
                "trends" -> Trends(today) { ask = it }
                "friends" -> Friends({ who = it; tab = "friend" }) { ask = it }
                "friend" -> Friend(who, { tab = "friends" }) { ask = it }
                "sync" -> Update(today, reader, { if (it == "home") leave() else { into = "sync"; tab = it } }) { ask = it }
                "danger" -> if (BuildConfig.PASSWORDS) Danger({ tab = "sync" }) { Store.setSignsIn(true); tab = "sync"; ask = Ask.Login(first) }
                "link" -> LinkPage({ tab = "sync" }) { ask = Ask.Account(it) }
                "accounts" -> Accounts(today, { tab = "home" }, { up = "home"; tab = "link" }) { ask = it }
                "import" -> ImportAgain(today, { tab = into }, choose) { ask = Ask.Guide(it) }
                "check" -> ImportCheck({ tab = "import" }, choose, { file = it; tab = "rows" }) { Import.save(); tab = if (Import.added.isEmpty()) "home" else "done" }
                "rows" -> Import.files.getOrNull(file)?.takeIf { it.stmt != null }?.let { ImportRows(it, today) { tab = "check" } }
                "done" -> ImportDone({ tab = "home" }) { tab = "home"; ask = Ask.Queue(it) }
                "terms" -> Terms({ tab = if (Store.undecided) "setup" else "source" }) { setImporting(c, false); tab = "setup"; openPage(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                "source" -> Source({ tab = "setup" }) { if (it) ask = Ask.Stop else tab = "terms" }
                else -> if (BuildConfig.IMPORT_ONLY || page == "first") ImportFirst(today, choose, { ask = Ask.Guide(it) }) { tab = "home" }
                else if (Store.undecided) Choose { if (it) { setImporting(c, true); tab = "first" } else tab = "terms" }
                else SettingsPage(today, reader, bell, auto, { tab = "home" }, { up = "setup"; into = "setup"; tab = it }) { ask = Ask.Guide(ESEWA) }
            }
        }
    }
    // A closed panel stays until it has slid down.
    val smooth = canSlide()
    var open by remember { mutableStateOf<Ask?>(null) }
    if (ask != null) open = ask else if (open != null && !smooth()) open = null
    open?.let { a -> key(a) { CompositionLocalProvider(LocalGone provides if (ask == null) ({ open = null }) else null) { when (a) { is Ask.Dates -> PeriodSheet(span, today, { ask = null }) { span = it; ask = null }; is Ask.Balance -> BalanceSheet(a.acct) { ask = null }; is Ask.Keep -> KeepSheet(a.acct) { ask = null }; is Ask.Guide -> GuideSheet(a.acct, { ask = null }) { openApp(c, it) }; is Ask.Stop -> StopSheet({ ask = null }) { setImporting(c, true); ask = null; tab = "setup" }; is Ask.Login -> if (BuildConfig.PASSWORDS) LoginSheet(a.acct) { ask = null }; is Ask.Wipe -> if (BuildConfig.PASSWORDS) WipeSheet { ask = null }
        is Ask.Account -> AccountSheet(a.acct, today, reader, { ask = null }, { tab = "setup" }) { if (Store.signsIn) ask = Ask.Login(a.acct) else if (a.acct in Store.vaultHas) ask = Ask.SignIn else warn(a.acct) }
        is Ask.SignIn -> if (BuildConfig.PASSWORDS) SignInSheet({ ask = null }, { warn(Store.linked.first { it in CAN_SIGN_IN }) }) { ask = Ask.Wipe }
        else -> Sheet(a, today) { ask = it } } } } }
}

@Composable internal fun Alert(icon: Int, title: String, sub: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Ic(icon, OnPill); Column(Modifier.weight(1f)) { Text(title, style = Title.copy(color = OnPill)); Text(sub, style = Lab.copy(color = OnPill)) }; Ic(R.drawable.chevron_right, OnPill)
    }

/** Asks once for the fingerprint that unlocks saved passwords, when one of these accounts has one to use. */
internal fun update(c: Context, l: List<String>) {
    if (BuildConfig.PASSWORDS && Store.signsIn && l.any { it in Store.vaultHas && !Store.bad(it) }) Vault.open(c, "Unlock saved passwords") { Sync.start(l, it) } else Sync.start(l)
}

/** Before a run: when each account was last read. After it: what was found. */
@Composable private fun Update(today: LocalDate, reader: Boolean, go: (String) -> Unit, ask: (Ask) -> Unit) {
    val out = Sync.outcomes; val todo = Store.ledger.unsorted(); val c = LocalContext.current; val own = Store.linked
    val pw = BuildConfig.PASSWORDS && Store.signsIn
    fun begin(l: List<String>) { if (reader) update(c, l) else go("setup") }
    fun leave() = go("home")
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
