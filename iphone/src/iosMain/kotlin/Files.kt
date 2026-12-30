@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package np.dhukuti

import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/** Both the file picker and sharing hand over a copy, which is deleted once it has been read. */
internal fun chosen(u: NSURL): Chosen = {
    val path = u.path.orEmpty()
    (u.lastPathComponent ?: "File") to runCatching { readFile(path, MAX_FILE) }.getOrNull().also { if ("Inbox/" in path) NSFileManager.defaultManager.removeItemAtPath(path, null) }
}

private class Picker : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) { Import.shared = didPickDocumentsAtURLs.filterIsInstance<NSURL>().map(::chosen) }
}

/** Kept here because the file screen doesn't keep it. */
private val picker = Picker()

/** Apple's own file screen. Any kind of file can be chosen, as on Android: a wrong one gets a clear answer. */
internal fun chooseFiles() {
    val p = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
    p.allowsMultipleSelection = true; p.delegate = picker
    UIApplication.sharedApplication.delegate?.window?.rootViewController?.presentViewController(p, true, null)
}
