@file:Suppress("DEPRECATION")
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package androidx.activity.compose

import androidx.activity.BackEventCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

@Composable fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = androidx.compose.ui.backhandler.BackHandler(enabled, onBack)
/** Compose for iPhone drops a swipe halfway if it's handed a new function, which Android doesn't, so it always gets the same one. */
@Composable fun PredictiveBackHandler(enabled: Boolean = true, onBack: suspend (Flow<BackEventCompat>) -> Unit) { val now by rememberUpdatedState(onBack); androidx.compose.ui.backhandler.PredictiveBackHandler(enabled) { f ->
    platform.Foundation.NSLog("BACK start"); try { now(f.onEach { platform.Foundation.NSLog("BACK at ${it.touchX} ${it.progress}") }); platform.Foundation.NSLog("BACK done") } catch (x: Throwable) { platform.Foundation.NSLog("BACK stopped: $x"); throw x }
} }
