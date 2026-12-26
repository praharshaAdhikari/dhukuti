package np.dhukuti

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

/** The text of each page, in the order it was written or [sorted] from top to bottom. */
internal fun pdfText(doc: PDDocument, sorted: Boolean) = (1..doc.numberOfPages).map { n ->
    PDFTextStripper().run { sortByPosition = sorted; startPage = n; endPage = n; getText(doc) }
}

/** Reads any statement Dhukuti knows. Null when the file is something else. */
fun statement(c: Context, b: ByteArray): Statement? {
    if (String(b, 0, minOf(5, b.size), Charsets.ISO_8859_1) != "%PDF-") return esewaFile(b)
    PDFBoxResourceLoader.init(c.applicationContext)
    return try { PDDocument.load(b).use { bankFile(b, pdfText(it, false), pdfText(it, true)) } }
    catch (x: Unusable) { throw x }
    catch (x: InvalidPasswordException) { throw Unusable("Locked. Download it without a password") }
    catch (x: LinkageError) { throw Unusable("Locked. Download it without a password") }   // locked with a certificate, whose code is left out
    catch (x: Exception) { null } catch (x: StackOverflowError) { null }   // damaged
}
