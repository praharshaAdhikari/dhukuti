package np.dhukuti

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.os.PowerManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** What Android and iPhones each do their own way. The iPhone version has a file like this one with the same names. */
internal const val IPHONE = false
internal const val PHONE = "phone"

/** Whether pages may slide right now. */
@Composable internal fun canSlide(): () -> Boolean { val c = LocalContext.current
    return { Smooth.able && ValueAnimator.areAnimatorsEnabled() && !c.getSystemService(ActivityManager::class.java).isLowRamDevice && !c.getSystemService(PowerManager::class.java).isPowerSaveMode }
}

/** Dark clock and battery while this is on the screen. */
@Composable internal fun DarkClock() { LocalActivity.current?.window?.let { w -> DisposableEffect(Unit) {
    val bar = WindowCompat.getInsetsController(w, w.decorView); bar.isAppearanceLightStatusBars = true
    onDispose { bar.isAppearanceLightStatusBars = light }
} } }

/** Set while a closed panel slides down: what to call once it's gone. */
internal val LocalGone = compositionLocalOf<(() -> Unit)?> { null }

/** The buttons that end a panel. iPhones keep them in view above the keyboard. */
@Composable internal fun Buttons(content: @Composable ColumnScope.() -> Unit) = Column(content = content)

/** [unsaved], a question and what would be lost, is only used on iPhones, which ask before closing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun Bottom(close: () -> Unit, secret: Boolean = false, unsaved: Pair<String, String>? = null, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(true); val gone = LocalGone.current
    ModalBottomSheet(close, Modifier.statusBarsPadding().graphicsLayer { alpha = if (gone != null && !state.isVisible) 0f else 1f }, sheetState = state, containerColor = Card, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000), properties = ModalBottomSheetProperties(if (secret) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 20.dp).size(32.dp, 4.dp).background(Outline, CircleShape)) }) {
        // The panel slides away behind the keyboard, then the keyboard goes, and only then the window. Hiding the keyboard sooner makes the panel jump, and
        // closing the window with it still up makes both flicker.
        val keys = LocalSoftwareKeyboardController.current; val ime = WindowInsets.ime; val density = LocalDensity.current
        if (gone != null) LaunchedEffect(Unit) { try { state.hide(); keys?.hide(); withTimeoutOrNull(500) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } } } finally { gone() } }
        Column((if (gone != null) Modifier.still() else Modifier).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), content = content)
    }
}
