package np.dhukuti

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Reads the history pages of the four apps, and Global IME's balance, while they are open. It only taps during an update you started, see [Sync]. */
class ScreenReader : AccessibilityService() {
    companion object { var live: ScreenReader? = null; private set }
    override fun onServiceConnected() { live = this }
    override fun onDestroy() { Sync.stop(); live = null; super.onDestroy() }
    private val main = Handler(Looper.getMainLooper())
    private var queued = false
    private var fresh = 0; private var missed = false
    /** Day of every row seen, so rows can still be dated after their heading scrolls away. */
    private val days = HashMap<List<Any?>, LocalDate>()
    private fun id(e: Entry) = listOf(e.acct, e.raw, e.paisa, e.balance, e.minute)

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (!queued) { queued = true; main.postDelayed({ queued = false; read() }, 100) }
        main.removeCallbacks(late); main.postDelayed(late, 700)   // lists often fill in just after the last event
    }
    private val late = Runnable { read(); report() }

    fun read(): Page? {
        val root = rootInActiveWindow ?: return null
        val acct = APPS[root.packageName?.toString()] ?: return null
        val lines = ArrayList<String>(); walk(root, lines)
        try {
            homeBalance(acct, lines)?.let { Store.type(acct, it) }
            val page = parseScreen(acct, lines, LocalDate.now()) { days[id(it)] } ?: return null
            page.rows.forEach { days[id(it)] = it.date }
            missed = page.undated > 0
            if (missed) Sync.undated = true
            if (page.rows.isEmpty() && page.extra.isEmpty()) return page
            val n = Store.add(page); if (Sync.running) Sync.fresh += n else fresh += n
            Store.seen(acct, page.rows.minOfOrNull { it.date })
            return page
        } catch (x: Exception) { Log.e("Dhukuti", "could not read a $acct page", x); return null }
    }

    private fun walk(n: AccessibilityNodeInfo, out: MutableList<String>) {
        if (n.isPassword) return
        (n.text ?: n.contentDescription)?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
        for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, out) }
    }

    private fun report() {
        if (Sync.running) {} // the bar and the results page say it instead
        else if (missed) toast("Dhukuti missed some rows. Scroll up a little, then down slowly.")
        else if (fresh > 0) toast(if (fresh == 1) "Dhukuti saved 1 payment" else "Dhukuti saved $fresh payments")
        fresh = 0; missed = false
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    override fun onInterrupt() {}
}

class EsewaListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    override fun onListenerConnected() { runCatching { activeNotifications }.getOrNull()?.forEach(::take) }
    override fun onNotificationPosted(n: StatusBarNotification) = take(n)

    private fun take(n: StatusBarNotification) {
        if (APPS[n.packageName] != ESEWA) return
        val x = n.notification.extras
        val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT) ?: return).toString()
        val at = Instant.ofEpochMilli(n.postTime).atZone(ZoneId.systemDefault())
        val e = parseNotification(x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), text, at.toLocalDate(), at.hour * 60 + at.minute) ?: return
        main.post { Store.add(Page(listOf(e))) }
    }
}
