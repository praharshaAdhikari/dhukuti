package np.dhukuti

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper

/** The desktop library that the app's PDF reader is a copy of, as the app's own needs a phone. */
fun pdfStatement(b: ByteArray): Statement? = PDDocument.load(b).use { doc ->
    fun text(sorted: Boolean) = (1..doc.numberOfPages).map { n -> PDFTextStripper().run { sortByPosition = sorted; startPage = n; endPage = n; getText(doc) } }
    bankFile(b, text(false), text(true))
}
