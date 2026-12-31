package np.dhukuti

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

fun pdfStatement(b: ByteArray): Statement? = statement(b)

class DamagedPdfTest {
    private val files = listOf("siddhartha", "nabil", "gime", "sanima").map { n -> javaClass.getResourceAsStream("/$n.pdf")!!.use { it.readBytes() } }
    private fun tryRead(b: ByteArray) = try { statement(b) } catch (x: Unusable) { null }

    /** On an iPhone anything that slips through here closes the app. */
    @Test fun damagedFilesAreRefused() {
        val r = Random(1)
        for (f in files) {
            for (n in 5 until f.size step 7) tryRead(f.copyOf(n))
            repeat(300) { tryRead(f.copyOf().also { b -> repeat(5) { b[r.nextInt(5, b.size)] = r.nextInt().toByte() } }) }
        }
        assertNull(tryRead("%PDF-1.5 1 0 obj ".toByteArray() + ByteArray(100000) { '['.code.toByte() }))
        assertNull(tryRead("%PDF-1.5 nothing here".toByteArray()))
    }

    @Test fun lockedFilesSaySo() {
        val locked = files[0].decodeToLatin().replace("trailer\n<<", "trailer\n<< /Encrypt 9 0 R").let { s -> ByteArray(s.length) { s[it].code.toByte() } }
        assertTrue(assertThrows(Unusable::class.java) { statement(locked) }.message!!.startsWith("Locked"))
    }
    private fun ByteArray.decodeToLatin() = String(this, Charsets.ISO_8859_1)
}
