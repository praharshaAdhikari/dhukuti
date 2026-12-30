package np.dhukuti

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round

/** An iPhone's page slide, as Ionic and React Navigation copy it: this curve, with the page beneath moving 30% as far. */
const val SLIDE = 500
private val CURVE = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private const val BENEATH = 0.3f

val TABS = listOf("home", "trends", "friends", "activity")
enum class Go { Push, Pop, Switch }

/** Opening a page pushes it on top, going to one it came from pops it, and tabs switch side by side. */
fun way(from: String, to: String, up: (String) -> String) =
    if (to in generateSequence(from) { if (it in TABS) null else up(it) }.drop(1)) Go.Pop else if (to in TABS) Go.Switch else Go.Push

/** Which side a tab comes in from: 1 for the right, -1 for the left. A page counts as the tab it was opened from. */
fun side(from: String, to: String, up: (String) -> String) = if (TABS.indexOf(to) > TABS.indexOf(generateSequence(from) { if (it in TABS) null else up(it) }.last())) 1 else -1

/** Whether letting go turns to the next tab: a flick decides, otherwise how far it was pulled. [speed] is in screen widths a second, above 0 towards the next tab. */
fun turns(pulled: Float, speed: Float) = pulled > 0 && if (abs(speed) > 1) speed > 0 else pulled > 0.4f

/**
 * How far a page gives when it's pulled past the last one. [room] is how far the finger could go before the screen ends.
 * It gets harder all the way and stops just as the finger gets there, so the page ends the pull and not the screen. All in screen widths.
 */
fun rubber(pulled: Float, room: Float): Float { val far = abs(pulled).coerceAtMost(room); return if (far == 0f) 0f else (if (pulled < 0) -1 else 1) * 0.25f * (far - far * far / room / 2) }

/** Where a page is while tabs slide, in pixels: how far it is [aside], and how wide the [gap] is beside it past the last tab. Above 0 is to the right. */
class Aside(val aside: () -> Float = { 0f }, val gap: () -> Float = { 0f })
val LocalAside = staticCompositionLocalOf { Aside() }

/** Whether pages slide. Otherwise they change at once, which costs the phone nothing extra. */
object Smooth {
    private var rough = 0
    /** Three slides in a row under 40 frames a second, and the phone is left alone until the app restarts. */
    fun saw(frames: Int, nanos: Long) { if (rough < 3 && frames > 0) rough = if (frames * 1e9 / nanos < 40) rough + 1 else 0 }
    val able get() = rough < 3
    fun ok(c: Context) = able && ValueAnimator.areAnimatorsEnabled() && !c.getSystemService(ActivityManager::class.java).isLowRamDevice && !c.getSystemService(PowerManager::class.java).isPowerSaveMode
}

/** False for a page that is leaving, or only showing beneath a swipe. */
val LocalFront = compositionLocalOf { true }

/** Ignores touches, so a page or panel on its way out can't save something twice. */
fun Modifier.still() = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }

/** Two pages while one covers the other, or two tabs passing side by side when [side] isn't 0. [x] is how far the upper one is moved aside: 0 in place, 1 gone. */
private class Slide(val lower: String?, val upper: String, val side: Int = 0, x: Float = 0f) { val x = Animatable(x) }

/**
 * Shows [page] and slides between pages. Only layers move, so nothing is measured or composed again during a slide.
 * The page beneath a swipe follows the finger from Android 14; older phones play the same slide once Back is pressed.
 * The tabs can also be swiped, anywhere but the edges, which are Android's own Back, and the list stays still meanwhile. Past the first or last one the page gives a little and glides back.
 */
@Composable fun Pages(page: String, up: (String) -> String, barred: (String) -> Boolean, back: () -> Unit, go: (String) -> Unit, bar: @Composable () -> Unit, content: @Composable (String) -> Unit) {
    val c = LocalContext.current; val saved = rememberSaveableStateHolder(); val width = remember { intArrayOf(1) }
    var was by remember { mutableStateOf(page) }; var pulling by remember { mutableStateOf(false) }
    var s by remember { mutableStateOf(Slide(null, page)) }
    if (page != was) {
        // The same two pages already moving means a swipe or a change of mind: carry on from where they are.
        val same = s.lower == page && s.upper == was || s.lower == was && s.upper == page
        s = if (!Smooth.ok(c)) Slide(null, page) else when (way(was, page, up)) {
            Go.Pop -> if (same) s else Slide(page, was)
            Go.Push -> if (same && s.side == 0) s else Slide(was, page, x = 1f)
            Go.Switch -> if (same && s.side != 0) s else Slide(was, page, side(was, page, up), 1f)
        }
        was = page
    }
    // A page that was closed opens afresh next time. The ones beneath and the tabs keep their place.
    val before = remember { arrayOf(page) }
    LaunchedEffect(page) { if (way(before[0], page, up) == Go.Pop) saved.removeState(before[0]); before[0] = page }
    LaunchedEffect(s, page, pulling) {
        if (pulling || s.lower == null) return@LaunchedEffect
        var n = 0; var start = 0L
        s.x.animateTo(if (page == s.upper) 0f else 1f, tween(if (s.side != 0) 350 else SLIDE, easing = CURVE)) { if (start == 0L) start = System.nanoTime() else n++ }
        if (s.side == 0) Smooth.saw(n, System.nanoTime() - start)
        s = Slide(null, page)
    }
    PredictiveBackHandler(page != "home") { events ->
        val slides = page !in TABS && Smooth.ok(c); val to = up(page)
        try {
            events.collect { e ->
                if (slides) {
                    if (s.lower != to || s.upper != page || s.side != 0) s = Slide(to, page)
                    pulling = true; s.x.snapTo(pulled(e, width[0]))
                }
            }
            back()
        } catch (x: CancellationException) { /* Let go too early: the page slides back. */ }
        pulling = false
    }
    val scope = rememberCoroutineScope(); val edges = WindowInsets.systemGestures; val turn by rememberUpdatedState(go)
    // How far the page has given past the first tab (above 0) or the last (below), in screen widths.
    val past = remember { Animatable(0f) }
    val swipe = Modifier.pointerInput(page) {
        if (page !in TABS) return@pointerInput
        val at = TABS.indexOf(page); val speed = VelocityTracker(); var d = 0f; var start = 0f
        fun drop() { pulling = false; scope.launch { past.animateTo(0f, spring(stiffness = 600f)) } }
        fun pull(by: Float) {
            d += by
            val side = if (d < 0) 1 else -1; val to = TABS.getOrNull(at + side)
            val over = if (to == null) rubber(d / size.width, (if (d > 0) size.width - start else start) / size.width) else 0f
            if (over != 0f || past.value != 0f) scope.launch { past.snapTo(over) }
            if (to == null) { pulling = false; return }
            if (s.lower != page || s.upper != to || s.side == 0) s = Slide(page, to, side, 1f)
            if (s.lower == page) { pulling = true; val x = s.x; scope.launch { x.snapTo((1 - abs(d) / size.width).coerceIn(0f, 1f)) } }
        }
        try {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false).position
                if (down.x <= edges.getLeft(this, LayoutDirection.Ltr) || down.x >= size.width - edges.getRight(this, LayoutDirection.Ltr)) return@awaitEachGesture
                var first = 0f
                // Null once the list has started scrolling, so the first direction wins either way.
                val id = awaitHorizontalTouchSlopOrCancellation(currentEvent.changes[0].id) { e, over -> e.consume(); first = over }?.id
                if (id == null || !Smooth.ok(c)) return@awaitEachGesture
                d = 0f; start = down.x; speed.resetTracking(); pull(first)
                while (true) {
                    // Taken on the way down to the page, before its list can see it and scroll too.
                    val all = awaitPointerEvent(PointerEventPass.Initial).changes; val e = all.firstOrNull { it.id == id } ?: break
                    val lost = e.isConsumed; val by = e.positionChange().x; all.forEach { it.consume() }
                    if (lost) break
                    speed.addPosition(e.uptimeMillis, e.position)
                    if (e.pressed) pull(by) else { if (pulling && turns(abs(d) / size.width, -speed.calculateVelocity().x * s.side / size.width)) turn(s.upper); break }
                }
                drop()
            }
        } finally { drop() }
    }
    // Whole pixels, so no line shows where two tabs meet.
    fun gap() = round(past.value * width[0])
    fun aside(p: String) = gap() + if (s.side == 0 || s.lower == null) 0f else round(s.side * s.x.value * width[0]) - if (p == s.lower) s.side * width[0] else 0
    val lower = s.lower; val upper = s.upper; val pages = listOfNotNull(lower, upper); val hasBar = pages.any(barred)
    Layout({
        pages.forEach { p -> key(p) {
            Box(Modifier.background(Bg).then(if (barred(p)) Modifier else Modifier.navigationBarsPadding()).then(if (p == page) Modifier else Modifier.still())) {
                CompositionLocalProvider(LocalFront provides (p == page), LocalAside provides remember { Aside({ aside(p) }, ::gap) }) { saved.SaveableStateProvider(p) { content(p) } }
            }
        } }
        if (lower != null) Spacer(Modifier.background(Color.Black))
        if (hasBar) Box { bar() }
    }, swipe) { m, k ->
        val w = k.maxWidth; val h = k.maxHeight; width[0] = w; val slide = s; val x = slide.x
        val foot = if (hasBar) m.last().measure(Constraints(maxWidth = w)) else null
        // While the app opens, Android can measure it at no height at all, less than the tabs need.
        val put = pages.mapIndexed { i, p -> m[i].measure(Constraints.fixed(w, (h - if (barred(p)) foot!!.height else 0).coerceAtLeast(0))) }
        val dim = if (lower != null) m[pages.size].measure(Constraints.fixed(w, h)) else null
        val low = { if (slide.side == 0) -BENEATH * (1 - x.value) * w else aside(lower!!) }; val high = { if (slide.side == 0) x.value * w + gap() else aside(upper) }
        layout(w, h) {
            if (lower != null) put[0].placeWithLayer(0, 0, 0f) { translationX = low() }
            dim?.placeWithLayer(0, 0, 2f) { alpha = if (slide.side != 0) 0f else (if (light) 0.1f else 0.3f) * (1 - x.value) }
            put.last().placeWithLayer(0, 0, 3f) { translationX = high() }
            // The tabs stay put between two pages that both have them, and otherwise move with the page that does.
            val stays = pages.all(barred); val under = !stays && lower != null && barred(lower)
            foot?.placeWithLayer(0, h - foot.height, if (under) 1f else 4f) { translationX = if (stays) 0f else if (under) low() else high() }
        }
    }
}

/** How far the finger has dragged the page, from either edge. */
private fun pulled(e: BackEventCompat, w: Int) = (if (e.touchX.isNaN()) e.progress else if (e.swipeEdge == BackEventCompat.EDGE_LEFT) e.touchX / w else 1 - e.touchX / w).coerceIn(0f, 1f)
