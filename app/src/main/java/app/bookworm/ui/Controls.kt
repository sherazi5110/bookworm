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
    const val file = "M12 16V5M7.500 9.500L12 5l4.500 4.500M5 15v4h14v-4"
}

@Composable
fun Icon(path: String, modifier: Modifier = Modifier, color: Color = LocalLook.current.text, size: Dp = 24.dp, fill: Boolean = false, width: Float = 1.8f) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) { if (fill) drawPath(p, color); drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}

@Composable
fun RoundButton(icon: String, label: String, modifier: Modifier = Modifier, onGlass: Boolean = true, color: Color = LocalLook.current.text, fill: Boolean = false, onClick: () -> Unit) {
    val j = rememberJelly()
    Box(modifier.size(48.dp).jelly(j, .26f).then(if (onGlass) Modifier.glass(24.dp, depth = 17.dp, blur = .6.dp, motion = j) else Modifier).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Icon(icon, Modifier.jiggle(j), color = color, fill = fill) }
}

/** A solid coloured drop: lit from above, a dark lower edge, its own colour in its shadow, and a highlight that follows the lamp. */
private fun Modifier.gloss(top: Color, low: Color, look: Look, light: Light, shade: Shade, jelly: Jelly) = drawBehind {
    val r = size.height / 2; val c = CornerRadius(r); val press = jelly.squash.coerceIn(0f, 1f)
    shade.cast(this, size, r, low.copy(alpha = if (look.isNight) .35f else .55f), (13 - 7 * press).dp, (22 - 8 * press).dp, (-7).dp); shade.cast(this, size, r, look.shadow.copy(alpha = .45f), (5 - 3 * press).dp, 8.dp, (-3).dp)
    drawRoundRect(Brush.verticalGradient(listOf(top, low)), cornerRadius = c)
    val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, c)) }
    clipPath(body) {
        // light that went in at the top comes out again near the bottom
        drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = .34f), Color.Transparent), Offset(size.width * (.5f - light.x * .3f), size.height * 1.02f), size.width * .42f), Offset(0f, size.height * .45f), Size(size.width, size.height * .75f))
        val x = size.width * (.5f + light.x * .22f); val w = size.width * .88f
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .62f), Color.White.copy(alpha = .06f)), 2.dp.toPx(), size.height * .46f), Offset(x - w / 2, 2.dp.toPx()), Size(w, size.height * .44f), CornerRadius(size.height * .24f))
        drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .8f), .3f to Color.Transparent, .75f to Color.Transparent, 1f to Color.Black.copy(alpha = .28f)), cornerRadius = c, style = Stroke(2.4.dp.toPx()))
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly(); val light = LocalLight.current; val shade = remember { Shade() }
    Row(modifier.heightIn(min = 54.dp).jelly(j, .11f).gloss(if (look.isNight) look.dark.of(Color(0xFFFFD9AC)) else look.day.of(Color(0xFF4C8AF4)), if (look.isNight) look.dark.of(Color(0xFFF2A04E)) else look.day.of(Color(0xFF1F55C4)), look, light, shade, j)
        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 28.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, Modifier.jiggle(j), look.onButton, 20.dp); Spacer(Modifier.width(10.dp)) }
        Words(text, 16.sp, color = look.onButton, weight = FontWeight.SemiBold)
    }
}

@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val j = rememberJelly()
    Row(modifier.heightIn(min = 54.dp).jelly(j, .11f).glass(27.dp, depth = 20.dp, blur = .8.dp, motion = j).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 26.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterVertically) { Words(text, 16.sp, weight = FontWeight.SemiBold) }
}

/** How far the shadow of a chosen button reaches. */
private val SHADE = 20.dp

@Composable
fun Chips(names: List<String>, chosen: Int, modifier: Modifier = Modifier, padding: Dp = 0.dp, onPick: (Int) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val state = rememberLazyListState()
    LaunchedEffect(chosen) { if (chosen >= 0) state.animateScrollToItem((chosen - 1).coerceAtLeast(0)) }
    // a scrolling row cuts off whatever leaves it, so it reaches a little further than its buttons do: their shadows need the room
    val room = (SHADE - padding).coerceAtLeast(0.dp)
    LazyRow(modifier.layout { m, c -> val r = room.roundToPx() * 2; val p = m.measure(c.copy(minWidth = if (c.minWidth > 0) c.minWidth + r else 0, maxWidth = if (c.hasBoundedWidth) c.maxWidth + r else c.maxWidth)); layout((p.width - r).coerceAtLeast(0), p.height) { p.place(-r / 2, 0) } }, state, PaddingValues(horizontal = padding + room), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(names) { i, n ->
            val j = rememberJelly(); val on by animateFloatAsState(if (i == chosen) 1f else 0f, spring(.55f, 300f), label = "chip"); LaunchedEffect(i == chosen) { if (i == chosen) j.kick(9f) }
            Box(Modifier.height(52.dp).graphicsLayer {
                // a button on its way out fades instead of being cut
                val v = state.layoutInfo; val me = v.visibleItemsInfo.firstOrNull { it.index == i }; compositingStrategy = CompositingStrategy.ModulateAlpha
                if (me != null) { val out = maxOf(-me.offset, me.offset + me.size - (v.viewportEndOffset - v.afterContentPadding)); alpha = (1 - (out - 4.dp.toPx()) / 56.dp.toPx()).coerceIn(0f, 1f) }
            }.jelly(j, .1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(i) }.semantics { selected = i == chosen }, Alignment.Center) {
                Box(Modifier.height(40.dp).drawBehind {
                    val c = CornerRadius(size.height / 2); val q = on.coerceIn(0f, 1f); val line = 1.3.dp.toPx(); val lx = size.width * (.3f + light.x * .3f)
                    if (q > 0) softShadow(size.height / 2, look.shadow, 9.dp.toPx(), 6.dp.toPx(), .34f * q)
                    drawRoundRect(lerp(look.chip, look.chipOn, q), cornerRadius = c)
                    drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = (if (look.isNight) .14f else .42f) * (.5f + q * .5f)), .42f to Color.White.copy(alpha = .03f), .72f to Color.Transparent, 1f to look.glow.copy(alpha = .30f * q)), cornerRadius = c)
                    // the edge shines by the lamp and across from it, and nowhere else
                    fun glint(x: Float, a: Float) = drawRoundRect(Brush.radialGradient(listOf(Color.White.copy(alpha = a), Color.Transparent), Offset(x, if (x < size.width / 2) 0f else size.height), size.width * .42f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), c, style = Stroke(line))
                    glint(lx.coerceIn(0f, size.width * .49f), if (look.isNight) .55f else .95f); glint((size.width - lx).coerceAtLeast(size.width * .51f), if (look.isNight) .4f else .8f)
                }.padding(horizontal = 17.dp), Alignment.Center) { Words(n, 15.sp, weight = FontWeight.SemiBold, lines = 1) }
            }
        }
    }
}

/** The outline of the navigation bar as a ring of springs, and the drop inside it as two more. All lengths are in dp. */
private class Pill(scope: kotlinx.coroutines.CoroutineScope, private val tabs: Int) {
    private val ticker = Ticker(scope); var W = 0f; var H = 0f; private var n = 0
    private var px = FloatArray(0); private var py = FloatArray(0); private var nx = FloatArray(0); private var ny = FloatArray(0); private var h = FloatArray(0); private var v = FloatArray(0)
    var frame by mutableIntStateOf(0); private set
    var left = 0f; var right = 0f; private var vl = 0f; private var vr = 0f; var home = 0; var finger: Offset? = null; var carried = Float.NaN; private var noise = 0f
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

    fun wake() = ticker.wake(::step) { frame++; val busy = noise > 14 || finger != null; if (!busy) { h.fill(0f); v.fill(0f); noise = 0f; left = goal(); right = left + slot }; busy }

    private fun step(dt: Float) {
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
    val look = LocalLook.current; val light = LocalLight.current; val back = LocalBackdrop.current; val scope = rememberCoroutineScope(); val tabs = Tab.entries; val pick by rememberUpdatedState(onPick)
    val pill = remember { Pill(scope, tabs.size) }; val l1 = rememberGraphicsLayer(); val l2 = rememberGraphicsLayer(); val skin = remember(l1) { Pane(l1) }; val lens = remember(l2) { Pane(l2) }; val rim = remember { Rim() }; val rim2 = remember { Rim() }; val shade = remember { Shade() }
    var at by remember { mutableStateOf(Offset.Zero) }; val icons = tabs.map { rememberJelly() }
    var first by remember { mutableStateOf(true) }; LaunchedEffect(tab) { pill.home = tab.ordinal; pill.wake(); if (first) first = false else { delay(130); icons[tab.ordinal].kick(24f) } }
    Box(modifier.height(if (wide) 62.dp else 70.dp).widthIn(max = if (wide) 690.dp else 440.dp).fillMaxWidth().onGloballyPositioned { at = it.positionInRoot() }
        .drawBehind {
            pill.frame; pill.size(size.width / density, size.height / density); val r = size.height / 2; val d = density; val shape = pill.outline(d); val pad = 16.dp.toPx(); val lamp = light.lamp(); val canBend = back != null && Build.VERSION.SDK_INT >= 31
            shade.cast(this, size, r, look.shadow.copy(alpha = .7f), 20.dp, 30.dp, (-12).dp); shade.cast(this, size, r, look.shadow.copy(alpha = .22f), 10.dp, 40.dp, (-8).dp)
            clipPath(shape) {
                if (canBend) skin.draw(this, back!!, at, size, r, 26.dp.toPx().coerceAtMost(r), pill.push, 2.4.dp.toPx(), lamp, pad = pad, gleam = look.gleam)
                val tint = look.mix(Color.White, Color(20, 20, 23)); val k = if (canBend) 1f else 1.7f; val a = Offset(-pad, -pad); val b = Size(size.width + 2 * pad, size.height + 2 * pad)
                drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .16f * (1 - .6f * look.night)), .34f to tint.copy(alpha = .40f * k), 1f to tint.copy(alpha = .30f * k)), a, b)
                // light from the shelves gathers in the bottom of the glass, brightest under the drop
                fun pool(x: Float, w: Float, alpha: Float) = drawOval(Brush.radialGradient(listOf(look.pool.copy(alpha = alpha), look.pool.copy(alpha = 0f)), Offset(x, size.height + 2.dp.toPx()), w), Offset(x - w, size.height - 24.dp.toPx()), Size(w * 2, 40.dp.toPx()))
                pool((pill.left + pill.right) / 2 * d, 78.dp.toPx(), .8f); pool(size.width * .14f, 80.dp.toPx(), .45f); pool(size.width * .88f, 80.dp.toPx(), .45f)
                sheen(light, look)
            }
            rim.draw(this, shape, size, look, light)
            // ---- the drop ----
            val w = (pill.right - pill.left) * d; val sy = (1 / kotlin.math.sqrt((pill.right - pill.left) / pill.slot)).coerceIn(.76f, 1.14f); val h = (size.height - 10.dp.toPx()) * sy; val x = pill.left * d; val y = (size.height - h) / 2; val s = Size(w, h); val q = s.minDimension / 2
            translate(x, y) {
                val drop = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(q))) }
                shade.cast(this, s, q, look.shadow.copy(alpha = .55f), 6.dp, 13.dp, (-4).dp)
                clipPath(drop) {
                    if (canBend) lens.draw(this, back!!, at + Offset(x, y), s, q, 20.dp.toPx().coerceAtMost(q), 1 + (pill.push - 1) * 1.5f, .4.dp.toPx(), lamp, gleam = look.gleam)
                    val on = look.chipOn.copy(alpha = 1f)
                    drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = .28f * (1 - .6f * look.night)), .38f to on.copy(alpha = .36f), 1f to on.copy(alpha = .56f), start = Offset(w * .2f, 0f), end = Offset(w * .7f, h)), size = s)
                    drawOval(Brush.radialGradient(listOf(look.glow.copy(alpha = .75f), look.glow.copy(alpha = 0f)), Offset(w / 2, h), w * .5f), Offset(0f, h * .6f), Size(w, h * .6f))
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
                val (icon, name) = when (t) { Tab.Library -> Icons.library to "Library"; Tab.Awards -> Icons.awards to "Awards"; Tab.Add -> Icons.add to "Add books"; Tab.Settings -> Icons.gear to "Settings" }
                val m = Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(t) }.semantics { selected = t == tab }
                if (wide) Row(m, Arrangement.Center, Alignment.CenterVertically) { Icon(icon, Modifier.jiggle(icons[i]), size = 21.dp); Spacer(Modifier.width(8.dp)); Words(name, 15.sp, weight = FontWeight.SemiBold, lines = 1) }
                else Column(m, Arrangement.Center, Alignment.CenterHorizontally) { Icon(icon, Modifier.jiggle(icons[i]), size = 23.dp); Words(name, 12.sp, weight = FontWeight.SemiBold, lines = 1) }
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
    fun wake() { if (!android.animation.ValueAnimator.areAnimatorsEnabled()) { q = goal; x = goal; return }
        ticker.wake({ dt -> v += ((goal - q) * 230 - v * 15) * dt; q += v * dt; pv += (((if (held) .14f else 0f) - p) * 420 - pv * 13) * dt; p += pv * dt }) { val busy = abs(v) + abs(goal - q) + (abs(pv) + abs((if (held) .14f else 0f) - p)) * 9 > .1f; if (!busy) { q = goal; v = 0f; p = if (held) .14f else 0f; pv = 0f }; x = q; press = p; stretch = (abs(v) / 1500).coerceAtMost(.34f); busy } }
}

/** Day and night: a ball of clear glass on a lit track. The track is seen through it, bent and upside down at the rim. */
@Composable
fun NightSwitch(on: Boolean, label: String, modifier: Modifier = Modifier, plain: Boolean = false, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val scope = rememberCoroutineScope(); val ball = remember { Ball(scope, if (on) 60f else 0f) }; val q by animateFloatAsState(if (on) 1f else 0f, tween(420), label = "glow")
    LaunchedEffect(on) { ball.goal = if (on) 60f else 0f; ball.wake() }
    val track = rememberBackdrop(LocalBackdrop.current); val shade = remember { Shade() }
    val sun = remember { PathParser().parsePathString("M12 7.500a4.500 4.500 0 1 0 0 9 4.500 4.500 0 0 0 0-9zM12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M18.700 5.300l-1.400 1.400M6.700 17.300l-1.400 1.400").toPath() }
    val moon = remember { PathParser().parsePathString("M20 14.500A8.500 8.500 0 1 1 9.500 4a7 7 0 0 0 10.500 10.500z").toPath() }
    Box(modifier.size(116.dp, 56.dp).toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(it) }.semantics { contentDescription = label }
        .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false, androidx.compose.ui.input.pointer.PointerEventPass.Initial); ball.held = true; ball.wake(); try { untilLifted(d.id) } finally { ball.held = false; ball.wake() } } }) {
        Box(Modifier.fillMaxSize().backdrop(track)) {
            Canvas(Modifier.padding(horizontal = 6.dp, vertical = 9.dp).fillMaxSize()) {
                val c = CornerRadius(size.height / 2); val pill = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, c)) }
                // by day a soft shadow lies under it; at night it pours blue light on the wall
                shade.cast(this, size, size.height / 2, Color(60, 50, 30).copy(alpha = .42f * (1 - q)), 7.dp, 20.dp, (-4).dp); if (q > 0) { shade.cast(this, size, size.height / 2, (if (plain) look.accent(Color(0xFF0E55D8)) else Color(0xFF0024FF)).copy(alpha = (if (plain) .7f else .85f) * q * look.lamps), 12.dp, 26.dp, (-3).dp); shade.cast(this, size, size.height / 2, (if (plain) look.accent(Color(0xFF1673F0)) else Color(0xFF2A3CFF)).copy(alpha = .5f * q * look.lamps), 6.dp, 40.dp, 2.dp) }
                clipPath(pill) {
                    // a tube of pale glass with a pool of light inside, which fades out before the far end
                    drawRect(lerp(Color(0xB89EA9AD), if (plain) look.accent(Color(0xFF0E55D8)) else Color(0xFF2A1AD8), q))
                    fun pool(x: Float, w: Float, h: Float, vararg stops: Pair<Float, Color>) = scale(1f, h / w, Offset(size.width * x, size.height / 2)) { val r = w.dp.toPx(); drawCircle(Brush.radialGradient(*stops, center = Offset(size.width * x, size.height / 2), radius = r), r, Offset(size.width * x, size.height / 2)) }
                    if (q < 1) { val y = if (plain) Color(0xFFC3D0E4) else Color(0xFFFFC400); drawRect(y.copy(alpha = .16f * (1 - q))); pool(.32f, 78f, 58f, 0f to y.copy(alpha = 1 - q), .60f to y.copy(alpha = 1 - q), .74f to y.copy(alpha = .8f * (1 - q)), 1f to y.copy(alpha = 0f)) }
                    if (q > 0) { val a = if (plain) look.accent(Color(0xFF2E9BFF)) else Color(0xFF8F0AFF); val b = if (plain) look.accent(Color(0xFF1673F0)) else Color(0xFF5A12F0); pool(.52f, 62f, 40f, 0f to a.copy(alpha = q), .34f to a.copy(alpha = q), .72f to b.copy(alpha = q), 1f to b.copy(alpha = 0f)) }
                    drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .50f), .22f to Color.Transparent, .84f to Color.Transparent, 1f to Color(20, 0, 60).copy(alpha = .30f)), cornerRadius = c)
                }
                drawRoundRect(Color.White.copy(alpha = .32f), cornerRadius = c, style = Stroke(1.dp.toPx()))
            }
            val off = Color(0xFF26324A); Words(if (plain) "Off" else "Day", 15.sp, Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).graphicsLayer { alpha = 1 - q }, if (plain) off else Color(0xFF3B2600), FontWeight.SemiBold)
            Words(if (plain) "On" else "Night", 15.sp, Modifier.align(Alignment.CenterStart).padding(start = if (plain) 25.dp else 19.dp).graphicsLayer { alpha = q }, Color.White, FontWeight.SemiBold)
        }
        val l = rememberGraphicsLayer(); val pane = remember(l) { Pane(l) }; val rim = remember { Rim() }; var at by remember { mutableStateOf(Offset.Zero) }
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { at = it.positionInRoot() }) {
            val w = 47.dp.toPx() * (1 + ball.stretch + ball.press); val h = 47.dp.toPx() * (1 - ball.stretch * .7f + ball.press); val cx = (28 + ball.x).dp.toPx(); val x = cx - w / 2; val y = size.height / 2 - h / 2; val s = Size(w, h); val r = s.minDimension / 2
            translate(x, y) {
                val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(w / 2, h / 2))) }; val ring = if (plain) lerp(Color(190, 205, 228), Color(120, 190, 255), q) else lerp(Color(255, 190, 40), Color(200, 90, 255), q)
                clipPath(Path().apply { op(Path().apply { addRect(androidx.compose.ui.geometry.Rect(-w, -h, w * 2, h * 2)) }, shape, PathOperation.Difference) }) { shade.cast(this, s, r, Color(10, 0, 60).copy(alpha = .45f), 6.dp, 12.dp, (-5).dp) }
                clipPath(shape) {
                    // clear in the middle: the pill runs straight through. Only the outer 12 dp are curved, and they bend its edges round
                    if (Build.VERSION.SDK_INT >= 33) pane.draw(this, track, at + Offset(x, y), s, r, 10.dp.toPx(), 1.1f + ball.stretch * 2.2f + abs(ball.press) * 1.5f, .2.dp.toPx(), light.lamp())
                    // colour gathers in the thick rim, as in the edge of a glass marble
                    drawRect(Brush.radialGradient(0f to Color.Transparent, .74f to ring.copy(alpha = 0f), .90f to ring.copy(alpha = .22f), 1f to ring.copy(alpha = .78f), center = Offset(w / 2, h / 2), radius = w / 2), size = s)
                    val lx = w * (.5f + light.x * .2f); drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = .75f), Color.Transparent), Offset(lx, h * .055f), w * .3f), Offset(lx - w * .3f, h * .015f), Size(w * .6f, h * .10f)); drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent), Offset(w - lx, h * .94f), w * .24f), Offset(w - lx - w * .24f, h * .90f), Size(w * .48f, h * .075f))
                }
                rim.draw(this, shape, s, look, light, .8f)
                if (!plain) withIcon(Offset(w / 2, h / 2), 19.dp.toPx() / 24) { drawCircle(Color(0xFF3B2600).copy(alpha = 1 - q), 4.2f, Offset(12f, 12f)); drawPath(sun, Color(0xFF3B2600).copy(alpha = 1 - q), style = Stroke(2.2f, cap = StrokeCap.Round)); drawPath(moon, Color.White.copy(alpha = q)) }
            }
        }
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.withIcon(c: Offset, s: Float, crossinline f: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    drawContext.canvas.save(); drawContext.canvas.translate(c.x - 12 * s, c.y - 12 * s); drawContext.canvas.scale(s, s); f(); drawContext.canvas.restore()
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
