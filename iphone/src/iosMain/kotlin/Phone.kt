package np.dhukuti

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import platform.Foundation.NSProcessInfo
import platform.Foundation.isLowPowerModeEnabled
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

// What iPhones do their own way. Android's file of the same name has the same names in it.
internal const val IPHONE = true
internal const val PHONE = "iPhone"

@Composable internal fun canSlide(): () -> Boolean = { Smooth.able && !UIAccessibilityIsReduceMotionEnabled() && !NSProcessInfo.processInfo.isLowPowerModeEnabled() }

/** How many things on the screen want a dark clock and battery. */
internal var darkClocks by mutableIntStateOf(0)
@Composable internal fun DarkClock() = DisposableEffect(Unit) { darkClocks++; onDispose { darkClocks-- } }

/** How many panels are open. They darken the top of the screen. */
internal var panels by mutableIntStateOf(0)

internal val LocalGone = compositionLocalOf<(() -> Unit)?> { null }

private class Pinned { var buttons by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null) }
private val LocalPinned = compositionLocalOf<Pinned?> { null }

/** Kept below the part that scrolls, so they stay in view above the keyboard, which has no key to close it. */
@Composable internal fun Buttons(content: @Composable ColumnScope.() -> Unit) {
    val at = LocalPinned.current!!
    SideEffect { at.buttons = content }
    DisposableEffect(at) { onDispose { if (at.buttons === content) at.buttons = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun Bottom(close: () -> Unit, secret: Boolean = false, unsaved: Pair<String, String>? = null, content: @Composable ColumnScope.() -> Unit) {
    val gone by rememberUpdatedState(LocalGone.current); val lose by rememberUpdatedState(unsaved); var sure by remember { mutableStateOf(false) }
    val outside = LocalFocusManager.current; var focus by remember { mutableStateOf(outside) }; val pinned = remember { Pinned() }
    fun leave() { focus.clearFocus(); if (lose != null) sure = true else close() }
    val state = rememberModalBottomSheetState(true); val scope = rememberCoroutineScope()
    if (gone == null) DisposableEffect(Unit) { panels++; onDispose { panels-- } }
    // Pulled down with something typed: the panel comes back up, then asks.
    ModalBottomSheet({ if (lose == null || gone != null) close() else { focus.clearFocus(); platform.Foundation.NSLog("ASK pulled down"); scope.launch { try { state.show() } finally { platform.Foundation.NSLog("ASK now"); sure = true } } } }, Modifier.statusBarsPadding().graphicsLayer { alpha = if (gone != null && !state.isVisible) 0f else 1f }, sheetState = state, containerColor = Card, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000),
        contentWindowInsets = { WindowInsets(0) }, dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 20.dp).size(32.dp, 4.dp).background(Outline, CircleShape)) }) {
        if (gone != null) LaunchedEffect(Unit) { try { state.hide() } finally { gone?.invoke() } }
        // The panel has its own focus: the one outside can't put its keyboard away.
        val inside = LocalFocusManager.current; SideEffect { focus = inside }
        // Scrolling the panel puts the keyboard away, as in Apple's own apps. Pulling it down doesn't.
        val nest = remember { object : NestedScrollConnection { override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (source == NestedScrollSource.UserInput && consumed.y != 0f) focus.clearFocus(); return Offset.Zero } } }
        CompositionLocalProvider(LocalPinned provides pinned, LocalLeave provides ::leave) {
            Column((if (gone != null) Modifier.still() else Modifier).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)).padding(horizontal = 16.dp)) {
                val at = rememberScrollState(); val card = Card
                // What scrolls fades out above the buttons, so nothing looks cut off.
                val fade = Modifier.drawWithContent { drawContent(); if (pinned.buttons != null && at.canScrollForward) { val h = 24.dp.toPx(); drawRect(Brush.verticalGradient(listOf(card.copy(alpha = 0f), card), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h)) } }
                Column(Modifier.weight(1f, false).then(fade).nestedScroll(nest).verticalScroll(at).padding(bottom = if (pinned.buttons != null) 4.dp else 16.dp), Arrangement.spacedBy(16.dp), content = content)
                pinned.buttons?.let { b -> Column(Modifier.padding(vertical = 12.dp)) { b() } }
            }
        }
    }
    if (sure) lose?.let { (ask, what) -> Discard(ask, what, { platform.Foundation.NSLog("ASK kept"); sure = false }) { sure = false; close() } }
}

/** Asked over the panel, so what was typed is still there behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Discard(ask: String, what: String, keep: () -> Unit, lose: () -> Unit) = ModalBottomSheet(keep, sheetState = rememberModalBottomSheetState(true), containerColor = Card, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000),
    dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 20.dp).size(32.dp, 4.dp).background(Outline, CircleShape)) }) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Text(ask, style = Head); Text(what, style = Lab, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Discard", modifier = Modifier.weight(1f), quiet = true, onClick = lose); Btn("Keep editing", modifier = Modifier.weight(1f), onClick = keep) }
    }
}
