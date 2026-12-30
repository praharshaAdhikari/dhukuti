package np.dhukuti

import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fputs
import platform.posix.getenv
import platform.posix.getpid
import platform.posix.remove
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString

@OptIn(ExperimentalForeignApi::class)
class FileDiskTest {
    private val path = (getenv("TMPDIR")?.toKString() ?: "/tmp") + "/dhukuti-test-${getpid()}"
    @AfterTest fun clean() { remove(path); remove("$path.new") }

    @Test fun nothingSavedYet() { val s = FileDisk(path).read(); assertEquals(0, s.rows.size + s.kv.size + s.rules.size + s.openings.size) }

    @Test fun everythingComesBackAsItWas() {
        val odd = Txn(7, CASH, LocalDate.of(2026, 12, 30), -1, "Tab\there \\n \\0", "line\nline\r\\", 60_000, -1, null, "Snacks", "मोमो", "", 0, true, false, mapOf("Gi\tta" to 20_000L, "Hari" to 15_000L), "")
        val plain = Txn(8, NABIL, LocalDate.of(2025, 2, 28), 805, "Shop", "", 100, 1, -250, null, "", "Maya", 7, false, true, what = "Meals")
        val l = Ledger(listOf(odd, plain), mutableMapOf("shop" to "Tea"), mutableMapOf(NABIL to setOf(5L, -6L)))
        FileDisk(path).apply { put("look", "2"); put("vault", "x"); put("vault", null); save(listOf(odd, plain), l); save(listOf(plain.copy(cat = "Income")), l) }
        val s = FileDisk(path).read()
        assertEquals(listOf(odd, plain.copy(cat = "Income")), s.rows); assertEquals(mapOf("shop" to "Tea"), s.rules); assertEquals(mapOf(NABIL to setOf(5L, -6L)), s.openings); assertEquals(mapOf("look" to "2"), s.kv)
    }

    /** Losing the payments quietly would be worse than not opening. */
    @Test fun aDamagedFileIsNotReplaced() {
        fclose(fopen(path, "wb")!!.also { fputs("dhukuti 1\nkv\tlook", it) })
        assertFails { FileDisk(path).read() }
        assertEquals("dhukuti 1\nkv\tlook", readFile(path)!!.decodeToString())
        assertEquals(null, readFile(path, 5))
    }
}
