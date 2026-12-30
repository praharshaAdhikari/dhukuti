package np.dhukuti

/** What was saved, as it's read when the app opens. */
class Saved(val rows: List<Txn> = emptyList(), val rules: Map<String, String> = emptyMap(), val openings: Map<String, Set<Long>> = emptyMap(), val kv: Map<String, String> = emptyMap())

/** Where the data is kept: a database on Android, one file on an iPhone. */
interface Disk {
    fun read(): Saved
    /** Saves one setting, or forgets it when [v] is null. */
    fun put(k: String, v: String?)
    /** Saves the payments that [changed] and what was learned with them, all of it or none. */
    fun save(changed: List<Txn>, all: Ledger)
}
