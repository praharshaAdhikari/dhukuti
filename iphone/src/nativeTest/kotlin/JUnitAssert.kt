@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package org.junit.Assert

import kotlinx.cinterop.refTo
import kotlinx.cinterop.toKString
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.getenv
import kotlin.reflect.KClass

// The few JUnit and Java calls the Android tests make, so the same test files run here.
fun assertEquals(expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual)
fun assertEquals(message: String, expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual, message)
fun assertEquals(expected: Float, actual: Float, within: Float) = kotlin.test.assertEquals(expected, actual, within)
fun assertEquals(message: String, expected: Float, actual: Float, within: Float) = kotlin.test.assertEquals(expected, actual, within, message)
fun assertTrue(ok: Boolean) = kotlin.test.assertTrue(ok)
fun assertTrue(message: String, ok: Boolean) = kotlin.test.assertTrue(ok, message)
fun assertFalse(ok: Boolean) = kotlin.test.assertFalse(ok)
fun assertFalse(message: String, ok: Boolean) = kotlin.test.assertFalse(ok, message)
fun assertNull(v: Any?) = kotlin.test.assertNull(v)
fun assertNull(message: String, v: Any?) = kotlin.test.assertNull(v, message)
fun <T : Throwable> assertThrows(type: KClass<T>, block: () -> Unit) = kotlin.test.assertFailsWith(type, block = block)
fun <T : Throwable> assertThrows(message: String, type: KClass<T>, block: () -> Unit) = kotlin.test.assertFailsWith(type, message, block)
val <T : Any> KClass<T>.java get() = this
fun String.toByteArray() = encodeToByteArray()

val Any.javaClass get() = Files
object Files { fun getResourceAsStream(name: String): File? = File(getenv("TEST_FILES")!!.toKString() + name) }
class File(private val path: String) : AutoCloseable {
    fun readBytes(): ByteArray {
        val f = fopen(path, "rb") ?: error("no file $path"); var all = ByteArray(0); val b = ByteArray(65536)
        while (true) { val n = fread(b.refTo(0), 1u, b.size.toULong(), f).toInt(); if (n <= 0) break; all += b.copyOf(n) }
        fclose(f); return all
    }
    override fun close() {}
}
