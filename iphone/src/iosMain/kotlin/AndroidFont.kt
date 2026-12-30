package androidx.compose.ui.text.font

import np.dhukuti.FONTS
import np.dhukuti.readFile
import platform.Foundation.NSBundle

/** Android's fonts, from the same files, which the app's folder holds a copy of. */
fun Font(id: Int, weight: FontWeight): Font = androidx.compose.ui.text.platform.LoadedFont(FONTS[id], { readFile(NSBundle.mainBundle.pathForResource(FONTS[id], "ttf")!!)!! }, weight, FontStyle.Normal)
