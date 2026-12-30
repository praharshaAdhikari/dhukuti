package np.dhukuti

/** Shows the text when a file can't be read, as there is no iPhone here to look at. */
fun pdfStatement(b: ByteArray): Statement? = runCatching { statement(b) }.getOrNull() ?: null.also { println("--- Apple's text\n" + pdfText(b)?.joinToString("\n--- next page\n")) }
