package java.nio

enum class ByteOrder { LITTLE_ENDIAN }

/** Reads whole numbers stored lowest byte first. Reading outside the array throws, as in Java. */
class ByteBuffer private constructor(private val b: ByteArray) {
    fun order(o: ByteOrder) = this
    fun array() = b
    fun capacity() = b.size
    fun getShort(i: Int) = ((b[i].toInt() and 0xFF) or (b[i + 1].toInt() shl 8)).toShort()
    fun getInt(i: Int) = (getShort(i).toInt() and 0xFFFF) or (getShort(i + 2).toInt() shl 16)
    companion object { fun wrap(b: ByteArray) = ByteBuffer(b) }
}
