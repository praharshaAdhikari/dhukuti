package np.dhukuti

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.time.LocalDate

class App : Application() {
    override fun onCreate() { super.onCreate(); Store.open(Db(this), demo()) }
}

private class Db(c: Context) : SQLiteOpenHelper(c, "dhukuti.db", null, 3), Disk {
    private val db by lazy { writableDatabase }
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

    override fun read(): Saved {
        val rows = mutableListOf<Txn>(); val rules = mutableMapOf<String, String>(); val opens = mutableMapOf<String, Set<Long>>(); val kv = mutableMapOf<String, String>()
        db.rawQuery("SELECT * FROM txn", null).use { q ->
            while (q.moveToNext()) rows += Txn(q.getLong(0), q.getString(1), LocalDate.parse(q.getString(2)), q.getInt(3), q.getString(4), q.getString(5), q.getLong(6), q.getInt(7),
                if (q.isNull(8)) null else q.getLong(8), q.getString(9), q.getString(10), q.getString(11), q.getLong(12), q.getInt(13) == 1, q.getInt(14) == 1,
                q.getString(15)?.let { j -> JSONObject(j).let { o -> o.keys().asSequence().associateWith(o::getLong) } }.orEmpty(), q.getString(16).orEmpty())
        }
        db.rawQuery("SELECT * FROM rule", null).use { q -> while (q.moveToNext()) rules[q.getString(0)] = q.getString(1) }
        db.rawQuery("SELECT * FROM opening", null).use { q -> while (q.moveToNext()) opens[q.getString(0)] = opens[q.getString(0)].orEmpty() + q.getLong(1) }
        db.rawQuery("SELECT * FROM kv", null).use { q -> while (q.moveToNext()) kv[q.getString(0)] = q.getString(1) }
        return Saved(rows, rules, opens, kv)
    }

    override fun put(k: String, v: String?) {
        if (v == null) db.delete("kv", "k = ?", arrayOf(k))
        else db.insertWithOnConflict("kv", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun save(changed: List<Txn>, all: Ledger) {
        db.beginTransaction()
        try {
            for (t in changed) db.insertWithOnConflict("txn", null, ContentValues().apply {
                put("id", t.id); put("acct", t.acct); put("date", t.date.toString()); put("minute", t.minute); put("name", t.name); put("raw", t.raw); put("paisa", t.paisa); put("dir", t.dir)
                put("balance", t.balance); put("cat", t.cat); put("note", t.note); put("friend", t.friend); put("pair", t.pair); put("locked", t.locked); put("notif", t.notif)
                put("shares", if (t.shares.isEmpty()) null else JSONObject(t.shares).toString()); put("what", t.what)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("rule", null, null)
            for ((s, c) in all.rules) db.insert("rule", null, ContentValues().apply { put("shop", s); put("cat", c) })
            for ((a, set) in all.openings) for (b in set) db.insertWithOnConflict("opening", null, ContentValues().apply { put("acct", a); put("balance", b) }, SQLiteDatabase.CONFLICT_IGNORE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}
