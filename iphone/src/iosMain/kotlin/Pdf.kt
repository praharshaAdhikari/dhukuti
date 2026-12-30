@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package np.dhukuti

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.PDFKit.PDFDocument

/** The text of each page, as Apple's reader gives it. Null when the file is damaged. */
internal fun pdfText(b: ByteArray): List<String>? {
    val doc = PDFDocument(b.usePinned { NSData.create(bytes = it.addressOf(0), length = b.size.toULong()) })
    if (doc.isLocked()) throw Unusable("Locked. Download it without a password")
    return (0 until doc.pageCount.toInt()).map { doc.pageAtIndex(it.toULong())?.string.orEmpty() }.ifEmpty { null }
}

/** Reads any statement Dhukuti knows. Null when the file is something else. */
fun statement(b: ByteArray): Statement? = if (b.size < 5 || String(b, 0, 5, Charsets.ISO_8859_1) != "%PDF-") esewaFile(b) else pdfText(b)?.let { bankFile(b, it) }
