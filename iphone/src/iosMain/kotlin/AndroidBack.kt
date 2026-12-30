@file:Suppress("DEPRECATION")
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package androidx.activity.compose

import androidx.activity.BackEventCompat
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

@Composable fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = androidx.compose.ui.backhandler.BackHandler(enabled, onBack)
@Composable fun PredictiveBackHandler(enabled: Boolean = true, onBack: suspend (Flow<BackEventCompat>) -> Unit) = androidx.compose.ui.backhandler.PredictiveBackHandler(enabled) { f ->
    platform.Foundation.NSLog("BACK start"); try { onBack(f.onEach { platform.Foundation.NSLog("BACK at ${it.touchX} ${it.progress}") }); platform.Foundation.NSLog("BACK done") } catch (x: Throwable) { platform.Foundation.NSLog("BACK stopped: $x"); throw x }
}
