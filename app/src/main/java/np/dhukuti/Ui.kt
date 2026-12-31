package np.dhukuti

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Whether the app is in light mode. Set when it opens; Android opens it again when the choice or the phone's setting changes. */
var light by mutableStateOf(false)
private fun two(dark: Long, day: Long) = Color(if (light) day else dark)
/** The whole palette, dark then light. Screens use these names and never define a colour of their own. */
val Pri = Color(0xFFDDB03F); val OnPri = Color(0xFF2B1D00) // buttons
val Acc get() = two(0xFFEBCB72, 0xFF7A5200); val Meter get() = two(0xFFE3BC55, 0xFFC8961E) // links and icons, bars
val Pill get() = two(0xFF4C390C, 0xFFF6DF9C); val OnPill get() = two(0xFFFAEBC0, 0xFF4A3300); val Tint get() = two(0xFF36290C, 0xFFFBF0CF)
val Bg get() = two(0xFF0E0C0A, 0xFFFAF6EC); val Card get() = two(0xFF27221E, 0xFFFFFFFF); val Track get() = two(0xFF352F2A, 0xFFFAF6EC)
val Raised get() = two(0xFF352F2A, 0xFFFFFFFF); val Line get() = two(0xFF4A423C, 0xFFEAE1CC); val Outline get() = two(0xFF938A84, 0xFF8C7A67)
val Ink get() = two(0xFFECE7E3, 0xFF241A10); val Ink2 get() = two(0xFFCEC6C0, 0xFF574838); val Ink3 get() = two(0xFFB9AFA7, 0xFF705F4E)
val GreenT get() = two(0xFF81C995, 0xFF1B6E3A); val GreenD get() = two(0xFF1B3D26, 0xFFDCF2E2); val Needs = Color(0xFFFFE27A)
val Bad get() = two(0xFFFF8A8A, 0xFFB3261E); val OnBad get() = two(0xFF3A1F00, 0xFFFFFFFF); val OnBrand = OnPri
val Slot get() = two(0x212B1D00, 0x1C3D2A00)
/** What a gold button is filled with. */
val Fill = Brush.verticalGradient(listOf(Color(0xFFF3D67A), Pri))

/** The polished gold behind a screen's main amount, and where each shade falls. Dark mode's is dimmer. */
val Gold get() = listOf(0f to two(0xFFB08528, 0xFFD2A236), 0.2f to two(0xFFC39A3C, 0xFFE9C765), 0.36f to two(0xFFE2C478, 0xFFFBEBB0), 0.52f to two(0xFFC29737, 0xFFE8C45D),
    0.72f to two(0xFFB18629, 0xFFD3A43A), 0.88f to two(0xFFC69E44, 0xFFEACA6C), 1f to two(0xFFB3892E, 0xFFD8AC43))
/** A shine crosses it at a slant. It is [tall] high and fills from [left] to [right]. It stays still on the screen while its page is [aside], so no line shows between two tabs. */
internal fun DrawScope.gold(tall: Float, aside: Float, left: Float = 0f, right: Float = size.width) {
    val x = 0.883f; val y = 0.469f; val far = (size.width * x + tall * y) / 2; val mid = Offset(size.width / 2 - aside, tall / 2)
    drawRect(Brush.linearGradient(*Gold.toTypedArray(), start = mid - Offset(x * far, y * far), end = mid + Offset(x * far, y * far)), Offset(left, 0f), Size(right - left, tall))
}

val Gs = FontFamily(Font(R.font.gsans_400, FontWeight.Normal), Font(R.font.gsans_500, FontWeight.Medium))
val Num = FontFamily(Font(R.font.inter_500, FontWeight.Medium), Font(R.font.inter_600, FontWeight.SemiBold))
private fun gs(size: Int, line: Int, w: FontWeight = FontWeight.Normal, c: Color = Ink) = TextStyle(fontFamily = Gs, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c)
val Head get() = gs(22, 28); val Title get() = gs(16, 24, FontWeight.Medium); val Name get() = gs(16, 24); val Lab get() = gs(14, 20, c = Ink2)
val LabM get() = gs(14, 20, FontWeight.Medium, Ink2); val Sub get() = gs(12, 16, c = Ink3); val Tiny get() = gs(12, 16, FontWeight.Medium, Ink2)
fun num(size: Int, line: Int, w: FontWeight = FontWeight.SemiBold, c: Color = Ink) = TextStyle(fontFamily = Num, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c, letterSpacing = if (size > 40) (-0.02).em else if (size > 20) (-0.012).em else 0.sp)
val Amt get() = num(16, 24, FontWeight.Medium).copy(fontFeatureSettings = "tnum")

class Cat(@DrawableRes val icon: Int, private val look: () -> Pair<Color, Color>) { val bg get() = look().first; val fg get() = look().second }
val Good get() = GreenD to GreenT; val Info get() = Tint to Acc; val Plain get() = Line to Ink2; val Warn get() = Needs to OnPri
const val UNSORTED = "Not sorted"
val CATS = linkedMapOf(
    "Tea" to Cat(R.drawable.local_cafe_f, { Info }), "Snacks" to Cat(R.drawable.bakery_dining_f, { Info }), "Meat" to Cat(R.drawable.kebab_dining_f, { Info }),
    "Meals" to Cat(R.drawable.restaurant_f, { Info }), "Groceries" to Cat(R.drawable.shopping_basket_f, { Info }),
    "Petrol" to Cat(R.drawable.local_gas_station_f, { Info }), "Servicing" to Cat(R.drawable.two_wheeler_f, { Info }),
    "Incense" to Cat(R.drawable.spa_f, { Info }),
    "Lent" to Cat(R.drawable.handshake_f, { Plain }), "Paid back" to Cat(R.drawable.undo_f, { Plain }), "Other" to Cat(R.drawable.more_horiz_f, { Plain }), "Transfer" to Cat(R.drawable.swap_horiz_f, { Plain }),
    "Income" to Cat(R.drawable.payments_f, { Good }), "Got back" to Cat(R.drawable.south_west_f, { Plain }), "Borrowed" to Cat(R.drawable.handshake_f, { Plain }),
    UNSORTED to Cat(R.drawable.question_mark_f, { Warn }),
)
val OUT_TILES = CATS.keys.take(12)

@Composable fun Ic(@DrawableRes id: Int, tint: Color = Ink2, size: Dp = 24.dp, label: String? = null) = Icon(painterResource(id), label, Modifier.size(size), tint)

@Composable fun Disc(bg: Color, size: Dp = 40.dp, content: @Composable () -> Unit) = Box(Modifier.size(size).background(bg, CircleShape), Alignment.Center) { content() }

@Composable fun CatIcon(name: String, size: Dp = 40.dp) { val c = CATS[name] ?: CATS.getValue("Other"); Disc(c.bg, size) { Ic(c.icon, c.fg, if (size > 40.dp) 24.dp else 20.dp) } }

@Composable fun Money(text: String, style: TextStyle, unit: Int, gap: Dp, tone: Color = Ink2) = Row {
    Text("Nrs.", Modifier.alignByBaseline(), style = num(unit, unit + 4, FontWeight.Medium, tone), maxLines = 1)
    Spacer(Modifier.width(gap)); Text(text, Modifier.alignByBaseline(), style = style, maxLines = 1)
}
/** Money that arrived is green and money that left is red. */
fun tone(sign: String) = when (sign) { "+" -> GreenT; "−" -> Bad; else -> Ink }

private val Lined = compositionLocalOf { false }

@Composable fun Box24(modifier: Modifier = Modifier, pad: Dp = 20.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(pad), content = content)

/** Rows with a thin line between them. Each row draws the line above itself, and the card paints over the first one. */
@Composable fun ListCard(color: Color = Card, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(Lined provides true) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color).drawWithContent { drawContent(); drawRect(color, size = Size(size.width, 1.dp.toPx())) }, content = content)
}

/** The one list row used everywhere. [side] is the space at each end. */
@Composable fun Item(icon: @Composable () -> Unit, name: String, sub: String?, side: Dp = 16.dp, minH: Dp = 64.dp, onClick: (() -> Unit)? = null, below: (@Composable () -> Unit)? = null, lines: Int = 1, end: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).then(if (Lined.current) Modifier.drawBehind { drawRect(Line, Offset(side.toPx(), 0f), Size(size.width - side.toPx() * 2, 1.dp.toPx())) } else Modifier).heightIn(min = minH).padding(horizontal = side, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        icon()
        if (below != null) Column(Modifier.weight(1f)) { Row { Text(name, Modifier.weight(1f), style = Name, maxLines = 1, overflow = TextOverflow.Ellipsis); end() }; below() }
        else { Column(Modifier.weight(1f)) { Text(name, style = Name, maxLines = lines, overflow = TextOverflow.Ellipsis); if (sub != null) Text(sub, style = Sub) }; end() }
    }

@Composable fun Chip(text: String, on: Boolean, round: Dp = 8.dp, color: Color = Ink2, @DrawableRes icon: Int? = null, onClick: () -> Unit) =
    Box(Modifier.clip(RoundedCornerShape(round)).background(if (on) Pill else Color.Transparent).border(1.dp, if (on) Pill else Outline, RoundedCornerShape(round))
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.height(32.dp).padding(horizontal = 14.dp), Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { icon?.let { Ic(it, if (on) OnPill else color, 18.dp) }; Text(text, style = LabM.copy(color = if (on) OnPill else color), maxLines = 1) }
    }

@Composable fun Radio(on: Boolean) = Ic(if (on) R.drawable.radio_button_checked else R.drawable.radio_button_unchecked, if (on) Acc else Ink3, label = if (on) "Chosen" else "Not chosen")

@Composable fun Btn(text: String, filled: Boolean = true, enabled: Boolean = true, color: Color = Acc, modifier: Modifier = Modifier.fillMaxWidth(), quiet: Boolean = false, onClick: () -> Unit) =
    Box(modifier.height(48.dp).clip(CircleShape).background(if (!filled) SolidColor(Color.Transparent) else if (enabled && !quiet) Fill else SolidColor(Line)).clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Text(text, style = LabM.copy(color = if (!filled) color else if (!enabled) Ink3 else if (quiet) Ink else OnPri))
    }

@Composable fun IconBtn(@DrawableRes id: Int, label: String, tint: Color = Ink2, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Ic(id, tint, label = label) }

@Composable fun Split(a: String, b: String) = Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) { Text(a, Modifier.weight(1f), style = LabM); Text(b, style = Amt.copy(fontSize = 14.sp, lineHeight = 20.sp, color = Ink2)) }

@Composable fun Foot(s: String) = Text(s, Modifier.fillMaxWidth(), style = Sub, textAlign = TextAlign.Center)

/** The title stays in the middle: an empty side still takes the width of one button. */
@Composable private fun Bar(title: String, lead: (@Composable () -> Unit)?, action: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val side = Modifier.width(if (lead == null) 48.dp else leadWide())
        Box(side) { lead?.invoke() }; Text(title, Modifier.weight(1f), style = Title, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis); Box(side, Alignment.TopEnd) { action() }
    }

/** The name of the page before, which iPhones show beside the Back arrow. Null on Android and on the tabs. */
val LocalBefore = compositionLocalOf<String?> { null }
@Composable private fun leadWide() = if (LocalBefore.current == null) 48.dp else 104.dp

private fun backBtn(go: (() -> Unit)?, tint: Color? = null): (@Composable () -> Unit)? = go?.let { { LocalBefore.current.let { before ->
    if (before == null) IconBtn(R.drawable.arrow_back, "Back", tint ?: Ink2, it)
    else Row(Modifier.height(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = it).padding(end = 12.dp).semantics(true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.rotate(180f)) { Ic(R.drawable.chevron_right, tint ?: Acc, 32.dp) }; Text(before, style = Name.copy(color = tint ?: Acc), maxLines = 1)
    }
} } }

/** Goes up by one when the open page should go back to its top. Only iPhones ask, with a tap on the clock or on the open tab. */
var toTop by mutableIntStateOf(0)
@Composable private fun ToTop(go: suspend () -> Unit) { val front by rememberUpdatedState(LocalFront.current); val top by rememberUpdatedState(go); LaunchedEffect(Unit) { snapshotFlow { toTop }.drop(1).collect { if (front) launch { top() } } } }

/** The one button that adds a payment. It shrinks to the + away from the top, so it hides less of the list. */
@Composable private fun BoxScope.AddBtn(wide: Boolean, onClick: () -> Unit) =
    Row(Modifier.align(Alignment.BottomEnd).padding(16.dp).shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Fill).clickable(role = Role.Button, onClick = onClick)
        .clearAndSetSemantics { contentDescription = "Add a payment" }.height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.add, OnPri); AnimatedVisibility(wide) { Text("Payment", Modifier.padding(start = 8.dp, end = 4.dp), style = Title.copy(color = OnPri), maxLines = 1, softWrap = false) }
    }

private fun room(add: (() -> Unit)?) = if (add == null) 24.dp else 88.dp

@Composable fun Screen(title: String, action: @Composable () -> Unit = {}, back: (() -> Unit)? = null, add: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    val s = rememberScrollState(); val top by remember { derivedStateOf { s.value == 0 } }
    ToTop { s.animateScrollTo(0) }
    Bar(title, backBtn(back), action)
    Box(Modifier.weight(1f)) {
        Column(Modifier.fillMaxSize().verticalScroll(s).padding(start = 16.dp, end = 16.dp, bottom = room(add)), Arrangement.spacedBy(16.dp), content = content)
        add?.let { AddBtn(top, it) }
    }
}

/** The same screen for lists that can grow long: only the days in view are drawn. */
@Composable fun LongScreen(title: String, back: (() -> Unit)? = null, content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Bar(title, backBtn(back), {})
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = room(null)), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

class Fig(val value: String, val label: String, val go: (() -> Unit)? = null)

/** The height of a [line] of text of this [size], set rather than measured: Android versions measure text slightly differently, which left the tabs uneven. Large text grows less the bigger it already is, so it follows the size. */
@Composable private fun lines(size: Int, line: Int) = with(LocalDensity.current) { size.sp.toDp() } * (line.toFloat() / size)

@Composable private fun Figure(value: String, label: String, m: Modifier) = Column(m.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, style = num(if (value.length > 9) 14 else 18, 24), maxLines = 1); Text(label, style = Sub, maxLines = 1)
}

/** How far the gold top has shrunk, from 0 (open) to 1 (only the title and the card). */
private class Fold(at: Float = 0f) {
    var at by mutableFloatStateOf(at); private var job: Job? = null
    val moving get() = job?.isActive == true
    fun stop() { job?.cancel() }
    fun to(end: Float, scope: CoroutineScope) { stop(); if (at != end) job = scope.launch { animate(at, end, animationSpec = tween(250)) { x, _ -> at = x } } }
}
/** The four tabs share this one, so the gold lines up as they slide, while each list keeps its own place. */
private val tabsFold = Fold()

/** Where the top goes once it's let go part of the way: a flick decides, otherwise the nearer end. [speed] is in dp a second, down being above 0. */
fun rest(at: Float, speed: Float) = if (kotlin.math.abs(speed) > 300) (if (speed > 0) 0f else 1f) else if (at < 0.5f) 0f else 1f
/** A sharp scroll back, in dp a second, that opens the top from anywhere in the list. */
const val SHARP = 2000

/** How far the top has shrunk once a drag moves it [by] pixels, up being below 0. It can lose [range] pixels in all. */
fun fold(at: Float, by: Float, range: Int) = if (range <= 0) at else (at - by / range).coerceIn(0f, 1f)

/** A screen led by one amount on the brand gradient, which runs behind the status bar. [figs] sit on a card across its lower edge. */
@Composable fun HeroScreen(title: String, paisa: Long, caption: String, figs: List<Fig> = emptyList(), back: (() -> Unit)? = null, lead: (@Composable () -> Unit)? = backBtn(back, OnBrand), action: @Composable () -> Unit = {}, add: (() -> Unit)? = null, chart: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val s = rememberScrollState()
    Hero(s, if (back == null) tabsFold else rememberSaveable(saver = Saver({ it.at }, { Fold(it) })) { Fold() }, title, paisa, caption, lead, action, add, chart, { s.animateScrollTo(0) }, if (figs.isEmpty()) null else { {
        figs.forEachIndexed { i, f ->
            if (i > 0) Box(Modifier.padding(vertical = 12.dp).width(1.dp).fillMaxHeight().background(Line))
            Figure(f.value, f.label, Modifier.weight(1f).then(f.go?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier).semantics(true) {})
        }
    } }) { Column(Modifier.fillMaxSize().verticalScroll(s).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = room(add)), Arrangement.spacedBy(16.dp), content = content) }
}

/** The same for a list that can grow long, with choices on the card instead of figures. */
@Composable fun LongHeroScreen(title: String, paisa: Long, caption: String, choices: List<String>, chosen: String, choose: (String) -> Unit, s: LazyListState, lead: (@Composable () -> Unit)?, action: @Composable () -> Unit, add: () -> Unit, chart: @Composable () -> Unit, content: LazyListScope.() -> Unit) {
    Hero(s, tabsFold, title, paisa, caption, lead, action, add, chart, { s.animateScrollToItem(0) }, {
        Row(Modifier.fillMaxSize().padding(6.dp)) { choices.forEach { x ->
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(if (x == chosen) Pill else Color.Transparent).clickable(role = Role.Button) { choose(x) }.semantics { selected = x == chosen }, Alignment.Center) {
                Text(x, style = LabM.copy(color = if (x == chosen) OnPill else Ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } }
    }) { LazyColumn(Modifier.fillMaxSize(), s, PaddingValues(top = 16.dp, bottom = room(add)), verticalArrangement = Arrangement.spacedBy(16.dp), content = content) }
}

/**
 * The gold top above a list. Scrolling up first shrinks it until only the title, with the amount beside it, and the card are left. It opens again once the list is back at its start, or at a sharp scroll back, and never stays part of the way.
 */
@Composable private fun Hero(s: ScrollableState, fold: Fold, title: String, paisa: Long, caption: String, lead: (@Composable () -> Unit)?, action: @Composable () -> Unit, add: (() -> Unit)?, chart: @Composable () -> Unit, top: suspend () -> Unit, card: (@Composable RowScope.() -> Unit)?, list: @Composable () -> Unit) {
    val by = LocalAside.current; val clock = WindowInsets.safeDrawing; val open by remember(fold) { derivedStateOf { fold.at == 0f } }
    // In pixels, open: how tall the gold is, how much the top can shrink, and where the part below the amount starts.
    val tall = remember { mutableIntStateOf(0) }; val range = remember { mutableIntStateOf(0) }; val under = remember { mutableIntStateOf(0) }
    fun Density.slim() = clock.getTop(this) + 56.dp.roundToPx()
    fun gone() = (fold.at * range.intValue).roundToInt()
    val scope = rememberCoroutineScope(); val density = LocalDensity.current; val front = LocalFront.current
    val nest = remember(fold) { object : NestedScrollConnection {
        var speed = 0f
        fun take(y: Float, source: NestedScrollSource): Offset {
            // While it opens or closes by itself only a finger can take over, not the rest of a flick.
            if (source == NestedScrollSource.UserInput) fold.stop() else if (fold.moving) return Offset(0f, y)
            val was = fold.at; fold.at = fold(was, y, range.intValue); return Offset(0f, (was - fold.at) * range.intValue)
        }
        override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0) take(available.y, source) else Offset.Zero
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y > 0) take(available.y, source) else Offset.Zero
        override suspend fun onPreFling(available: Velocity): Velocity {
            speed = available.y / density.density
            if (speed > SHARP) { fold.to(0f, scope); return Velocity.Zero }
            if (fold.at == 0f || fold.at == 1f || kotlin.math.abs(speed) > 1000) return Velocity.Zero
            fold.to(rest(fold.at, speed), scope); return available
        }
        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity { if (!fold.moving && fold.at > 0f && fold.at < 1f) fold.to(rest(fold.at, speed), scope); return Velocity.Zero }
    } }
    // Left part of the way when its page went away.
    LaunchedEffect(front) { if (front && !fold.moving) fold.to(rest(fold.at, 0f), scope) }
    // The amount beside the title comes in once the big one has gone.
    val beside by remember(fold) { derivedStateOf { gone() >= with(density) { 50.dp.toPx() } } }; val join by animateFloatAsState(if (beside) 1f else 0f, tween(200), label = "")
    // Dark clock and battery, as there is always gold behind them.
    if (front) DarkClock()
    ToTop { fold.to(0f, scope); top() }
    val leads = if (lead == null) 48.dp else leadWide()
    val n = kotlin.math.abs(paisa); val size = if (n >= 1_000_000_000) 36 else if (n >= 10_000_000) 44 else 56 // a long amount gets smaller digits, in the same height
    val amount = (if (paisa < 0) "−" else "") + whole(paisa); val high = lines(56, 64); val cardHigh = 24.dp + lines(18, 24) + lines(12, 16)
    Box(Modifier.fillMaxSize().nestedScroll(nest).drawBehind {
        // Past the last tab the page moves off the screen's edge, so the gold and the background carry on beside it.
        val gap = by.gap(); val a = minOf(0f, -gap); val b = maxOf(this.size.width, this.size.width - gap)
        if (gap != 0f) drawRect(Bg, Offset(a, 0f), Size(b - a, this.size.height))
        // Square at the bottom, so its edge runs straight on into the next tab.
        clipRect(a, 0f, b, (tall.intValue - gone()).toFloat()) { gold(tall.intValue.toFloat(), by.aside(), a, b) }
    }) {
        Layout({
            // Rows fade out just below the top instead of being cut off.
            Box(Modifier.drawWithContent { drawContent(); val h = 16.dp.toPx(); drawRect(Brush.verticalGradient(listOf(Bg, Bg.copy(alpha = 0f)), 0f, h), size = Size(this.size.width, h)) }) { list() }
            // Nothing here shows behind the title as it slides away.
            Column(Modifier.drawWithContent { clipRect(top = (slim() - under.intValue + gone()).toFloat(), bottom = this.size.height + 24.dp.toPx()) { this@drawWithContent.drawContent() } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(caption, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp), style = Lab.copy(color = OnBrand), textAlign = TextAlign.Center)
                chart()
                if (card == null) Spacer(Modifier.height(24.dp)) else Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Raised).height(cardHigh), Arrangement.Start, Alignment.CenterVertically, card)
            }
            // Takes touches, so nothing hidden behind the title can be tapped.
            Row(Modifier.pointerInput(Unit) {}.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), Arrangement.SpaceBetween, Alignment.Bottom) { Box(Modifier.height(48.dp).widthIn(min = 48.dp)) { lead?.invoke() }; Box(Modifier.size(48.dp)) { action() } }
            Text(title, style = Title.copy(color = OnBrand), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Nrs.", style = num(22, 26, FontWeight.Medium, OnBrand), maxLines = 1)
            Text(amount, style = num(size, 64, c = OnBrand).copy(letterSpacing = (-0.02).em), maxLines = 1)
            Text("Nrs. $amount", style = num(16, 24, c = OnBrand), maxLines = 1)
            // The top isn't part of the list, but dragging it scrolls the list all the same.
            Spacer(Modifier.scrollable(s, Orientation.Vertical, reverseDirection = true))
        }) { m, k ->
            val w = k.maxWidth; val slim = slim(); val top = slim - 56.dp.roundToPx(); val free = Constraints(maxWidth = w)
            val unit = m[4].measure(free); val digits = m[5].measure(free); val rest = m[1].measure(Constraints(minWidth = w, maxWidth = w))
            val space = 8.dp.toPx(); val sides = (leads * 2 + 16.dp).toPx(); val gap = 6.dp.toPx(); val small = m[6].measure(free)
            // Side by side, the title and the amount fit between the two buttons.
            val name = m[3].measure(Constraints(maxWidth = (w - sides - space - small.width).toInt().coerceAtLeast(0)))
            under.intValue = top + (64.dp + high).roundToPx(); val full = under.intValue + rest.height
            tall.intValue = full - if (card == null) 0 else 32.dp.roundToPx()
            range.intValue = (full - slim - if (card == null) 0 else (8.dp + cardHigh).roundToPx()).coerceAtLeast(0)
            val end = full - gone()
            val body = m[0].measure(Constraints.fixed(w, (k.maxHeight - end).coerceAtLeast(0))); val buttons = m[2].measure(Constraints.fixed(w, slim)); val drag = m[7].measure(Constraints.fixed(w, end))
            layout(w, k.maxHeight) {
                // The big amount rises with everything below it, shrinking and fading in the middle before it reaches the title.
                val up = (gone() / 50.dp.toPx()).coerceAtMost(1f); val by = 1 - 0.4f * up; val nameY = top + (32 - 4 * up).dp.toPx() - name.height / 2f
                val line = top + 64.dp.toPx() + (high.toPx() - digits.height) / 2 + digits[FirstBaseline] - gone(); val at = (w - (unit.width + gap + digits.width) * by) / 2
                body.place(0, end); drag.place(0, 0); rest.place(0, under.intValue - gone()); buttons.place(0, ((4 - 4 * up).dp.toPx()).roundToInt())
                fun Placeable.put(x: Float, y: Float, by: Float = 1f, seen: Float = 1f) = placeWithLayer(0, 0) { translationX = x; translationY = y; scaleX = by; scaleY = by; alpha = seen; transformOrigin = TransformOrigin(0f, 0f) }
                unit.put(at, line - unit[FirstBaseline] * by, by, 1 - up); digits.put(at + (unit.width + gap) * by, line - digits[FirstBaseline] * by, by, 1 - up)
                val left = (w - name.width - (space + small.width) * join) / 2
                name.put(left, nameY); small.put(left + name.width + space, nameY + name[FirstBaseline] - small[FirstBaseline], seen = join)
            }
        }
        add?.let { AddBtn(open, it) }
    }
}

const val DARK = 0.95f
const val SOFT = 0.45f
/** One place in a chart on the gold: its [bars] side by side, each an amount and how dark it is. [say] is read aloud. */
class Spot(val label: String, val say: String, val bars: List<Pair<Long, Float>>, val on: Boolean = false, val pick: (() -> Unit)? = null)

/** The chart on the gold, the same height on every tab so the gold lines up as they slide. */
@Composable fun Spots(l: List<Spot>) = Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    val max = l.maxOf { x -> x.bars.maxOfOrNull { it.first } ?: 0 }.coerceAtLeast(1); val h = 72.dp
    l.forEach { x ->
        Column(Modifier.weight(1f).then(x.pick?.let { Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = it) } ?: Modifier)
            .clearAndSetSemantics { if (x.say.isNotEmpty()) contentDescription = x.say; if (x.pick != null) selected = x.on }, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) { x.bars.ifEmpty { listOf(0L to SOFT) }.forEach { (n, shade) ->
                val round = RoundedCornerShape(if (x.bars.size > 2) 4.dp else 10.dp)
                Box(Modifier.weight(1f).height(h).background(Slot, round), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth().height(if (n == 0L) 0.dp else maxOf(6.dp, h * (n.toFloat() / max))).background(OnBrand.copy(alpha = shade), round)) }
            } }
            Text(x.label, Modifier.padding(top = 8.dp).height(lines(12, 16)), style = Sub.copy(color = OnBrand, fontWeight = if (x.on) FontWeight.Bold else null), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}
