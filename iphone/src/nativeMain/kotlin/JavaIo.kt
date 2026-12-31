package java.io

interface Serializable

class ByteArrayOutputStream {
    private val parts = mutableListOf<ByteArray>()
    fun write(b: ByteArray, from: Int, n: Int) { parts += b.copyOfRange(from, from + n) }
    fun toByteArray(): ByteArray { val all = ByteArray(parts.sumOf { it.size }); var i = 0; for (p in parts) { p.copyInto(all, i); i += p.size }; return all }
}
