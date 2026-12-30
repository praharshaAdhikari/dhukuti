package np.dhukuti

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Importing takes both readers out of Android's lists, so nothing can start them until you choose screen reading again. */
fun setImporting(c: Context, on: Boolean) {
    if (on) ScreenReader.live?.disableSelf()
    for (s in listOf(ScreenReader::class.java, EsewaListener::class.java))
        c.packageManager.setComponentEnabledSetting(ComponentName(c, s), if (on) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
    Store.setImporting(on)
}

@Composable private fun Ways(importing: Boolean, pick: (Boolean) -> Unit) = ListCard {
    @Composable fun way(icon: Int, n: String, s: String, imports: Boolean) = Item({ Disc(Info.first) { Ic(icon, Info.second, 20.dp) } }, n, s, onClick = { pick(imports) }) { Radio(importing == imports) }
    way(R.drawable.upload_file, "Import statements", "You choose the files to add", true)
    way(R.drawable.visibility, "Read my screen", "Dhukuti opens your apps for you", false)
}

@Composable private fun Facts(look: Pair<Color, Color>, vararg l: Triple<Int, String, String>) =
    ListCard { l.forEach { (i, n, s) -> Item({ Disc(look.first) { Ic(i, look.second, 20.dp) } }, n, s) } }

/** The first screen of all. Import is chosen at the start, as it asks for the least trust. */
@Composable fun Choose(next: (Boolean) -> Unit) = Screen("Set up Dhukuti") {
    var importing by remember { mutableStateOf(true) }
    Text("How should Dhukuti get your payments?", style = Name.copy(color = Ink2))
    Ways(importing) { importing = it }
    Split("What this means", "")
    if (importing) Facts(Plain, Triple(R.drawable.lock, "Sees only the files you choose", "It can't open or see your apps"), Triple(R.drawable.sync, "You do the updating", "Download new statements about once a week"),
        Triple(R.drawable.receipt_long, "Works with five apps", "eSewa, Global IME, Nabil, Sanima and Siddhartha"))
    else Facts(Plain, Triple(R.drawable.visibility, "Sees and taps in five apps", "eSewa, Global IME, Nabil, Sanima and Siddhartha"), Triple(R.drawable.fingerprint, "You sign in, it does the rest", "Touch the sensor when each app asks"),
        Triple(R.drawable.notifications, "eSewa payments save themselves", "From eSewa's notifications, as they arrive"))
    Text("Both keep everything on this phone. Dhukuti has no internet access. You can change this later.", Modifier.padding(horizontal = 4.dp), style = Sub)
    Btn("Continue") { next(importing) }
}

@Composable fun Terms(back: () -> Unit, agree: () -> Unit) = Screen("Before you turn it on", back = back) {
    Text("Android calls this an accessibility service. It's a powerful permission, so here is what Dhukuti does with it.", style = Name.copy(color = Ink2))
    Facts(Good, Triple(R.drawable.receipt_long, "Reads your payments", "Statements, history and balances"), Triple(R.drawable.sync, "Taps to reach your statement", "Only after you tap Update"))
    Split("What it never does", "")
    Facts(Plain, *listOfNotNull(Triple(R.drawable.payments_f, "Pay or send money", "It never enters a PIN or a code sent to you"), Triple(R.drawable.lock, "Save your passwords", "You sign in yourself").takeUnless { BuildConfig.PASSWORDS }, Triple(R.drawable.visibility, "Read other apps", "Only the accounts you link")).toTypedArray())
    Column { Btn("Agree and open Android settings", onClick = agree); Btn("Import statements instead", false, onClick = back) }
}

/** Android keeps the choice for this app and restarts the screen in it. Auto follows the phone. */
val LOOKS = listOf("Auto" to UiModeManager.MODE_NIGHT_AUTO, "Light" to UiModeManager.MODE_NIGHT_NO, "Dark" to UiModeManager.MODE_NIGHT_YES)
fun setLook(c: Context, i: Int) { Store.setLook(i); c.getSystemService(UiModeManager::class.java).setApplicationNightMode(LOOKS[i].second) }

/** What people use most comes first; the choice between the two ways, which rarely changes, comes last. */
@Composable fun SettingsPage(today: LocalDate, reader: Boolean, bell: Boolean, auto: Boolean, back: () -> Unit, go: (String) -> Unit, guide: () -> Unit) = Screen("Settings", back = back) {
    val c = LocalContext.current; val importing = Store.importing; val xiaomi = Build.MANUFACTURER.equals("Xiaomi", true)
    @Composable fun link(icon: Int, n: String, s: String, look: Pair<Color, Color> = Info, onClick: () -> Unit) = Item({ Disc(look.first) { Ic(icon, look.second, 20.dp) } }, n, s, onClick = onClick) { Ic(R.drawable.chevron_right) }
    @Composable fun allowed(icon: Int, n: String, s: String, on: Boolean, open: () -> Unit) = Item({ val p = if (on) Good else Plain; Disc(p.first) { Ic(if (on) R.drawable.check else icon, p.second, 20.dp) } }, n, s, onClick = open) { Text(if (on) "On" else "Off", style = Lab) }
    val reading = { openPage(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }; val bells = { openPage(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }

    if (!importing) {
        if (!reader) Alert(R.drawable.visibility, "Screen reading is off", "Turn it on to save new payments", reading)
        else if (!bell) Alert(R.drawable.notifications, "eSewa notifications are off", "Tap to save payments as they happen", bells)
        else if (xiaomi && !auto) Alert(R.drawable.bolt, "Autostart is off", "Tap so Xiaomi doesn't stop Dhukuti") { openAutostart(c) }
    }
    Split("Add payments", "")
    ListCard {
        if (importing) {
            link(R.drawable.upload_file, "Import statements", IMPORTS.keys.mapNotNull { a -> reached(a)?.let { "$a up to ${it.format(DM)}" } }.ifEmpty { listOf("Nothing imported yet") }.joinToString(", ")) { go("import") }
            link(R.drawable.question_mark_f, "How to get a statement", "Steps for each app", onClick = guide)
        } else {
            link(R.drawable.sync, "Update accounts", lastRead(Store.linked, today)) { go("sync") }
            link(R.drawable.upload_file, "Import statements", "Add files you downloaded") { go("import") }
        }
    }
    if (!importing) {
        Split("Permissions", "")
        ListCard {
            allowed(R.drawable.visibility, "Read bank screens", "Only statements, history and balances", reader, reading)
            allowed(R.drawable.notifications, "eSewa notifications", "Saves payments as they happen", bell, bells)
            if (xiaomi) allowed(R.drawable.bolt, "Keep running", if (auto) "Autostart is on" else "Autostart is off", auto) { openAutostart(c) }
        }
    }
    Split("Look", "")
    ListCard { Box(Modifier.padding(12.dp)) { Seg(LOOKS.map { it.first }, Store.look) { setLook(c, it) } } }
    Split("Payment source", "")
    ListCard { link(if (importing) R.drawable.upload_file else R.drawable.visibility, if (importing) "Import statements" else "Read my screen", "Tap to change", Plain) { go("source") } }
}

@Composable fun Source(back: () -> Unit, change: (Boolean) -> Unit) = Screen("Payment source", back = back) {
    Ways(Store.importing) { if (it != Store.importing) change(it) }
    Text("Your saved payments, categories and friends stay either way.", Modifier.padding(horizontal = 4.dp), style = Sub)
}

@Composable fun StopSheet(close: () -> Unit, stop: () -> Unit) = Bottom(close) {
    Text("Stop reading your screen?", style = Head)
    Text("Dhukuti turns off screen reading and eSewa notifications. New payments then come only from the statements you import.", style = Lab)
    Column { Btn("Switch to importing", onClick = stop); Btn("Cancel", false, onClick = close) }
}
