package np.dhukuti

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

class App : Application() {
    override fun onCreate() { super.onCreate(); Store.open(this) }
}

private class Db(c: Context) : SQLiteOpenHelper(c, "dhukuti.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE txn(id INTEGER PRIMARY KEY, acct TEXT, date TEXT, minute INTEGER, name TEXT, raw TEXT, paisa INTEGER, dir INTEGER, balance INTEGER, cat TEXT, note TEXT, friend TEXT, pair INTEGER, locked INTEGER, notif INTEGER, shares TEXT, what TEXT)")
        db.execSQL("CREATE TABLE rule(shop TEXT PRIMARY KEY, cat TEXT)")
        db.execSQL("CREATE TABLE opening(acct TEXT, balance INTEGER, PRIMARY KEY(acct, balance))")
        db.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) db.execSQL("ALTER TABLE txn ADD COLUMN shares TEXT")
        if (old < 3) db.execSQL("ALTER TABLE txn ADD COLUMN what TEXT")
    }
}

/** The one copy of the data, shared by the screens and both readers. Used on the main thread only. */
object Store {
    private lateinit var db: SQLiteDatabase
    private lateinit var data: Ledger
    /** Reading it also reads tick, so whichever screen part uses it redraws after a save. Compose skips parts whose inputs look unchanged. */
    val ledger: Ledger get() { tick; return data }
    private var saved = emptyMap<Long, Txn>()
    private val kv = mutableMapOf<String, String>()
    private var isDemo = false
    var tick by mutableIntStateOf(0); private set

    /** Payments from before this day are left out: tracking starts six days before the first run. */
    val since: LocalDate get() = LocalDate.parse(kv.getValue("since"))

    fun open(c: Context) {
        db = Db(c).writableDatabase
        val rows = mutableListOf<Txn>(); val rules = mutableMapOf<String, String>(); val opens = mutableMapOf<String, Set<Long>>()
        db.rawQuery("SELECT * FROM txn", null).use { q ->
            while (q.moveToNext()) rows += Txn(q.getLong(0), q.getString(1), LocalDate.parse(q.getString(2)), q.getInt(3), q.getString(4), q.getString(5), q.getLong(6), q.getInt(7),
                if (q.isNull(8)) null else q.getLong(8), q.getString(9), q.getString(10), q.getString(11), q.getLong(12), q.getInt(13) == 1, q.getInt(14) == 1,
                q.getString(15)?.let { j -> JSONObject(j).let { o -> o.keys().asSequence().associateWith(o::getLong) } }.orEmpty(), q.getString(16).orEmpty())
        }
        db.rawQuery("SELECT * FROM rule", null).use { q -> while (q.moveToNext()) rules[q.getString(0)] = q.getString(1) }
        db.rawQuery("SELECT * FROM opening", null).use { q -> while (q.moveToNext()) opens[q.getString(0)] = opens[q.getString(0)].orEmpty() + q.getLong(1) }
        db.rawQuery("SELECT * FROM kv", null).use { q -> while (q.moveToNext()) kv[q.getString(0)] = q.getString(1) }
        if ("since" !in kv) put("since", LocalDate.now().minusDays(6).toString())
        data = demo()?.also { isDemo = true } ?: Ledger(rows, rules, opens)
        saved = ledger.rows.toMap()
        if ("linked" !in kv) put("linked", inUse(data.rows.values, kv).joinToString(","))
        // Loans saved before notes existed are asked about once, then listed on Home until each has one.
        if ("notes" !in kv) { put("notes", ledger.rows.values.filter { it.noteless }.joinToString(",") { "${it.id}" }); askNotes = noteless().isNotEmpty() }
    }

    var askNotes = false
    fun noteless(): List<Long> { val ids = kv["notes"].orEmpty().split(","); return ledger.visible().filter { it.noteless && "${it.id}" in ids }.map { it.id } }

    private fun put(k: String, v: String) {
        kv[k] = v
        db.insertWithOnConflict("kv", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun add(page: Page): Int {
        val (now, old) = page.rows.partition { it.date >= since }
        return ledger.add(Page(now, page.extra + old.mapNotNull { it.balance })).also { save() }
    }

    /** Saves the statements you chose, however old their payments are. Returns the new payments. */
    fun import(files: List<Statement>): List<Long> {
        if (undecided) put("source", "import")   // a file shared to Dhukuti before the first screen was answered
        files.map { it.acct }.distinct().forEach { link(it, true) }
        val new = files.flatMap { f -> ledger.addEach(f.page).filter { it.second }.map { it.first } }
        save()
        for (f in files) if (upto(f.acct)?.let { it < f.until } != false) put("upto.${f.acct}", f.until.toString())
        return new
    }
    /** Nobody has chosen between files and screen reading yet. Phones that already hold payments were reading the screen. */
    val undecided get() = !BuildConfig.IMPORT_ONLY && "source" !in kv && ledger.rows.isEmpty()
    /** Payments come only from statement files. */
    val importing get() = tick.let { BuildConfig.IMPORT_ONLY || undecided || kv["source"] == "import" }
    fun setImporting(on: Boolean) { put("source", if (on) "import" else "screen"); tick++ }

    /** Which of [LOOKS] was picked in Settings. Android does the switching; this only remembers which one to mark. */
    val look get() = tick.let { kv["look"]?.toInt() ?: 0 }
    fun setLook(i: Int) { put("look", "$i"); tick++ }

    /** The accounts you chose. Dhukuti opens and reads only these. */
    val linked get() = tick.let { val on = kv["linked"].orEmpty().split(","); APPS.values.filter { it in on } }
    fun link(acct: String, on: Boolean) { put("linked", (if (on) linked + acct else linked - acct).distinct().joinToString(",")); tick++ }
    /** The accounts that have a balance to show. A statement can come from any of them. */
    val accounts get() = if (importing) APPS.values.toList() else linked

    /** The moment an account's imported statements reach. Payments after it are still to come. */
    fun upto(acct: String) = kv["upto.$acct"]?.let(LocalDateTime::parse)

    /** Notes when an app's history was last read. */
    fun seen(acct: String) {
        put("read.$acct", LocalDateTime.now().withNano(0).toString())
        tick++
    }
    fun lastRead(acct: String) = kv["read.$acct"]?.let(LocalDateTime::parse)
    /** The day of the last update that read an app all the way back. A page you only glanced at does not count. */
    fun synced(acct: String) = kv["sync.$acct"]?.let(LocalDate::parse)
    fun setSynced(acct: String) { put("sync.$acct", LocalDate.now().toString()) }
    fun typed(acct: String) = kv["bal.$acct"]?.split(" ")?.let { (p, at) -> LocalDateTime.parse(at).let { Typed(p.toLong(), it.toLocalDate(), it.hour * 60 + it.minute) } }
    /** Kept to the minute, so a page that redraws many times a second is saved once. */
    fun type(acct: String, paisa: Long) {
        val v = "$paisa ${LocalDateTime.now().withSecond(0).withNano(0)}"
        if (kv["bal.$acct"] != v) { put("bal.$acct", v); tick++ }
    }
    fun balance(acct: String) = ledger.balance(acct, typed(acct))
    /** Money that has to stay in the account, so it is not yours to spend. Siddhartha's starting amount comes from local.properties. */
    fun keep(acct: String) = kv["keep.$acct"]?.toLong() ?: if (acct == SID) BuildConfig.KEEP_SIDDHARTHA * 100 else 0L
    fun setKeep(acct: String, paisa: Long) { put("keep.$acct", "$paisa"); tick++ }
    /** Below zero when the account holds less than it has to. */
    fun free(acct: String) = balance(acct)?.minus(keep(acct))

    /** Saved passwords: the encrypted text, whose passwords it holds, and whether to use them. Only [Vault] can open it. */
    val vault get() = kv["vault"]
    val vaultHas get() = tick.let { kv["vault.has"].orEmpty().split(",").filter(String::isNotEmpty).toSet() }
    val signsIn get() = tick.let { kv["signin"] == "1" }
    fun setSignsIn(on: Boolean) { put("signin", if (on) "1" else "0"); tick++ }
    fun setVault(v: String?, has: Set<String>) {
        if (v != null) put("vault", v) else { kv -= "vault"; db.delete("kv", "k = 'vault'", null) }
        put("vault.has", has.joinToString(",")); tick++
    }
    /** Set before a password is sent and cleared once the bank lets it in, so a wrong one is never sent twice. */
    fun bad(acct: String) = tick.let { kv["bad.$acct"] == "1" }
    fun setBad(acct: String, bad: Boolean) { put("bad.$acct", if (bad) "1" else "0"); tick++ }

    fun sort(id: Long, cat: String, note: String = "", friend: String = "", remember: Boolean = false, shares: Map<String, Long> = emptyMap(), what: String = "") { ledger.sort(id, cat, note, friend, remember, shares, what); save() }

    fun edit(id: Long, paisa: Long, cat: String, note: String, friend: String, what: String = "") { ledger.edit(id, paisa, cat, note, friend, what); save() }

    fun addByHand(name: String, paisa: Long, cat: String, note: String, friend: String, what: String = "", shares: Map<String, Long> = emptyMap()) {
        require(shares.values.all { it > 0 } && shares.values.sum() <= paisa) { "shares do not fit the payment" }
        val now = LocalDateTime.now(); val id = ledger.nextId()
        ledger.rows[id] = Txn(id, CASH, now.toLocalDate(), now.hour * 60 + now.minute, name, name, paisa, if (cat in COMING_IN) 1 else -1, cat = cat, note = note, friend = friend, locked = true, shares = shares, what = what)
        save()
    }

    private fun save() {
        tick++
        if (isDemo) return
        db.beginTransaction()
        try {
            for (t in ledger.rows.values) if (saved[t.id] != t) db.insertWithOnConflict("txn", null, ContentValues().apply {
                put("id", t.id); put("acct", t.acct); put("date", t.date.toString()); put("minute", t.minute); put("name", t.name); put("raw", t.raw); put("paisa", t.paisa); put("dir", t.dir)
                put("balance", t.balance); put("cat", t.cat); put("note", t.note); put("friend", t.friend); put("pair", t.pair); put("locked", t.locked); put("notif", t.notif)
                put("shares", if (t.shares.isEmpty()) null else JSONObject(t.shares).toString()); put("what", t.what)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("rule", null, null)
            for ((s, c) in ledger.rules) db.insert("rule", null, ContentValues().apply { put("shop", s); put("cat", c) })
            for ((a, set) in ledger.openings) for (b in set) db.insertWithOnConflict("opening", null, ContentValues().apply { put("acct", a); put("balance", b) }, SQLiteDatabase.CONFLICT_IGNORE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        saved = ledger.rows.toMap()
    }
}
