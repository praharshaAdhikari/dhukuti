package np.dhukuti

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One thing on a bank page. [tap] is true when it, or the small button it sits in, can be tapped. */
class Part(val text: String, val id: String, val tap: Boolean)

/**
 * The only things Dhukuti ever taps, besides a statement's day range. A name starting with # is the app's internal name.
 * Later pages come first. Anything not listed here is left alone, so a page Dhukuti does not know is never touched.
 */
private val STEPS = mapOf(
    ESEWA to listOf("#frameBiometric", "#statementIcon"),
    SID to listOf("Statement"),
    NABIL to listOf("Statement", "My Accounts"),
    GIME to listOf("#btn_finger_print", "Show amount", "#view_statement"),
    SANIMA to listOf("Statement"),
)
private val HISTORY = mapOf(ESEWA to "Search Statement", SID to "Full Statement", NABIL to "Full Statement", GIME to "#action_statement_download", SANIMA to "Full Statement")
private val RANGED = setOf(SID, NABIL, SANIMA)
private val RANGE = Regex("""(\d+) (Days?|Months?)""")
const val RANGE_TAP = "range"
/** Nabil sometimes opens with a full-page notice. Its Skip is pressed only while the notice's other button is there too.
 * Sanima opens with an advert. Its Skip is pressed only while nothing else on the page has a name. */
const val SKIP = "Skip"

private fun Part.named(s: String) = if (s.startsWith("#")) id == s.drop(1) else text.trim() == s

/** Apps that may have a saved password, with something found only on their sign-in page. eSewa is left out: its PIN also pays. */
private val SIGN_IN_PAGE = mapOf(SID to "Forgot Password?", NABIL to "Forgot Password/Pin?", GIME to "#tv_forgot_password")
val CAN_SIGN_IN get() = SIGN_IN_PAGE.keys
fun isSignIn(acct: String, parts: List<Part>) = SIGN_IN_PAGE[acct]?.let { s -> parts.any { it.named(s) } } == true
fun signInButton(parts: List<Part>) = parts.firstOrNull { it.tap && (it.named("Login") || it.named("Log In")) }

/** False while a statement is still loading. */
fun loaded(p: Page?) = p != null && (p.rows.isNotEmpty() || p.extra.isNotEmpty())

fun isHistory(acct: String, parts: List<Part>) = HISTORY[acct]!!.let { h -> parts.any { it.named(h) } }

/** What to tap next and the name to remember it by, or null to wait. Each thing is tapped twice at most. [days] is how far back the statement must reach. */
fun nextTap(acct: String, parts: List<Part>, days: Int, used: Map<String, Int>): Pair<Part, String>? {
    if (isHistory(acct, parts)) {
        if (acct !in RANGED || RANGE_TAP in used) return null
        val ranges = parts.filter { it.tap }.mapNotNull { p -> RANGE.matchEntire(p.text.trim())?.destructured?.let { (n, u) -> p to n.toInt() * if (u.startsWith("M")) 30 else 1 } }.sortedBy { it.second }
        return (ranges.firstOrNull { it.second >= days } ?: ranges.lastOrNull())?.let { it.first to RANGE_TAP }
    }
    if (acct == NABIL && parts.any { it.named("Don't show this again") }) return parts.firstOrNull { it.tap && it.named(SKIP) && (used[SKIP] ?: 0) < 2 }?.let { it to SKIP }
    if (acct == SANIMA) parts.filter { it.text.isNotBlank() }.singleOrNull()?.takeIf { it.tap && it.named(SKIP) && (used[SKIP] ?: 0) < 2 }?.let { return it to SKIP }
    for (s in STEPS.getValue(acct)) {
        if ((used[s] ?: 0) >= 2) continue
        parts.firstOrNull { it.tap && it.named(s) }?.let { return it to s }
    }
    return null
}

class Outcome(val text: String, val ok: Boolean, val fresh: Int = 0)

/** Opens each app in turn, waits for you to sign in, and reads back to where the last update stopped. Runs on the main thread. */
object Sync {
    val outcomes = mutableStateMapOf<String, Outcome>()
    var running by mutableStateOf(false); private set
    /** Counted by the reader while an update runs. */
    var fresh = 0

    private const val SIGN_IN = 60_000L
    private val main = Handler(Looper.getMainLooper())
    private var s: ScreenReader? = null
    private var queue = emptyList<String>(); private var at = 0
    private var bar: Bar? = null

    /** Held only while an update runs. */
    private var words = emptyMap<String, String>()
    private val boxes = ArrayList<AccessibilityNodeInfo>()
    private var sent = 0L; private var tries = 0; private var typed = false; private var backs = 0; private var away = 0L
    private var seen = 0L; private var wasOff = false; private var cleared = false

    private val used = HashMap<String, Int>()
    private var opened = false; private var backed = false; private var began = 0L; private var moved = 0L; private var tapped = 0L; private var reading = 0L
    private var last = 0; private var still = 0; private var target = LocalDate.MIN

    fun start(accts: List<String>, passwords: Map<String, String> = emptyMap()) {
        val r = ScreenReader.live ?: return
        if (running) return
        s = r; words = passwords.filterKeys { it in CAN_SIGN_IN && !Store.bad(it) }; queue = accts; at = -1; running = true; accts.forEach(outcomes::remove)
        bar = Bar(r); next()
    }

    fun stop(why: String = "Stopped") { if (running) { queue.drop(at).forEach { outcomes[it] = Outcome(why, false, if (it == queue[at]) fresh else 0) }; end() } }

    private fun end() {
        main.removeCallbacks(tick); s?.softKeyboardController?.setShowMode(AccessibilityService.SHOW_MODE_AUTO); bar?.hide(); bar = null; running = false; words = emptyMap(); boxes.clear()
        s?.let { it.startActivity(Intent(it, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; s = null
    }

    private fun next() {
        if (++at >= queue.size) return end()
        val acct = queue[at]; val c = s ?: return
        used.clear(); opened = false; backed = false; sent = 0; tries = 0; typed = false; backs = 0; away = 0; seen = 0; waiting = null; wasOff = false; cleared = false; fresh = 0; reading = 0; last = 0; still = 0; tapped = 0
        began = SystemClock.elapsedRealtime(); moved = began; target = Store.synced(acct) ?: Store.since
        if (acct in words) used["#btn_finger_print"] = 2
        // The keyboard pushes parts of the sign-in page out of reach, so it stays closed while a password is filled in.
        c.softKeyboardController.setShowMode(if (acct in words) AccessibilityService.SHOW_MODE_HIDDEN else AccessibilityService.SHOW_MODE_AUTO)
        val go = c.packageManager.getLaunchIntentForPackage(APPS.entries.first { it.value == acct }.key) ?: return finish(Outcome("Not installed", false))
        bar?.show("Opening", acct, at + 1, queue.size, false)
        try { c.startActivity(go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (x: Exception) { return finish(Outcome("Couldn't open it", false)) }
        again(800)
    }

    /** Nabil shows its buttons before they are ready and answers an early tap with an error page, so each one must have been there for a second. */
    private var waiting: String? = null; private var since = 0L
    private fun ready(acct: String, what: String, now: Long): Boolean {
        if (acct != NABIL) return true
        if (what != waiting) { waiting = what; since = now }
        return (now - since >= 1_000).also { if (it) waiting = null }
    }

    private fun finish(o: Outcome) { outcomes[queue[at]] = o; next() }
    fun skip() { if (running) { main.removeCallbacks(tick); finish(Outcome("Skipped", false, fresh)) } }
    private fun again(ms: Long) { main.removeCallbacks(tick); main.postDelayed(tick, ms) }

    private val tick = Runnable {
        try { step() } catch (x: Exception) { Log.e("Dhukuti", "update failed", x); if (running) finish(Outcome("Something went wrong. Tap to try again", false, fresh)) }
    }

    private fun step() {
        val c = s ?: return; val acct = queue[at]; val now = SystemClock.elapsedRealtime()
        if (!c.getSystemService(PowerManager::class.java).isInteractive) return stop("Stopped when the screen turned off")
        // Android keeps a copy of the page, which can stay out of date when a bank changes page without saying so.
        if (Build.VERSION.SDK_INT >= 33) c.clearCache()
        val root = c.rootInActiveWindow
        if (root == null || APPS[root.packageName?.toString()] != acct) {
            // Once the app is open, the phone's own fingerprint prompt is what usually sits in front of it.
            if (!opened && now - began > 12_000) return finish(Outcome("It didn't open. Tap to try again", false))
            if (opened && now - moved > SIGN_IN) return finish(Outcome("Sign-in timed out. Tap to try again", false, fresh))
            // Some banks ask for a fingerprint by themselves. With a saved password that question is closed instead.
            val pkg = root?.packageName?.toString(); if (away == 0L) away = now
            val prompt = pkg == null || pkg.startsWith("com.android.systemui") || pkg.startsWith("com.miui") || pkg.startsWith("com.xiaomi")
            if (opened && acct in words && sent == 0L && backs < 3 && prompt && now - away > 1_200) { backs++; away = 0; c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); return again(1_000) }
            if (opened) say("Use your fingerprint", true)
            return again(400)
        }
        away = 0
        if (!opened) { opened = true; moved = now }
        val nodes = ArrayList<Pair<Part, AccessibilityNodeInfo>>(); boxes.clear(); val signIn = collect(root, nodes, c.resources.displayMetrics.heightPixels / 2)
        val parts = nodes.map { it.first }
        val tap = nextTap(acct, parts, ChronoUnit.DAYS.between(target, LocalDate.now()).toInt() + 1, used)
        if (sent > 0 && Store.bad(acct)) {
            if (tap != null && tap.second != SKIP || isHistory(acct, parts)) Store.setBad(acct, false)
            else if (now - sent > if (isSignIn(acct, parts)) 20_000 else SIGN_IN) return finish(Outcome("Couldn't sign in. Check the password", false))
        }
        if (tap == null && waiting != "sign-in") waiting = null   // a button that went away starts its second again
        if (isSignIn(acct, parts)) seen = now
        // Selecting the box can hide the part that names the page, so a page recognised moments ago still counts.
        if (acct in words && sent == 0L && boxes.size == 1 && tap == null && seen > 0 && now - seen < 10_000) return signIn(acct, root, nodes, now)
        // A statement left open from last time may be out of date, so leave it and open it again.
        if (isHistory(acct, parts) && used.keys.all { it == SKIP || it == "#btn_finger_print" } && sent == 0L && !backed) { backed = true; moved = now; c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); return again(2_000) }
        if (isHistory(acct, parts)) return history(c, acct, root, nodes, tap, now)
        // The home page is read on the way: Global IME shows its balance only there.
        c.read()
        if (tap != null && (now - tapped > 2_000 || acct == NABIL && tap.second !in used) && ready(acct, tap.second, now)) { press(tap, nodes); moved = now; return again(if (acct == NABIL) 300 else 800) }
        // Nabil's accounts page can come up as an error and stay that way: leave it and open it once more.
        if (acct == NABIL && tap == null && used["My Accounts"] == 1 && "back" !in used && now - tapped > 8_000 && parts.any { it.named("My Accounts") && !it.tap }) {
            used["back"] = 1; c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); return again(1_500)
        }
        if (now - moved > SIGN_IN) return finish(Outcome(if (signIn) "Sign-in timed out. Tap to try again" else "Couldn't find the statement. Tap to try again", false, fresh))
        say(if (signIn && sent > 0) "Signing in" else if (signIn) "Use your fingerprint" else if (now - moved > 8_000) "Go to $acct's home page" else "Finding payments", true)
        again(if (waiting != null) 200 else 400)
    }

    /** Types the saved password once and presses the sign-in button once. Runs only on a sign-in page with a single password box. */
    private fun signIn(acct: String, root: AccessibilityNodeInfo, nodes: List<Pair<Part, AccessibilityNodeInfo>>, now: Long) {
        say("Signing in", true)
        if (tries == 0 && !ready(acct, "sign-in", now)) return again(200)
        val box = boxes[0]; val word = words.getValue(acct)
        val canType = box.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
        val login = nodes.firstOrNull { it.first.text.trim() == "Login" }?.second; val on = login?.isEnabled == true
        // Global IME's box never tells how much is in it, but its sign-in button turns on only once something is.
        val shown = box.text?.length ?: 0; val filled = typed && (shown == word.length || wasOff && on)
        if (++tries > if (acct == NABIL) 24 else 8) return finish(Outcome(if (filled) "The sign-in button stayed off. Tap to try again" else "Couldn't fill in the password. Tap to try again", false))
        if (filled) {
            val button = signInButton(nodes.map { it.first })?.let { p -> nodes.first { it.first === p }.second } ?: if (acct == NABIL) beside(root, box) else null
            if (button != null) {
                Store.setBad(acct, true); sent = now; moved = now
                (if (button.isClickable) button else button.parent)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        } else if (canType) {
            // Anything left in the box from before goes first.
            val clear = on && !cleared; if (clear) { cleared = true; typed = false } else wasOff = wasOff || login != null && !on
            val ok = box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, if (clear) "" else word) })
            if (!clear) typed = ok
        } else (if (box.isClickable) box else box.parent)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)   // Siddhartha and Nabil take text only once the box is selected
        again(if (acct == NABIL) 300 else 900)
    }

    /** Nabil's sign-in button has no name: it is the only nameless button to the right of the password box. */
    private fun beside(root: AccessibilityNodeInfo, box: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val b = Rect().also(box::getBoundsInScreen); val found = ArrayList<AccessibilityNodeInfo>()
        fun go(n: AccessibilityNodeInfo) {
            val r = Rect().also(n::getBoundsInScreen)
            if (n.isClickable && n.isEnabled && n.className == "android.widget.Button" && n.text.isNullOrBlank() && n.contentDescription.isNullOrBlank() && r.left >= b.right && b.centerY() in r.top..r.bottom) found += n
            for (i in 0 until n.childCount) n.getChild(i)?.let(::go)
        }
        go(root); return found.singleOrNull()
    }

    private fun history(c: ScreenReader, acct: String, root: AccessibilityNodeInfo, nodes: List<Pair<Part, AccessibilityNodeInfo>>, tap: Pair<Part, String>?, now: Long) {
        say("Reading payments", false)
        if (reading == 0L) reading = now
        if (tap != null) {
            // The statement first loads today by itself. Asking for more days before that is done lets today's answer arrive last and replace them.
            if (!loaded(c.read()) && now - reading < 20_000) return again(400)
            if (!ready(acct, tap.second, now)) return again(200)
            press(tap, nodes); reading = now; still = 0; return again(1_800)
        }
        val oldest = c.read()?.rows?.minOfOrNull { it.date }
        if (now - reading > 120_000) return finish(Outcome("Took too long. Tap to try again", false, fresh))
        if (oldest == null) return if (now - reading > 20_000) done(acct) else again(500)
        val sig = nodes.map { it.first.text }.hashCode(); still = if (sig == last) still + 1 else 0; last = sig
        // A list that stops short of the days asked for is asked for once more, in case it was the wrong one.
        if (oldest > target && still >= 4 && RANGE_TAP in used && "again" !in used) { used["again"] = 1; used.remove(RANGE_TAP); return again(200) }
        if (oldest < target || still >= 4) return done(acct)
        list(root, c.resources.displayMetrics.heightPixels / 3)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        again(900)
    }

    private fun done(acct: String) {
        // shortcut: Global IME is read with whatever days it opens on, and anything older shows up here as skipped. Pick its days if that happens often.
        if (Store.ledger.gaps(acct) > 0) return finish(Outcome("Some payments were skipped. Tap to try again", false, fresh))
        Store.setSynced(acct)
        finish(Outcome(if (fresh == 0) "Nothing new" else if (fresh == 1) "1 new payment" else "$fresh new payments", true, fresh))
    }

    private fun press(t: Pair<Part, String>, nodes: List<Pair<Part, AccessibilityNodeInfo>>) {
        val n = nodes.first { it.first === t.first }.second
        (if (n.isClickable) n else n.parent)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        used[t.second] = (used[t.second] ?: 0) + 1; tapped = SystemClock.elapsedRealtime()
    }

    private fun say(what: String, wait: Boolean) { bar?.show(what, queue[at], at + 1, queue.size, wait) }

    /** Lists what is on the page and returns whether it asks for a password. A password is never read. */
    private fun collect(n: AccessibilityNodeInfo, out: MutableList<Pair<Part, AccessibilityNodeInfo>>, tall: Int): Boolean {
        if (n.isPassword) { boxes += n; return true }
        val text = (n.text ?: n.contentDescription)?.toString().orEmpty(); val id = n.viewIdResourceName?.substringAfter("/").orEmpty()
        // Some apps make the whole page one big button, so a parent only counts when it is small.
        fun small(x: AccessibilityNodeInfo?) = x != null && x.isClickable && x.isEnabled && Rect().also(x::getBoundsInScreen).height() in 1 until tall
        if (text.isNotBlank() || id.isNotEmpty()) out += Part(text, id, n.isVisibleToUser && (small(n) || !n.isClickable && small(n.parent))) to n
        var pw = false
        for (i in 0 until n.childCount) n.getChild(i)?.let { if (collect(it, out, tall)) pw = true }
        return pw
    }

    /** The payment list: the smallest thing that scrolls and is still tall enough not to be a row of filters. */
    private fun list(root: AccessibilityNodeInfo, tall: Int): AccessibilityNodeInfo? {
        val all = ArrayList<Pair<Int, AccessibilityNodeInfo>>()
        fun go(n: AccessibilityNodeInfo) {
            if (n.isScrollable && n.isVisibleToUser) { val h = Rect().also(n::getBoundsInScreen).height(); if (h >= tall) all += h to n }
            for (i in 0 until n.childCount) n.getChild(i)?.let(::go)
        }
        go(root); return all.minByOrNull { it.first }?.second
    }
}

/** The strip over the bank app. It sits at the top because this phone's fingerprint sensor is under the lower part of the screen. */
private class Bar(private val c: AccessibilityService) {
    private val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val d = c.resources.displayMetrics.density
    private fun dp(n: Int) = (n * d).toInt()
    private fun round(fill: Int, r: Int, line: Int? = null) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(r).toFloat(); line?.let { setStroke(dp(1), it) } }
    private fun words(size: Float, color: Int, font: Int) = TextView(c).apply { textSize = size; setTextColor(color); typeface = c.resources.getFont(font); maxLines = 1; includeFontPadding = false }
    private fun chip(s: String, go: () -> Unit) = words(14f, Pri.toArgb(), R.font.gsans_500).apply {
        text = s; gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0); background = round(0, 16, 0xFF5F6368.toInt()); setOnClickListener { go() }
    }
    private val icon = ImageView(c).apply { setPadding(dp(10), dp(10), dp(10), dp(10)); background = round(Info.first.toArgb(), 20); setColorFilter(Info.second.toArgb()) }
    private val title = words(16f, Ink.toArgb(), R.font.gsans_400); private val sub = words(12f, Ink3.toArgb(), R.font.gsans_400)
    private val skip = chip("Skip") { Sync.skip() }
    private val view = LinearLayout(c).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); background = round(Card.toArgb(), 24, Line.toArgb())
        addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(sub, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(16) })
        addView(skip, LinearLayout.LayoutParams(-2, dp(32)).apply { marginStart = dp(8) })
        addView(chip("Stop") { Sync.stop() }, LinearLayout.LayoutParams(-2, dp(32)).apply { marginStart = dp(8) })
    }
    private var up = false

    fun show(what: String, acct: String, n: Int, of: Int, wait: Boolean) {
        title.text = what; sub.text = if (of > 1) "$acct · $n of $of" else acct
        icon.setImageResource(if (wait) R.drawable.fingerprint else R.drawable.visibility); skip.visibility = if (wait && of > 1) View.VISIBLE else View.GONE
        if (up) return
        val p = WindowManager.LayoutParams(c.resources.displayMetrics.widthPixels - dp(32), -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; p.y = dp(8)
        wm.addView(view, p); up = true
    }
    fun hide() { if (up) wm.removeView(view); up = false }
}
