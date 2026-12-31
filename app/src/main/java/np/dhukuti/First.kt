package np.dhukuti

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlin.math.ceil
import kotlin.math.floor

/** What someone new goes through. Reading the screen needs a permission first, and a first update once it's there. */
enum class Stage { Hello, Accounts, Way, File, Permission, Update }
fun steps(filesOnly: Boolean, reads: Boolean, reader: Boolean) = listOfNotNull(Stage.Hello, Stage.Accounts, Stage.Way.takeUnless { filesOnly },
    if (filesOnly || !reads) Stage.File else if (reader) Stage.Update else Stage.Permission)

/** "eSewa, Nabil and Sanima" */
fun names(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + " and " + l.last()

/** Where the clock or the camera beside it ends. The space above a title counts from there, so it looks as tall as the space below. An iPhone's island hangs lower than its clock. */
@Composable private fun clockEnd(): Dp { val top = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }; return if (IPHONE && top >= 59.dp) top - 11.dp else top / 2 + 7.dp }

/** Seen once, by someone with no payments. The gold stays still and changes height while the rest slides across it. */
@Composable internal fun First(reader: Boolean, importing: (Boolean) -> Unit, choose: () -> Unit, allow: () -> Unit, update: () -> Unit, other: () -> Unit, promises: @Composable () -> Unit, done: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }; var reads by rememberSaveable { mutableStateOf(false) }
    val steps = steps(BuildConfig.IMPORT_ONLY, reads, reader); val smooth = canSlide()
    // Which step is in view. Between two whole numbers, both are.
    val at = remember { Animatable(step.toFloat()) }; var pulling by remember { mutableStateOf(false) }; val width = remember { mutableIntStateOf(1) }
    LaunchedEffect(step, pulling) { if (!pulling) { if (smooth()) at.animateTo(step.toFloat(), tween(SLIDE, easing = CURVE)) else at.snapTo(step.toFloat()) } }
    PredictiveBackHandler(step > 0) { events ->
        try { events.collect { if (smooth()) { pulling = true; at.snapTo(step - pulled(it, width.intValue)) } }; step-- } catch (x: CancellationException) { /* Let go too early: the step slides back. */ }
        pulling = false
    }
    val seen by remember { derivedStateOf { floor(at.value).toInt()..ceil(at.value).toInt() } }
    // How tall the gold is on each step, in pixels.
    val tall = remember { mutableStateMapOf<Int, Int>() }
    fun gold(): Float { val a = floor(at.value).toInt(); val b = ceil(at.value).toInt(); val from = tall[a] ?: tall[b] ?: 0; return from + ((tall[b] ?: from) - from) * (at.value - a) }
    if (LocalFront.current) DarkClock()
    BoxWithConstraints(Modifier.fillMaxSize().onSizeChanged { width.intValue = it.width }.drawBehind {
        val h = gold(); val r = CornerRadius(28.dp.toPx())
        clipPath(Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, size.width, h), bottomLeft = r, bottomRight = r)) }) { gold(h, 0f) }
    }) {
        // Half the screen, or less on a small one, so the words below still fit.
        val half = minOf(maxHeight / 2, (maxHeight - 400.dp).coerceAtLeast(200.dp))
        seen.forEach { i -> val s = steps.getOrNull(i); if (s != null) key(i) {
            fun next() { if (step == i) step++ }
            // Follows the gold's edge up or down, so it's never drawn over.
            fun off() = gold() - (tall[i] ?: 0)
            Column(Modifier.fillMaxSize().graphicsLayer { translationX = (i - at.value) * width.intValue }.then(if (i == step) Modifier else Modifier.still())) {
                Box(Modifier.fillMaxWidth().then(if (s == Stage.Hello) Modifier.height(half) else Modifier).onSizeChanged { tall[i] = it.height }.graphicsLayer { translationY = off() / 2 }.padding(top = clockEnd()), Alignment.Center) {
                    if (s == Stage.Hello) Ic(R.drawable.savings_f, OnBrand, 136.dp) else Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        val (title, sub) = when (s) {
                            Stage.Accounts -> "Which do you use?" to "Pick all that apply"
                            Stage.Way -> "How should payments get in?" to "You can change this later"
                            Stage.Permission -> "Before you turn it on" to "Android calls this an accessibility service"
                            Stage.Update -> "Get your first payments" to "Screen reading is on"
                            else -> "Get your first statement" to "One at a time is fine"
                        }
                        Text(title, Modifier.semantics { heading() }, style = Head.copy(fontSize = 24.sp, lineHeight = 32.sp, color = OnBrand, lineBreak = LineBreak.Heading), textAlign = TextAlign.Center); Text(sub, style = Lab.copy(color = OnBrand), textAlign = TextAlign.Center)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().graphicsLayer { translationY = off() }.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) { when (s) {
                    Stage.Hello -> Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        Text("See where your money goes", Modifier.semantics { heading() }, style = Head.copy(fontSize = 26.sp, lineHeight = 34.sp, lineBreak = LineBreak.Heading), textAlign = TextAlign.Center)
                        Text("Dhukuti puts the payments from your banks and wallets in one place, and sorts them.", style = Name.copy(color = Ink2), textAlign = TextAlign.Center)
                        Text("Everything stays on this $PHONE. Dhukuti has no internet access.", Modifier.padding(top = 8.dp), style = Sub, textAlign = TextAlign.Center)
                    }
                    Stage.Accounts -> {
                        ListCard { IMPORTS.keys.forEach { a -> val on = a in Store.linked; Item({ Disc(Plain.first) { Text(a.take(1), style = Title) } }, a, null, onClick = { Store.link(a, !on) }) { Tick(on) } } }
                        ListCard { Item({ Disc(Info.first) { Ic(R.drawable.add, Info.second, 20.dp) } }, "Another bank", "You can still add its payments yourself", onClick = other) { Ic(R.drawable.chevron_right) } }
                    }
                    Stage.Way -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pick(R.drawable.upload_file, "Import statements", "You download a file and choose it, about once a week. Dhukuti sees nothing else.", !reads) { reads = false }
                        Pick(R.drawable.visibility, "Read my screen", "Dhukuti opens your apps and reads your statements. It needs a powerful permission.", reads) { reads = true }
                    }
                    Stage.File -> {
                        val mine = Store.linked.ifEmpty { IMPORTS.keys.toList() }; var acct by rememberSaveable { mutableStateOf(mine[0]) }; if (acct !in mine) acct = mine[0]
                        if (mine.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { mine.forEach { Chip(it, it == acct) { acct = it } } }
                        ListCard { HowTo(acct, 16.dp) }
                    }
                    Stage.Permission -> promises()
                    Stage.Update -> {
                        ListCard { Store.linked.forEach { Item({ Disc(Plain.first) { Text(it.take(1), style = Title) } }, it, "Ready") } }
                        Text("Dhukuti opens each app. Touch the fingerprint sensor when it asks, and Dhukuti does the rest.", Modifier.padding(horizontal = 4.dp), style = Sub)
                    }
                } }
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    Row(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp).semantics(true) { contentDescription = "Step ${i + 1} of ${steps.size}" }, Arrangement.spacedBy(6.dp)) {
                        repeat(steps.size) { Box(Modifier.size(if (it == i) 20.dp else 6.dp, 6.dp).background(if (it == i) Acc else Outline.copy(alpha = 0.5f), CircleShape)) }
                    }
                    when (s) {
                        Stage.Hello -> Btn("Get started") { next() }
                        Stage.Accounts -> Btn("Continue", enabled = Store.linked.isNotEmpty()) { next() }
                        Stage.Way -> Btn("Continue") { if (!reads) importing(true); next() }
                        Stage.File -> { Btn("Choose files", onClick = choose); Btn("Not now", false, onClick = done) }
                        Stage.Permission -> { Btn("Agree and open settings") { importing(false); allow() }; Btn("Import statements instead", false) { importing(true); reads = false } }
                        Stage.Update -> { Btn("Update now", onClick = update); Btn("Not now", false, onClick = done) }
                    }
                }
            }
        } }
    }
}

@Composable private fun Tick(on: Boolean) = Box((if (on) Modifier.background(Fill, CircleShape) else Modifier.border(2.dp, Outline, CircleShape)).size(24.dp).semantics { contentDescription = if (on) "Chosen" else "Not chosen" }, Alignment.Center) { if (on) Ic(R.drawable.check, OnPri, 16.dp) }

@Composable private fun Pick(icon: Int, name: String, sub: String, on: Boolean, pick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).border(2.dp, if (on) Acc else Color.Transparent, RoundedCornerShape(24.dp)).clickable(role = Role.RadioButton, onClick = pick).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Disc(Info.first) { Ic(icon, Info.second, 20.dp) }; Column(Modifier.weight(1f)) { Text(name, style = Name); Text(sub, style = Sub) }; Tick(on)
    }
