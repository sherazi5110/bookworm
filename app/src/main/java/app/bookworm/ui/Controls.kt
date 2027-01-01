package app.bookworm.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bookworm.Tab
import kotlinx.coroutines.launch
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

object Icons {
    const val library = "M4 5h4v15H4zM8 5h4v15H8zM12.5 6l3.8-1 3.7 14.200-3.800 1z"
    const val awards = "M7 4h10v5a5 5 0 0 1-10 0zM7 6H4v1a3 3 0 0 0 3 3M17 6h3v1a3 3 0 0 1-3 3M12 14v4M8 20h8M9.500 18h5"
    const val add = "M12 5v14M5 12h14"
    const val read = "M12 6.500C10 5 7 4.500 3 5v13c4-.5 7 0 9 1.500 2-1.500 5-2 9-1.500V5c-4-.5-7 0-9 1.500zM12 6.500v13"
    const val back = "M15 5l-7 7 7 7"
    const val ahead = "M9 5l7 7-7 7"
    const val next = "M9 5l7 7-7 7"
    const val close = "M6 6l12 12M18 6L6 18"
    const val search = "M10.500 4a6.500 6.500 0 1 0 0 13 6.500 6.500 0 0 0 0-13zM15.500 15.500L20 20"
    const val mark = "M6 4h12v16l-6-4.500L6 20z"
    const val book = "M5 5.500A2.500 2.500 0 0 1 7.500 3H19v18H7.500A2.500 2.500 0 0 1 5 18.500zM5 18.500A2.500 2.500 0 0 1 7.500 16H19M9 7.500h6"
    const val copy = "M9 9h11v11H9zM15 9V4H4v11h5"
    const val bin = "M4 7h16M9 7V4h6v3M6.500 7l1 13h9l1-13M10 11v5M14 11v5"
    const val bell = "M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 1.500h-15zM10 20.500h4M12 5V3.500"
    const val look = "M4 8V5.500A1.500 1.500 0 0 1 5.500 4H8M16 4h2.500A1.500 1.500 0 0 1 20 5.500V8M20 16v2.500a1.500 1.500 0 0 1-1.500 1.500H16M8 20H5.500A1.500 1.500 0 0 1 4 18.500V16M8 9.500h8M8 12.500h8M8 15.500h5"
    const val speak = "M4 9.500v5h3.500L12 18.500v-13L7.500 9.500zM15.500 9a4.200 4.200 0 0 1 0 6M18 6.500a7.800 7.800 0 0 1 0 11"
    const val play = "M8 5.500l11 6.500-11 6.500z"
    const val pause = "M8.500 5.500v13M15.500 5.500v13"
    const val last = "M17.500 6l-8 6 8 6zM6.500 6v12"
    const val following = "M6.500 6l8 6-8 6zM17.500 6v12"
    const val music = "M9 17.500V6l10-2v11.500M9 17.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM19 15.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z"
    const val globe = "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17zM3.500 12h17M12 3.500c5 5 5 12 0 17M12 3.500c-5 5-5 12 0 17"
    const val brush = "M19.500 4.500c-5 2-9 6-11 10l1.500 1.500c4-2 8-6 9.500-11.500zM8 15c-2.500 0-3 2-3.500 5 3 0 5.500-1 5.500-3.500"
    const val moon = "M19 14.500A8 8 0 0 1 9.500 5a8 8 0 1 0 9.500 9.500z"
    const val tick = "M5.500 12.500l4.500 4.500 8.500-10"
    const val down = "M12 5v11M7.500 11.500L12 16l4.500-4.500M5 19.500h14"
    const val info = "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17zM12 11v5.500M12 7.500v.2"
    const val clock = "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17zM12 7.500V12l3 2"
    const val gear = "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5zM9 14.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5z"
    const val pen = "M5 19l1-4L16.500 4.500l3 3L9 18zM14 7l3 3"
    const val picture = "M5 5h14v14H5zM5 16l4.500-4.500 3.500 3.500 2-2 4 4M15 8.500a1 1 0 1 0 0 2 1 1 0 0 0 0-2z"
    const val fold = "M5.500 9l6.500 6.500 6.500-6.500"
    const val unfold = "M5.500 15l6.500-6.500 6.500 6.500"
    const val captions = "M4.500 5.500h15a1.500 1.500 0 0 1 1.500 1.500v10a1.500 1.500 0 0 1-1.500 1.500h-15A1.500 1.500 0 0 1 3 17V7a1.500 1.500 0 0 1 1.500-1.500zM7 11.500h4.500M14.500 11.500h2.500M7 15h2.500M12.500 15h4.500"
    const val speed = "M5.200 18a9 9 0 1 1 13.600 0M12 14l4.200-5M12 14v.1"
    const val sun = "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.500 1.500M17.500 17.500L19 19M19 5l-1.500 1.500M6.500 17.500L5 19"
    const val night = "M20 14a8 8 0 1 1-10-10 7 7 0 0 0 10 10z"
    const val target = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 12v.01"
    const val covers = "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z"
    const val spines = "M5 4h3v16H5zM10 4h3v16h-3zM15 8h4v12h-4z"
    const val ears = "M4 14v-2a8 8 0 0 1 16 0v2M4 14h3v6H4zM17 14h3v6h-3z"
    const val section = "M4 6h10M4 12h7M4 18h7M15 12h6M18 9l3 3-3 3"
    const val wand = "M20 4L10 14M10 14c-3-1-5 1-5 3s-1 3-2 3c4 1 8 0 8-3 0-1 0-2-1-3z"
    const val folder = "M3.500 6.500h6l2 2.500h9v10.500h-17z"
    const val cloud = "M7 18.500a4.500 4.500 0 0 1-.5-9 6 6 0 0 1 11.500 1.500 3.800 3.800 0 0 1-.5 7.500z"
    const val person = "M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM4.500 20.500c.5-4 3.500-6 7.500-6s7 2 7.500 6"
    const val letters = "M3 18L8 6l5 12M4.800 14h6.400M14 18l3.500-8 3.500 8M15.200 15.500h4.600"
    const val lock = "M6 11h12v9H6zM8.500 11V7.500a3.500 3.500 0 0 1 7 0V11"
    const val undo = "M5 9h9a5.500 5.500 0 0 1 0 11H8M9 5L5 9l4 4"
    const val rewind = "M6 8a7.500 7.500 0 1 1-1.500 5M6 3.500V8h4.500"
    const val skip = "M18 8a7.500 7.500 0 1 0 1.500 5M18 3.500V8h-4.500"
    const val file = "M12 16V5M7.500 9.500L12 5l4.500 4.500M5 15v4h14v-4"
}

@Composable
fun Icon(path: String, modifier: Modifier = Modifier, color: Color = LocalLook.current.text, size: Dp = 24.dp, fill: Boolean = false, width: Float = 1.8f) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) { if (fill) drawPath(p, color); drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}

/** A round button. On the wall it is as white as a panel; [tone] is for one that lies on a panel, or that is the main one. */
@Composable
fun RoundButton(icon: String, label: String, modifier: Modifier = Modifier, onGlass: Boolean = true, color: Color = LocalLook.current.text, fill: Boolean = false, tone: Color? = null, size: Dp = 48.dp, onClick: () -> Unit) {
    val j = rememberJelly(); val back = tone ?: if (onGlass) LocalLook.current.panel else Color.Transparent
    Box(modifier.size(size).jelly(j, .16f).background(back, CircleShape).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Icon(icon, Modifier.jiggle(j), color = color, size = if (size > 56.dp) 28.dp else 22.dp, fill = fill, width = 2f) }
}

/** Day or night for the whole app. */
@Composable
fun SunMoon(model: app.bookworm.AppModel, modifier: Modifier = Modifier) { val on = model.memory.settings.night; RoundButton(if (on) Icons.night else Icons.sun, "Dark theme", modifier.semantics { stateDescription = if (on) "On" else "Off" }) { model.setNight(!on) } }

/** A pill to press: [main] ones have the chosen colour. */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, icon: String? = null, main: Boolean = true, pad: Dp = 24.dp, high: Dp = 52.dp, tone: Color? = null, onClick: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly(); val ink = if (main) look.onButton else if (tone == look.text) look.wall else look.text
    Row(modifier.heightIn(min = high).jelly(j, .07f).background(tone ?: if (main) look.button else look.chip, androidx.compose.foundation.shape.RoundedCornerShape(high / 2)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = pad, vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, Modifier.jiggle(j), ink, 20.dp, width = 2f); Spacer(Modifier.width(10.dp)) }
        Words(text, 16.sp, color = ink, weight = FontWeight.Bold, lines = 2, align = androidx.compose.ui.text.style.TextAlign.Center, height = 1.15.em)
    }
}
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) = PillButton(text, modifier, icon, onClick = onClick)
@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = PillButton(text, modifier, main = false, onClick = onClick)

/** A few choices side by side in one pill. The chosen one is raised, or has the chosen colour if [strong]. */
/** A width that goes with the size of the letters, for parts that hold words side by side. */
@Composable
fun grown(w: Dp, most: Float = 1.7f): Dp = w * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, most)

@Composable
fun Segments(names: List<String>, chosen: Int, modifier: Modifier = Modifier, strong: Boolean = false, icons: List<String>? = null, high: Dp = 44.dp, onPick: (Int) -> Unit) {
    val look = LocalLook.current; val at by animateFloatAsState(chosen.coerceAtLeast(0).toFloat(), spring(.82f, 420f), label = "segment")
    Row(modifier.background(look.chip, CircleShape).padding(3.dp).drawBehind { if (chosen >= 0 && names.isNotEmpty()) { val w = size.width / names.size; drawRoundRect(if (strong || look.isNight) look.chipOn else look.panel, Offset((if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) names.lastIndex - at else at) * w, 0f), Size(w, size.height), CornerRadius(size.height / 2)) } }) {
        names.forEachIndexed { i, n -> Box(Modifier.weight(1f).heightIn(min = high).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(i) }.semantics { selected = i == chosen; if (icons != null) contentDescription = n }.padding(horizontal = 6.dp), Alignment.Center) {
            if (icons != null) Icon(icons[i], size = 20.dp, width = 2f) else Words(n, 15.sp, weight = if (i == chosen) FontWeight.Bold else FontWeight.SemiBold, lines = 2, align = androidx.compose.ui.text.style.TextAlign.Center, height = 1.15.em) } }
    }
}

/** One line of a list that leads somewhere: a sign, what it is, and what it is set to now. */
@Composable
fun Leads(icon: String?, name: String, value: String = "", modifier: Modifier = Modifier, arrow: Boolean = true, color: Color = LocalLook.current.text, onClick: () -> Unit) {
    val j = rememberJelly()
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).jelly(j, .02f).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(icon, color = color, size = 21.dp, width = 2f); Words(name, 16.sp, Modifier.weight(1f), color, FontWeight.SemiBold); if (value.isNotEmpty()) Words(value, 15.sp, Modifier.widthIn(max = 190.dp), LocalLook.current.soft, FontWeight.Medium, lines = 1); if (arrow) Icon(Icons.ahead, size = 16.dp, color = LocalLook.current.soft, width = 2.2f)
    }
}

/** Choices in a row that slides when it is longer than the screen. [each] can add something to one of them. */
@Composable
fun Chips(names: List<String>, chosen: Int, modifier: Modifier = Modifier, padding: Dp = 0.dp, each: (Int) -> Modifier = { Modifier }, onPick: (Int) -> Unit) {
    val look = LocalLook.current; val state = rememberLazyListState()
    LaunchedEffect(chosen) { if (chosen >= 0) state.animateScrollToItem((chosen - 1).coerceAtLeast(0)) }
    LazyRow(modifier, state, PaddingValues(horizontal = padding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(names) { i, n ->
            val j = rememberJelly(); val on by animateFloatAsState(if (i == chosen) 1f else 0f, spring(1f, 500f), label = "chip")
            Box(each(i).height(44.dp).jelly(j, .07f).drawBehind { drawRoundRect(lerp(look.chip, look.chipOn, on.coerceIn(0f, 1f)), cornerRadius = CornerRadius(size.height / 2)) }.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(i) }.semantics { selected = i == chosen }.padding(horizontal = 18.dp), Alignment.Center) { Words(n, 15.sp, weight = if (i == chosen) FontWeight.Bold else FontWeight.SemiBold, lines = 1) }
        }
    }
}

/** The outline of the navigation bar as a ring of springs, and the drop inside it as two more. All lengths are in dp. */
private class Pill(scope: kotlinx.coroutines.CoroutineScope, private val tabs: Int) {
    private val ticker = Ticker(scope); var W = 0f; var H = 0f; private var n = 0
    private var px = FloatArray(0); private var py = FloatArray(0); private var nx = FloatArray(0); private var ny = FloatArray(0); private var h = FloatArray(0); private var v = FloatArray(0)
    var frame by mutableIntStateOf(0); private set
    var left = 0f; var right = 0f; private var vl = 0f; private var vr = 0f; var home = 0; var finger: Offset? = null; var carried = Float.NaN; private var noise = 0f
    var shown by mutableStateOf(true)
    val slot get() = (W - 10) / tabs; val push get() = 1 + (noise / 2600).coerceAtMost(.9f)

    fun size(w: Float, hh: Float) {
        if (w == W && hh == H || w < 40) return; W = w; H = hh; val r = H / 2; val flat = W - 2 * r; val arc = Math.PI.toFloat() * r; val all = 2 * flat + 2 * arc; n = (all / 9).roundToInt()
        px = FloatArray(n); py = FloatArray(n); nx = FloatArray(n); ny = FloatArray(n); h = FloatArray(n); v = FloatArray(n)
        for (i in 0 until n) {
            var s = i.toFloat() / n * all; fun set(x: Float, y: Float, a: Float, b: Float) { px[i] = x; py[i] = y; nx[i] = a; ny[i] = b }
            if (s < flat) set(r + s, 0f, 0f, -1f) else { s -= flat
                if (s < arc) { val a = s / r - Math.PI.toFloat() / 2; set(W - r + r * cos(a), r + r * sin(a), cos(a), sin(a)) } else { s -= arc
                    if (s < flat) set(W - r - s, H, 0f, 1f) else { val a = (s - flat) / r + Math.PI.toFloat() / 2; set(r + r * cos(a), r + r * sin(a), cos(a), sin(a)) } } }
        }
        goal().let { left = it; right = it + slot }
    }

    private fun goal() = if (!carried.isNaN()) (carried - slot / 2).coerceIn(2f, W - slot - 2) else 5 + home * slot

    fun wake() = ticker.wake(::step, { lie(); frame++ }) { frame++; val busy = noise > 14 || finger != null; if (!busy) lie(); busy }
    private fun lie() { h.fill(0f); v.fill(0f); vl = 0f; vr = 0f; noise = 0f; left = goal(); right = left + slot }

    private fun step(dt: Float) {
        if (W < 40) { noise = 0f; return } // not on the screen yet
        val gl = goal(); val gr = gl + slot; val ahead = gl + gr > left + right; val kl = if (ahead) 210f else 460f; val kr = if (ahead) 460f else 210f
        // the front edge pulls away and the back edge follows, so the drop stretches as it travels
        vl += ((gl - left) * kl - vl * if (ahead) 17f else 23f) * dt; vr += ((gr - right) * kr - vr * if (ahead) 23f else 17f) * dt; left += vl * dt; right += vr * dt
        if (right - left < slot * .7f) { val m = (left + right) / 2; left = m - slot * .35f; right = m + slot * .35f }
        val mid = (left + right) / 2; val vel = (vl + vr) / 2; val rush = (abs(vel) / 900).coerceAtMost(1f); var e = abs(vl) + abs(vr) + abs(gl - left) * 6
        for (i in 0 until n) {
            val dx = (px[i] - mid) / (slot * .45f); var f = 2600 * (h[(i + n - 1) % n] + h[(i + 1) % n] - 2 * h[i]) - 240 * h[i] - 8.5f * v[i]
            f += 2900 * rush * exp(-dx * dx) + nx[i] * vel * 1.5f
            finger?.let { val X = px[i] - it.x; val Y = py[i] - it.y; f += 6400 * exp(-(X * X + Y * Y) / 1500) }
            v[i] += f * dt; e += abs(v[i]) * .5f
        }
        for (i in 0 until n) h[i] = (h[i] + v[i] * dt).coerceIn(-9f, 14f)
        noise = e
    }

    fun outline(d: Float) = Path().apply {
        fun x(i: Int) = (px[i % n] + nx[i % n] * h[i % n]) * d
        fun y(i: Int) = (py[i % n] + ny[i % n] * h[i % n]) * d
        moveTo((x(n - 1) + x(0)) / 2, (y(n - 1) + y(0)) / 2); for (i in 0 until n) quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2); close()
    }
}

/** The navigation bar: liquid glass that swells under a finger, with a drop of glass that can be dragged from tab to tab. */
@Composable
fun NavBar(tab: Tab, wide: Boolean, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val back = LocalBackdrop.current; val scope = rememberCoroutineScope(); val tabs = remember(wide) { if (wide) Tab.entries - Tab.Add else Tab.entries }; val pick by rememberUpdatedState(onPick)
    val pill = remember(wide) { Pill(scope, tabs.size) }; val l1 = rememberGraphicsLayer(); val l2 = rememberGraphicsLayer(); val skin = remember(l1) { Pane(l1) }; val lens = remember(l2) { Pane(l2) }; val rim = remember { Rim() }; val rim2 = remember { Rim() }; val shade = remember { Shade() }
    var at by remember { mutableStateOf(Offset.Zero) }; val icons = Tab.entries.map { rememberJelly() }
    var first by remember { mutableStateOf(true) }; LaunchedEffect(tab, wide) { val i = tabs.indexOf(tab); pill.shown = i >= 0; if (i >= 0) pill.home = i; pill.wake(); if (first) first = false else if (i >= 0) { delay(130); icons[i].kick(18f) } }
    Box(modifier.height(if (wide) 56.dp else 68.dp).widthIn(max = if (wide) 412.dp else 440.dp).fillMaxWidth().onGloballyPositioned { at = it.positionInRoot() }
        .drawBehind {
            pill.frame; pill.size(size.width / density, size.height / density); val r = size.height / 2; val d = density; val shape = pill.outline(d); val pad = 16.dp.toPx(); val lamp = light.lamp(); val canBend = back != null && Build.VERSION.SDK_INT >= 31
            shade.cast(this, size, r, look.fall, 7.dp, 22.dp, 0.dp)
            if (look.plain) { drawPath(shape, look.panel); if (pill.shown) drawRoundRect(look.chipOn, Offset(pill.left * d, 5.dp.toPx()), Size((pill.right - pill.left) * d, size.height - 10.dp.toPx()), CornerRadius(r)); return@drawBehind }
            clipPath(shape) {
                if (canBend) skin.draw(this, back!!, at, size, r, 26.dp.toPx().coerceAtMost(r), pill.push, 2.4.dp.toPx(), lamp, pad = pad, gleam = look.gleam)
                val tint = look.panel; val k = if (canBend) 1f else 1.25f; val a = Offset(-pad, -pad); val b = Size(size.width + 2 * pad, size.height + 2 * pad)
                drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .16f * (1 - .6f * look.night)), .34f to tint.copy(alpha = .78f * k.coerceAtMost(1.2f)), 1f to tint.copy(alpha = .70f * k)), a, b)
                sheen(light, look)
            }
            rim.draw(this, shape, size, look, light)
            // ---- the drop ----
            if (!pill.shown) return@drawBehind
            val w = (pill.right - pill.left) * d; val sy = (1 / kotlin.math.sqrt((pill.right - pill.left) / pill.slot)).coerceIn(.76f, 1.14f); val h = (size.height - 10.dp.toPx()) * sy; val x = pill.left * d; val y = (size.height - h) / 2; val s = Size(w, h); val q = s.minDimension / 2
            translate(x, y) {
                val drop = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(q))) }
                shade.cast(this, s, q, look.shadow.copy(alpha = .55f), 6.dp, 13.dp, (-4).dp)
                clipPath(drop) {
                    if (canBend) lens.draw(this, back!!, at + Offset(x, y), s, q, 20.dp.toPx().coerceAtMost(q), 1 + (pill.push - 1) * 1.5f, .4.dp.toPx(), lamp, gleam = look.gleam)
                    val on = look.chipOn.copy(alpha = 1f)
                    drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = .28f * (1 - .8f * look.night)), .38f to on.copy(alpha = .80f), 1f to on.copy(alpha = .92f), start = Offset(w * .2f, 0f), end = Offset(w * .7f, h)), size = s)
                    drawOval(Brush.radialGradient(listOf(look.glow.copy(alpha = .22f), look.glow.copy(alpha = 0f)), Offset(w / 2, h), w * .5f), Offset(0f, h * .6f), Size(w, h * .6f))
                }
                rim2.draw(this, drop, s, look, light)
            }
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(false); val d = density; val s = pill.slot
                fun spot(p: Offset) = Offset(p.x / d, p.y / d)
                pill.finger = spot(down.position); pill.wake()
                icons[((down.position.x / d - 5) / s).toInt().coerceIn(0, tabs.lastIndex)].press(Offset.Zero); var dragged = false
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; val p = spot(c.position); pill.finger = p
                        if (abs(p.x - down.position.x / d) > 8) dragged = true
                        if (dragged) { pill.carried = p.x; c.consume() }
                        pill.wake(); if (!c.pressed) break
                    }
                } finally {
                    icons.forEach { if (it.held) it.release() }; pill.finger = null; val x = pill.carried; pill.carried = Float.NaN
                    if (dragged && !x.isNaN()) { val t = ((x - 5) / s).toInt().coerceIn(0, tabs.lastIndex); pill.home = t; pick(tabs[t]) }; pill.wake()
                }
            }
        }.padding(5.dp)) {
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, t ->
                val (icon, name) = when (t) { Tab.Library -> Icons.library to "Library"; Tab.Awards -> Icons.awards to "Awards"; Tab.Add -> Icons.add to (if (wide) "Add books" else "Add"); Tab.Settings -> Icons.gear to "Settings" }
                val m = Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(t) }.semantics { selected = t == tab }
                if (wide) Row(m, Arrangement.Center, Alignment.CenterVertically) { Icon(icon, Modifier.jiggle(icons[i]), size = 21.dp); Spacer(Modifier.width(8.dp)); Words(name, 16.sp, weight = if (t == tab) FontWeight.Bold else FontWeight.SemiBold, lines = 1) }
                else Column(m, Arrangement.Center, Alignment.CenterHorizontally) { Icon(icon, Modifier.jiggle(icons[i]), size = 22.dp, width = 2f); Spacer(Modifier.height(2.dp)); Words(name, 13.sp, weight = if (t == tab) FontWeight.Bold else FontWeight.SemiBold, lines = 1) }
            }
        }
    }
}

/** The ball in the day and night switch: it rolls on a spring, stretches with its speed and swells when it is held. */
private class Ball(scope: kotlinx.coroutines.CoroutineScope, var goal: Float) {
    private val ticker = Ticker(scope); private var v = 0f; private var pv = 0f; private var p = 0f; private var q = goal; var held = false
    var x by mutableFloatStateOf(goal); private set
    var stretch by mutableFloatStateOf(0f); private set
    var press by mutableFloatStateOf(0f); private set
    fun wake() {
        ticker.wake({ dt -> v += ((goal - q) * 230 - v * 15) * dt; q += v * dt; pv += (((if (held) .14f else 0f) - p) * 420 - pv * 13) * dt; p += pv * dt }, { q = goal; v = 0f; p = 0f; pv = 0f; x = goal; press = 0f; stretch = 0f }) { val busy = abs(v) + abs(goal - q) + (abs(pv) + abs((if (held) .14f else 0f) - p)) * 9 > .1f; if (!busy) { q = goal; v = 0f; p = if (held) .14f else 0f; pv = 0f }; x = q; press = p; stretch = (abs(v) / 1500).coerceAtMost(.34f); busy } }
}

/** On or off: a ball of clear glass on a coloured track, which is seen through it, bent at the rim. */
@Composable
fun NightSwitch(on: Boolean, label: String, modifier: Modifier = Modifier, plain: Boolean = true, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val scope = rememberCoroutineScope(); val ball = remember { Ball(scope, if (on) 24f else 0f) }; val q by animateFloatAsState(if (on) 1f else 0f, tween(260), label = "glow")
    LaunchedEffect(on) { ball.goal = if (on) 24f else 0f; ball.wake() }
    val track = rememberBackdrop(LocalBackdrop.current); val shade = remember { Shade() }
    Box(modifier.size(64.dp, 48.dp).toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(it) }.semantics { contentDescription = label }
        .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false, androidx.compose.ui.input.pointer.PointerEventPass.Initial); ball.held = true; ball.wake(); try { untilLifted(d.id) } finally { ball.held = false; ball.wake() } } }) {
        Box(Modifier.fillMaxSize().backdrop(track)) { Canvas(Modifier.padding(3.dp, 7.dp).fillMaxSize()) { drawRoundRect(lerp(look.off, look.button, q), cornerRadius = CornerRadius(size.height / 2)) } }
        val l = rememberGraphicsLayer(); val pane = remember(l) { Pane(l) }; val rim = remember { Rim() }; var at by remember { mutableStateOf(Offset.Zero) }
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { at = it.positionInRoot() }) {
            val big = if (look.plain) 26f else 29f; val w = big.dp.toPx() * (1 + ball.stretch + ball.press); val h = big.dp.toPx() * (1 - ball.stretch * .7f + ball.press); val x = (20 + ball.x).dp.toPx() - w / 2; val y = size.height / 2 - h / 2; val s = Size(w, h); val r = s.minDimension / 2
            translate(x, y) {
                shade.cast(this, s, r, Color(10, 0, 20).copy(alpha = .30f), 2.dp, 6.dp, (-1).dp)
                if (look.plain || Build.VERSION.SDK_INT < 33) { drawOval(Color.White, size = s); return@translate }
                val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(w / 2, h / 2))) }
                clipPath(shape) {
                    pane.draw(this, track, at + Offset(x, y), s, r, 8.dp.toPx(), 1.1f + ball.stretch * 2.2f + abs(ball.press) * 1.5f, .2.dp.toPx(), light.lamp())
                    // milky in the middle, clear towards the rim
                    drawRect(Brush.radialGradient(0f to Color.White.copy(alpha = .96f), .62f to Color.White.copy(alpha = .90f), .84f to Color.White.copy(alpha = .52f), 1f to Color.White.copy(alpha = .30f), center = Offset(w / 2, h / 2), radius = w / 2), size = s)
                }
                rim.draw(this, shape, s, look, light, .6f)
            }
        }
    }
}

class Drop(val label: String, val color: Color, val ink: Color, val width: Dp, val height: Dp = 48.dp, val icon: String? = null, val text: String? = null, val size: Int = 16, val onClick: () -> Unit)

/** Buttons made of liquid: a pressed one swells until it runs into its neighbours, and their colours mix in the neck. */
@Composable
fun GooRow(drops: List<Drop>, modifier: Modifier = Modifier, gap: Dp = 10.dp) {
    val light = LocalLight.current; val look = LocalLook.current; val shade = remember { Shade() }
    val sources = remember(drops.size) { drops.map { MutableInteractionSource() } }
    val swell = drops.indices.map { i -> val held by sources[i].collectIsPressedAsState(); animateFloatAsState(if (held) 1.34f else 1f, spring(.36f, 300f), label = "swell") }
    Box(modifier) {
        val pad = 30.dp
        Canvas(Modifier.matchParentSize()) { var x = 0f; drops.forEach { d -> translate(x, 0f) { shade.cast(this, Size(d.width.toPx(), d.height.toPx()), d.height.toPx() / 2, look.shadow.copy(alpha = .5f), 9.dp, 14.dp, (-5).dp) }; x += (d.width + gap).toPx() } }
        Canvas(Modifier.matchParentSize().layoutOut(pad).graphicsLayer {
            val lamp = light.lamp()
            if (Build.VERSION.SDK_INT >= 33) renderEffect = liquidEffect(6.dp.toPx(), lamp, 3.5.dp.toPx()).asComposeRenderEffect()
            else if (Build.VERSION.SDK_INT >= 31) renderEffect = RenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 22f, -9f * 255f))),
                RenderEffect.createBlurEffect(7.dp.toPx(), 7.dp.toPx(), Shader.TileMode.DECAL),
            ).asComposeRenderEffect()
        }) {
            var x = pad.toPx(); val mid = size.height / 2
            drops.forEachIndexed { i, d ->
                val w = d.width.toPx(); val h = d.height.toPx(); val k = swell[i].value; val kx = 1 + (k - 1) * (56.dp.toPx() / w).coerceAtMost(1f)
                drawRoundRect(d.color, Offset(x + w / 2 - w * kx / 2, mid - h * k / 2), Size(w * kx, h * k), CornerRadius(h * k / 2)); x += w + gap.toPx()
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            drops.forEachIndexed { i, d ->
                Box(Modifier.size(d.width, d.height).clickable(sources[i], null, role = Role.Button, onClick = d.onClick).semantics { contentDescription = d.label }.graphicsLayer { scaleX = 1 + (swell[i].value - 1) * .5f; scaleY = scaleX }, Alignment.Center) {
                    if (d.icon != null) Icon(d.icon, color = d.ink); if (d.text != null) Words(d.text, d.size.sp, color = d.ink, weight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Lets a drawing spill [by] outside its parent on every side. */
private fun Modifier.layoutOut(by: Dp) = layout { m, c ->
    val p = by.roundToPx(); val r = m.measure(Constraints.fixed(c.maxWidth + 2 * p, c.maxHeight + 2 * p))
    layout(c.maxWidth, c.maxHeight) { r.place(-p, -p) }
}
