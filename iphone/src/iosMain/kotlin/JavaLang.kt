package np.dhukuti

import kotlin.math.floor
import kotlin.time.TimeSource

// Java's classes that need no import, only what the screens use.

private val began = TimeSource.Monotonic.markNow()
internal object System { fun nanoTime() = began.elapsedNow().inWholeNanoseconds }
internal object Math { fun round(x: Double) = floor(x + 0.5).toLong() }

/** Set by Gradle on Android. An iPhone app can only read the files it's given. */
internal object BuildConfig { const val IMPORT_ONLY = true; const val KEEP_SIDDHARTHA = 0L }
