package np.dhukuti

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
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
import androidx.core.view.WindowCompat

/** Whether the app is in light mode. Set when it opens; Android opens it again when the choice or the phone's setting changes. */
var light = false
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
/** A shine crosses it at a slant. */
private fun DrawScope.gold() {
    val x = 0.883f; val y = 0.469f; val far = (size.width * x + size.height * y) / 2
    drawRect(Brush.linearGradient(*Gold.toTypedArray(), start = center - Offset(x * far, y * far), end = center + Offset(x * far, y * far)))
}

val Gs = FontFamily(Font(R.font.gsans_400, FontWeight.Normal), Font(R.font.gsans_500, FontWeight.Medium))
val Num = FontFamily(Font(R.font.inter_500, FontWeight.Medium), Font(R.font.inter_600, FontWeight.SemiBold))
private fun gs(size: Int, line: Int, w: FontWeight = FontWeight.Normal, c: Color = Ink) = TextStyle(fontFamily = Gs, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c)
val Head get() = gs(22, 28); val Title get() = gs(16, 24, FontWeight.Medium); val Name get() = gs(16, 24); val Lab get() = gs(14, 20, c = Ink2)
val LabM get() = gs(14, 20, FontWeight.Medium, Ink2); val Sub get() = gs(12, 16, c = Ink3); val Tiny get() = gs(12, 16, FontWeight.Medium, Ink2)
fun num(size: Int, line: Int, w: FontWeight = FontWeight.SemiBold, c: Color = Ink) = TextStyle(fontFamily = Num, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c, letterSpacing = if (size > 40) (-0.02).em else if (size > 20) (-0.012).em else 0.sp)
val Amt get() = num(16, 24, FontWeight.Medium).copy(fontFeatureSettings = "tnum")

class Cat(@DrawableRes val icon: Int, private val look: () -> Pair<Color, Color>, val group: String? = null) { val bg get() = look().first; val fg get() = look().second }
val Good get() = GreenD to GreenT; val Info get() = Tint to Acc; val Plain get() = Line to Ink2; val Warn get() = Needs to OnPri
const val UNSORTED = "Not sorted"
val CATS = linkedMapOf(
    "Tea" to Cat(R.drawable.local_cafe_f, { Info }, "Food"), "Snacks" to Cat(R.drawable.bakery_dining_f, { Info }, "Food"), "Meat" to Cat(R.drawable.kebab_dining_f, { Info }, "Food"),
    "Meals" to Cat(R.drawable.restaurant_f, { Info }, "Food"), "Groceries" to Cat(R.drawable.shopping_basket_f, { Info }, "Food"),
    "Petrol" to Cat(R.drawable.local_gas_station_f, { Info }, "Bike"), "Servicing" to Cat(R.drawable.two_wheeler_f, { Info }, "Bike"),
    "Incense" to Cat(R.drawable.spa_f, { Info }, "Incense"),
    "Lent" to Cat(R.drawable.handshake_f, { Plain }), "Paid back" to Cat(R.drawable.undo_f, { Plain }), "Other" to Cat(R.drawable.more_horiz_f, { Plain }, "Other"), "Transfer" to Cat(R.drawable.swap_horiz_f, { Plain }),
    "Income" to Cat(R.drawable.payments_f, { Good }), "Got back" to Cat(R.drawable.south_west_f, { Plain }), "Borrowed" to Cat(R.drawable.handshake_f, { Plain }),
    UNSORTED to Cat(R.drawable.question_mark_f, { Warn }, UNSORTED),
)
val OUT_TILES = CATS.keys.take(12)
val GROUP_ICON = mapOf("Food" to "Meals", "Bike" to "Servicing")

@Composable fun Ic(@DrawableRes id: Int, tint: Color = Ink2, size: Dp = 24.dp, label: String? = null) = Icon(painterResource(id), label, Modifier.size(size), tint)

@Composable fun Disc(bg: Color, size: Dp = 40.dp, content: @Composable () -> Unit) = Box(Modifier.size(size).background(bg, CircleShape), Alignment.Center) { content() }

@Composable fun CatIcon(name: String, size: Dp = 40.dp) { val c = CATS[name] ?: CATS.getValue("Other"); Disc(c.bg, size) { Ic(c.icon, c.fg, if (size > 40.dp) 24.dp else 20.dp) } }

@Composable fun Money(text: String, style: TextStyle, unit: Int, gap: Dp, tone: Color = Ink2) = Row {
    Text("Nrs.", Modifier.alignByBaseline(), style = num(unit, unit + 4, FontWeight.Medium, tone), maxLines = 1)
    Spacer(Modifier.width(gap)); Text(text, Modifier.alignByBaseline(), style = style, maxLines = 1)
}
/** Money that arrived is green and money that left is red. */
fun tone(sign: String) = when (sign) { "+" -> GreenT; "−" -> Bad; else -> Ink }

@Composable fun Box24(modifier: Modifier = Modifier, pad: Dp = 20.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(pad), content = content)

private val Lined = compositionLocalOf { false }

/** Rows with a thin line between them. Each row draws the line above itself, and the card paints over the first one. */
@Composable fun ListCard(color: Color = Card, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(Lined provides true) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color).drawWithContent { drawContent(); drawRect(color, size = Size(size.width, 1.dp.toPx())) }, content = content)
}

/** The one list row used everywhere. [side] is the space at each end. */
@Composable fun Item(icon: @Composable () -> Unit, name: String, sub: String?, side: Dp = 16.dp, minH: Dp = 64.dp, onClick: (() -> Unit)? = null, below: (@Composable () -> Unit)? = null, end: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).then(if (Lined.current) Modifier.drawBehind { drawRect(Line, Offset(side.toPx(), 0f), Size(size.width - side.toPx() * 2, 1.dp.toPx())) } else Modifier).heightIn(min = minH).padding(horizontal = side, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        icon()
        if (below != null) Column(Modifier.weight(1f)) { Row { Text(name, Modifier.weight(1f), style = Name, maxLines = 1, overflow = TextOverflow.Ellipsis); end() }; below() }
        else { Column(Modifier.weight(1f)) { Text(name, style = Name, maxLines = 1, overflow = TextOverflow.Ellipsis); if (sub != null) Text(sub, style = Sub) }; end() }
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
@Composable private fun Bar(title: String, lead: (@Composable () -> Unit)?, action: @Composable () -> Unit, tint: Color = Ink) =
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(48.dp)) { lead?.invoke() }; Text(title, Modifier.weight(1f), style = Title.copy(color = tint), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis); Box(Modifier.width(48.dp)) { action() }
    }

private fun backBtn(go: (() -> Unit)?, tint: Color = Ink2): (@Composable () -> Unit)? = go?.let { { IconBtn(R.drawable.arrow_back, "Back", tint, it) } }

/** The one button that adds a payment. It shrinks to the + away from the top, so it hides less of the list. */
@Composable private fun BoxScope.AddBtn(wide: Boolean, onClick: () -> Unit) =
    Row(Modifier.align(Alignment.BottomEnd).padding(16.dp).shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Fill).clickable(role = Role.Button, onClick = onClick)
        .clearAndSetSemantics { contentDescription = "Add a payment" }.height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.add, OnPri); AnimatedVisibility(wide) { Text("Payment", Modifier.padding(start = 8.dp, end = 4.dp), style = Title.copy(color = OnPri), maxLines = 1, softWrap = false) }
    }

private fun room(add: (() -> Unit)?) = if (add == null) 24.dp else 88.dp

@Composable fun Screen(title: String, action: @Composable () -> Unit = {}, back: (() -> Unit)? = null, add: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    val s = rememberScrollState(); val top by remember { derivedStateOf { s.value == 0 } }
    Bar(title, backBtn(back), action)
    Box(Modifier.weight(1f)) {
        Column(Modifier.fillMaxSize().verticalScroll(s).padding(start = 16.dp, end = 16.dp, bottom = room(add)), Arrangement.spacedBy(16.dp), content = content)
        add?.let { AddBtn(top, it) }
    }
}

/** The same screen for lists that can grow long: only the days in view are drawn. */
@Composable fun LongScreen(title: String, back: (() -> Unit)? = null, add: (() -> Unit)? = null, content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    val s = rememberLazyListState(); val top by remember { derivedStateOf { s.firstVisibleItemIndex == 0 && s.firstVisibleItemScrollOffset == 0 } }
    Bar(title, backBtn(back), {})
    Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), s, PaddingValues(start = 16.dp, end = 16.dp, bottom = room(add)), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
        add?.let { AddBtn(top, it) }
    }
}

class Fig(val value: String, val label: String, val go: (() -> Unit)? = null)

/** A screen led by one amount on the brand gradient, which runs behind the status bar. [figs] sit on a card across its lower edge. */
@Composable fun HeroScreen(title: String, paisa: Long, caption: String, figs: List<Fig> = emptyList(), back: (() -> Unit)? = null, lead: (@Composable () -> Unit)? = backBtn(back, OnBrand), action: @Composable () -> Unit = {}, add: (() -> Unit)? = null, chart: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    val s = rememberScrollState(); val top by remember { derivedStateOf { s.value == 0 } }
    // Dark clock and battery on the gold, and back to the mode's own once it moves away.
    LocalActivity.current?.window?.let { w -> DisposableEffect(top) {
        val bar = WindowCompat.getInsetsController(w, w.decorView); bar.isAppearanceLightStatusBars = light || top
        onDispose { bar.isAppearanceLightStatusBars = light }
    } }
    Column(Modifier.fillMaxSize().verticalScroll(s).padding(bottom = room(add)), Arrangement.spacedBy(16.dp)) {
        Box {
            Box(Modifier.matchParentSize().padding(bottom = if (figs.isEmpty()) 0.dp else 32.dp).clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).drawBehind { gold() })
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Bar(title, lead, action, OnBrand)
                val n = kotlin.math.abs(paisa)
                Money((if (paisa < 0) "−" else "") + whole(paisa), if (n >= 1_000_000_000) num(36, 64, c = OnBrand).copy(letterSpacing = (-0.02).em) else num(if (n >= 10_000_000) 44 else 56, 64, c = OnBrand), 22, 6.dp, OnBrand)
                Text(caption, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp), style = Lab.copy(color = OnBrand), textAlign = TextAlign.Center)
                chart()
                if (figs.isEmpty()) Spacer(Modifier.height(24.dp)) else Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Raised).height(IntrinsicSize.Min)) {
                    figs.forEachIndexed { i, f ->
                        if (i > 0) Box(Modifier.padding(vertical = 12.dp).width(1.dp).fillMaxHeight().background(Line))
                        Column(Modifier.weight(1f).then(f.go?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier).semantics(true) {}.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(f.value, style = num(if (f.value.length > 9) 14 else 18, 24), maxLines = 1); Text(f.label, style = Sub, maxLines = 1)
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), content = content)
    }
    // Keeps the clock and battery readable once the list has moved up behind them.
    if (!top) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.safeDrawing).background(Bg.copy(alpha = 0.85f)))
    add?.let { AddBtn(top, it) }
}
