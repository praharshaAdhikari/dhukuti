package np.dhukuti

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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

val Bg = Color(0xFF131314); val Card = Color(0xFF1E1F20); val Track = Color(0xFF28292B); val Line = Color(0xFF37393B)
val Ink = Color(0xFFE3E3E3); val Ink2 = Color(0xFFC4C7C5); val Ink3 = Color(0xFF9A9D9B); val Outline = Color(0xFF8E918F)
val Pri = Color(0xFFA8C7FA); val OnPri = Color(0xFF062E6F); val Pill = Color(0xFF004A77); val OnPill = Color(0xFFC2E7FF)
val BarOff = Color(0xFF41618F); val BarOn = Color(0xFF669DF6); val GreenT = Color(0xFF81C995); val Blue = Color(0xFF4285F4); val Bad = Color(0xFFF28B82)

val Gs = FontFamily(Font(R.font.gsans_400, FontWeight.Normal), Font(R.font.gsans_500, FontWeight.Medium))
val Num = FontFamily(Font(R.font.inter_500, FontWeight.Medium), Font(R.font.inter_600, FontWeight.SemiBold))
private fun gs(size: Int, line: Int, w: FontWeight = FontWeight.Normal, c: Color = Ink) = TextStyle(fontFamily = Gs, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c)
val Head = gs(22, 28); val Title = gs(16, 24, FontWeight.Medium); val Name = gs(16, 24); val Lab = gs(14, 20, c = Ink2)
val LabM = gs(14, 20, FontWeight.Medium, Ink2); val Sub = gs(12, 16, c = Ink3); val Tiny = gs(12, 16, FontWeight.Medium, Ink2)
fun num(size: Int, line: Int, w: FontWeight = FontWeight.SemiBold, c: Color = Ink) = TextStyle(fontFamily = Num, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c, letterSpacing = if (size > 40) (-0.02).em else if (size > 20) (-0.012).em else 0.sp)
val Amt = num(16, 24, FontWeight.Medium).copy(fontFeatureSettings = "tnum")

class Cat(@DrawableRes val icon: Int, val bg: Color, val fg: Color, val group: String? = null)
private val B = Color(0xFF1F3760) to Pri; private val G = Color(0xFF1B3D26) to GreenT; private val N = Line to Ink2
val Good = G; val Info = B; val Plain = N
private fun cat(icon: Int, c: Pair<Color, Color>, group: String? = null) = Cat(icon, c.first, c.second, group)
const val UNSORTED = "Not sorted"
val CATS = linkedMapOf(
    "Tea" to cat(R.drawable.local_cafe_f, B, "Food"), "Snacks" to cat(R.drawable.bakery_dining_f, B, "Food"), "Meat" to cat(R.drawable.kebab_dining_f, B, "Food"),
    "Meals" to cat(R.drawable.restaurant_f, B, "Food"), "Groceries" to cat(R.drawable.shopping_basket_f, B, "Food"),
    "Petrol" to cat(R.drawable.local_gas_station_f, G, "Bike"), "Servicing" to cat(R.drawable.two_wheeler_f, G, "Bike"),
    "Incense" to cat(R.drawable.spa_f, Color(0xFF4A3A08) to Color(0xFFFDD663), "Incense"),
    "Lent" to cat(R.drawable.handshake_f, N), "Paid back" to cat(R.drawable.undo_f, N), "Other" to cat(R.drawable.more_horiz_f, N, "Other"), "Transfer" to cat(R.drawable.swap_horiz_f, N),
    "Income" to cat(R.drawable.payments_f, G), "Got back" to cat(R.drawable.south_west_f, N), "Borrowed" to cat(R.drawable.handshake_f, N),
    UNSORTED to cat(R.drawable.question_mark_f, Color(0xFF522622) to Color(0xFFF28B82), UNSORTED),
)
val OUT_TILES = CATS.keys.take(12)
val GROUP_ICON = mapOf("Food" to "Meals", "Bike" to "Servicing")

@Composable fun Ic(@DrawableRes id: Int, tint: Color = Ink2, size: Dp = 24.dp, label: String? = null) = Icon(painterResource(id), label, Modifier.size(size), tint)

@Composable fun Disc(bg: Color, size: Dp = 40.dp, content: @Composable () -> Unit) = Box(Modifier.size(size).background(bg, CircleShape), Alignment.Center) { content() }

@Composable fun CatIcon(name: String, size: Dp = 40.dp) { val c = CATS[name] ?: CATS.getValue("Other"); Disc(c.bg, size) { Ic(c.icon, c.fg, if (size > 40.dp) 24.dp else 20.dp) } }

@Composable fun Money(text: String, style: TextStyle, unit: Int, gap: Dp) = Row {
    Text("Nrs.", Modifier.alignByBaseline(), style = num(unit, unit + 4, FontWeight.Medium, Ink2), maxLines = 1)
    Spacer(Modifier.width(gap)); Text(text, Modifier.alignByBaseline(), style = style, maxLines = 1)
}
@Composable fun Hero(paisa: Long) = Money((if (paisa < 0) "−" else "") + whole(paisa), if (kotlin.math.abs(paisa) >= 10_000_000) num(36, 56).copy(letterSpacing = (-0.02).em) else num(48, 56), 20, 6.dp)

@Composable fun Box24(modifier: Modifier = Modifier, pad: Dp = 20.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(pad), content = content)

@Composable fun ListCard(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(vertical = 4.dp), content = content)

/** The one list row used everywhere. [side] is the space at each end. */
@Composable fun Item(icon: @Composable () -> Unit, name: String, sub: String?, side: Dp = 16.dp, minH: Dp = 64.dp, onClick: (() -> Unit)? = null, below: (@Composable () -> Unit)? = null, end: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = minH).padding(horizontal = side, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        icon()
        if (below != null) Column(Modifier.weight(1f)) { Row { Text(name, Modifier.weight(1f), style = Name, maxLines = 1, overflow = TextOverflow.Ellipsis); end() }; below() }
        else { Column(Modifier.weight(1f)) { Text(name, style = Name, maxLines = 1, overflow = TextOverflow.Ellipsis); if (sub != null) Text(sub, style = Sub) }; end() }
    }

@Composable fun Chip(text: String, on: Boolean, round: Dp = 8.dp, color: Color = Ink2, @DrawableRes icon: Int? = null, onClick: () -> Unit) =
    Box(Modifier.clip(RoundedCornerShape(round)).background(if (on) Pill else Color.Transparent).border(1.dp, if (on) Pill else Color(0xFF5F6368), RoundedCornerShape(round))
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.height(32.dp).padding(horizontal = 14.dp), Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { icon?.let { Ic(it, if (on) OnPill else color, 18.dp) }; Text(text, style = LabM.copy(color = if (on) OnPill else color), maxLines = 1) }
    }

@Composable fun Radio(on: Boolean) = Ic(if (on) R.drawable.radio_button_checked else R.drawable.radio_button_unchecked, if (on) Pri else Ink3, label = if (on) "Chosen" else "Not chosen")

@Composable fun Btn(text: String, filled: Boolean = true, enabled: Boolean = true, color: Color = Pri, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(if (!filled) Color.Transparent else if (enabled) Pri else Line).clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Text(text, style = LabM.copy(color = if (!filled) color else if (enabled) OnPri else Ink3))
    }

@Composable fun IconBtn(@DrawableRes id: Int, label: String, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Ic(id, label = label) }

@Composable fun Split(a: String, b: String) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp)) { Text(a, Modifier.weight(1f), style = LabM); Text(b, style = Amt.copy(fontSize = 14.sp, lineHeight = 20.sp, color = Ink2)) }

@Composable fun Foot(s: String) = Text(s, Modifier.fillMaxWidth(), style = Sub, textAlign = TextAlign.Center)

@Composable private fun Bar(title: String, action: @Composable () -> Unit, back: (() -> Unit)?) =
    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = if (back == null) 16.dp else 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { back?.let { IconBtn(R.drawable.arrow_back, "Back", it); Spacer(Modifier.width(4.dp)) }; Text(title, Modifier.weight(1f), style = Head); action() }

@Composable fun Screen(title: String, action: @Composable () -> Unit = {}, back: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Bar(title, action, back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), Arrangement.spacedBy(16.dp), content = content)
}

/** The same screen for lists that can grow long: only the days in view are drawn. */
@Composable fun LongScreen(title: String, action: @Composable () -> Unit = {}, back: (() -> Unit)? = null, content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Bar(title, action, back)
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}
