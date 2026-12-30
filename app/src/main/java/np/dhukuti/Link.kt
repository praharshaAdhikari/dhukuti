package np.dhukuti

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Banks people look for that Dhukuti cannot read yet: eSewa's list of banks to link, and five more. Alphabetical. */
val SOON = listOf(
    "Agricultural Development Bank", "Best Finance", "Central Finance", "Citizens Bank International",
    "Everest Bank", "Excel Development Bank", "Garima Bikas Bank", "Goodwill Finance",
    "Green Development Bank", "Guheshwori Merchant Banking & Finance", "Himalayan Bank", "ICFC Finance",
    "Jyoti Bikas Bank", "Kamana Sewa Bikas Bank", "Karnali Development Bank", "Kumari Bank",
    "Laxmi Sunrise Bank", "Machhapuchchhre Bank", "Mahalaxmi Bikas Bank", "Manjushree Finance",
    "Miteri Development Bank", "Muktinath Bikas Bank", "Multipurpose Finance", "Nepal Bank",
    "Nepal Finance", "Nepal Investment Mega Bank", "Nepal SBI Bank", "NIC Asia Bank",
    "NMB Bank", "Pokhara Finance", "Prabhu Bank", "Prime Commercial Bank",
    "Progressive Finance", "Rastriya Banijya Bank", "Reliance Finance", "Salapa Bikas Bank",
    "Samriddhi Finance", "Saptakoshi Development Bank", "Shangri-la Development Bank", "Shine Resunga Development Bank",
    "Shree Investment & Finance", "Sindhu Bikas Bank", "Standard Chartered Bank",
)

/** True when every word typed is somewhere in the name. "Bank" matches the short names too. */
fun finds(name: String, typed: String) = typed.trim().split(" ").all { "$name Bank".contains(it, true) }

/** The accounts someone already uses, for phones that had Dhukuti before accounts were linked by choice. */
fun inUse(rows: Collection<Txn>, kv: Map<String, String>) = APPS.values.filter { a ->
    rows.any { it.acct == a } || listOf("read", "sync", "bal", "upto").any { "$it.$a" in kv } || a in kv["vault.has"].orEmpty().split(",")
}

@Composable fun Letter(name: String) = Disc(Line) { Text(name.take(1), style = Title) }

@Composable fun LinkRow(name: String = "Link an account", go: () -> Unit) = Item({ Disc(Info.first) { Ic(R.drawable.add, Info.second) } }, name, null, onClick = go) { Ic(R.drawable.chevron_right) }

@Composable fun LinkPage(back: () -> Unit, open: (String) -> Unit) = Screen("Link an account", back = back) {
    val c = LocalContext.current; var q by remember { mutableStateOf("") }
    val missing = remember { APPS.filterKeys { c.packageManager.getLaunchIntentForPackage(it) == null }.values }
    val ready = APPS.values.filter { finds(it, q) }; val soon = SOON.filter { finds(it, q) }
    Field(q, { q = it }, "Search ${APPS.size + SOON.size} banks and wallets")
    if (ready.isNotEmpty()) {
        Split("Ready to link", "")
        ListCard {
            ready.forEach { a ->
                val on = a in Store.linked; val tap = { if (on) open(a) else Store.link(a, true) }
                Item({ Letter(a) }, a, if (a in missing) "App not on this phone" else null, onClick = tap) { Chip(if (on) "Linked" else "Link", on, 16.dp, Acc, onClick = tap) }
            }
        }
    }
    if (soon.isNotEmpty()) {
        Split("Coming soon", "")
        ListCard { soon.forEach { Box(Modifier.alpha(0.62f)) { Item({ Letter(it) }, it, null) } } }
    }
    if (ready.isEmpty() && soon.isEmpty()) Foot("No bank or wallet by that name.")
}

/** What a new user sees on Update accounts. */
@Composable fun LinkFirst(go: () -> Unit) = Box24 {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Disc(Info.first, 64.dp) { Ic(R.drawable.account_balance_f, Info.second, 28.dp) }
        Text("Link your first account", style = Title)
        Text("Choose the banks and wallets you use. Dhukuti only opens those.", style = Lab, textAlign = TextAlign.Center)
        Btn("Link an account", onClick = go)
    }
}

@Composable fun AccountSheet(acct: String, today: LocalDate, reader: Boolean, close: () -> Unit, setup: () -> Unit, password: () -> Unit) = Bottom(close) {
    val c = LocalContext.current; val has = BuildConfig.PASSWORDS && acct in Store.vaultHas
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Text(acct, style = Head); Text(lastRead(listOf(acct), today), style = Sub) }
    ListCard(Track) {
        Item({ Ic(R.drawable.sync, Acc) }, "Update now", if (reader) "Only this account" else "Turn screen reading on first", onClick = { close(); if (reader) update(c, listOf(acct)) else setup() })
        Item({ Ic(R.drawable.visibility, Acc) }, "Open the app", "Scroll its statement yourself", onClick = { openApp(c, acct) })
        if (BuildConfig.PASSWORDS && acct in CAN_SIGN_IN) Item({ Ic(R.drawable.key, Acc) }, "Saved password",
            if (!has) "None, waits for your fingerprint" else if (Store.bad(acct)) "Didn't sign in last time. Enter it again" else if (Store.signsIn) "Saved. Tap to change it" else "Saved, but not in use", onClick = password) { Ic(R.drawable.chevron_right) }
    }
    Btn("Unlink", false, color = Bad) { Store.link(acct, false); Sync.outcomes.remove(acct); close() }
    Foot("Payments already saved stay in Dhukuti. Its balance leaves your total." + if (has) " Its saved password stays until you delete your passwords." else "")
}

@Composable fun SignInSheet(close: () -> Unit, danger: () -> Unit, wipe: () -> Unit) = Bottom(close) {
    val own = Store.linked; val able = own.any { it in CAN_SIGN_IN }; val pw = Store.signsIn; val has = Store.vaultHas
    Text("Sign in with", style = Head)
    ListCard(Track) {
        Item({ Disc(Info.first) { Ic(R.drawable.fingerprint, Info.second, 20.dp) } }, "Fingerprint", "You touch the sensor for each app", onClick = { Store.setSignsIn(false); close() }) { Radio(!pw) }
        Item({ Disc(Bad) { Ic(R.drawable.key, OnBad, 20.dp) } }, "Saved passwords", if (able) "Dangerous. Dhukuti signs in for you" else "Not for the accounts you linked",
            onClick = if (able) ({ if (has.isEmpty()) danger() else { Store.setSignsIn(true); close() } }) else null) { Radio(pw) }
    }
    val not = own.filter { it !in CAN_SIGN_IN }
    if (able && not.isNotEmpty()) Foot("${not.joinToString(" and ")} always ${if (not.size == 1) "waits" else "wait"} for your fingerprint.")
    if (has.isNotEmpty()) Btn("Turn off and delete passwords", false, color = Bad, onClick = wipe)
}
