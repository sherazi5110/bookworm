package app.bookworm.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.bookworm.data.Book
import app.bookworm.data.Thing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Something that has been taken off a shelf and hangs on the finger: a [book] or an ornament ([thing]) from the shelf [from].
 * [off] leads from the finger to its middle. [lying] is 1 or -1 for a book that lay in a pile, by the way its title ran.
 */
class Load(val book: Book?, val thing: Thing?, val from: String, val off: Offset, val turn: Float = 0f, val tip: Float = 0f, val lying: Int = 0)

/** One shelf, as something to put things on. */
interface Berth {
    /** Where it is on the screen. */
    fun rect(): Rect?
    fun takes(l: Load): Boolean
    /** Puts the thing down here, with the finger at [x]; false if there is no room. */
    fun put(l: Load, x: Float): Boolean
    /** What stands on it once ornament [id] is gone, everything else in its place. */
    fun without(id: Int): List<Thing>
    /** Slides along by itself; false at its end. */
    fun slide(by: Float): Boolean
}

/** Where the thing will stand: its place, which may still move, and how a book stands in it. */
class Seat(val at: LayoutCoordinates, val lying: Int = 0, val front: Boolean = false)

/** Carries one thing at a time from shelf to shelf. The finger is followed for the whole library, so shelves may come and go under it. */
class Carry(private val scope: CoroutineScope) {
    var load by mutableStateOf<Load?>(null); private set
    /** The finger, on the screen. */
    var at by mutableStateOf(Offset.Zero); private set
    /** It has been let go and is on its way to its place. */
    var fell by mutableStateOf(false); private set
    /** The shelf under the finger. */
    var over by mutableStateOf<String?>(null); private set
    /** 0 while it stands on the shelf, 1 in the hand. */
    val lift = Animatable(0f)
    val rows = HashMap<String, Berth>(); var seat: Seat? = null

    fun take(l: Load, p: Offset) { if (load != null) return; seat = null; fell = false; load = l; move(p); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(.8f, 380f)) } }
    fun move(p: Offset) { at = p; look() }
    /** Finds the shelf under the finger again, after the shelves themselves have moved. */
    fun look() { val l = load ?: return; if (!fell) over = rows.entries.firstOrNull { (_, r) -> r.rect()?.let { at.y >= it.top && at.y < it.bottom && at.x >= it.left && at.x < it.right } == true && r.takes(l) }?.key }
    /** Lets it go: on the shelf under it, or back where it came from. */
    fun drop() {
        val l = load ?: return; if (fell) return; val x = at.x
        val row = rows[over] ?: rows.values.firstOrNull { r -> r.rect()?.let { at.y >= it.top && at.y < it.bottom && x >= it.left && x < it.right } == true }
        landed = l.from; stands = l.thing?.id ?: -1; fell = true; row?.put(l, x); over = null
        scope.launch { try { lift.animateTo(0f, tween(300, easing = FastOutSlowInEasing)) } finally { load = null; fell = false; seat = null } }
    }
    /** Whether the shelves leave the book [b], seen on shelf [key], out: it is in the hand, or still falling towards its place. */
    fun has(b: Book, key: String): Boolean { val l = load ?: return false; return l.book?.id == b.id && (if (fell) landed.substringBefore('#') == key.substringBefore('#') else l.from == key) }
    /** The shelf that took it, or the one it goes back to. */
    var landed by mutableStateOf(""); var stands by mutableIntStateOf(-1)
}

/** Follows the finger that carries something, wherever it goes. What it carries stays above all shelves. */
fun Modifier.carries(c: Carry) = composed {
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { here[0] = it }.pointerInput(c) {
        awaitEachGesture {
            awaitFirstDown(false, PointerEventPass.Initial)
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial); val on = c.load != null && !c.fell
                if (on) { val p = e.changes.firstOrNull { it.pressed } ?: e.changes.first(); e.changes.forEach { it.consume() }; if (p.pressed) here[0]?.let { c.move(it.localToRoot(Offset(p.position.x.coerceIn(1f, size.width - 1f), p.position.y))) } else c.drop() }
            } while (e.changes.any { it.pressed })
            if (c.load != null && !c.fell) c.drop()
        }
    }
}

/**
 * Tap, hold or carry. Held still a little longer, or let go: [onHold]. Moved while it is held: [onTake] with the way from the finger to its middle and the finger's
 * place on the screen. [onUp] tells whether it is being held.
 */
fun Modifier.holds(key: Any?, onTap: (() -> Unit)?, onHold: () -> Unit, onUp: (Boolean) -> Unit = {}, onTake: (Offset, Offset) -> Unit) = composed {
    val feel = LocalHapticFeedback.current; val tap by rememberUpdatedState(onTap); val hold by rememberUpdatedState(onHold); val take by rememberUpdatedState(onTake); val up by rememberUpdatedState(onUp); val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { here[0] = it }.pointerInput(key) {
        awaitEachGesture {
            val d = awaitFirstDown().also { it.consume() }
            try { val c = withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }; if (c != null) { c.consume(); tap?.invoke() }; return@awaitEachGesture } catch (_: PointerEventTimeoutCancellationException) {}
            feel.performHapticFeedback(HapticFeedbackType.LongPress); up(true)
            try {
                val moved = try { withTimeout(620) { awaitTouchSlopOrCancellation(d.id) { c, _ -> c.consume() } } } catch (_: PointerEventTimeoutCancellationException) { null }
                if (moved == null) hold() else here[0]?.takeIf { it.isAttached }?.let { val f = it.localToRoot(moved.position); take(it.localToRoot(Offset(size.width / 2f, size.height / 2f)) - f, f) }
                if (moved != null || currentEvent.changes.any { it.pressed }) while (true) { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() }; if (ev.changes.none { it.pressed }) break }
            } finally { up(false) }
        }
    }
}

/** What hangs on the finger, drawn above everything on the shelves. [S] is the size of a shelf unit in dp. */
@Composable
fun InHand(c: Carry, S: Float) {
    val l = c.load ?: return; val dens = LocalDensity.current.density; val u = S * dens; val look = LocalLook.current; val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val place = { Offset.Zero - (here[0]?.takeIf { it.isAttached }?.localToRoot(Offset.Zero) ?: Offset.Zero) }
    // where it was when it was let go: from there it goes to its place
    fun seat(): Rect? = c.seat?.at?.takeIf { it.isAttached }?.let { val a = it.localToRoot(Offset.Zero); val b = it.localToRoot(Offset(it.size.width.toFloat(), it.size.height.toFloat())); Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y)) }
    val b = l.book; val t = l.thing
    if (b != null) {
        val big = 1.10f; val h = tall(b) * u; val w = (tall(b) * b.widthMm / b.heightMm).coerceAtMost(200f) * u; val th = thick(b) * u; val hp = (h * big).roundToInt(); val wp = (w * big).roundToInt(); val tp = (th * big).roundToInt()
        val front = picture("${b.look}c$wp×$hp") { cover(b, wp, hp) }; val spine = picture("${b.look}s$tp×$hp") { cover(b, wp, hp, tp) }; val solid = remember(b.id, b.rtl) { Solid(b.rtl) }
        val warm = if (look.night > 0f) lerp(Color.White, look.washed(look.lit(Color(0xFFCFCFD3)), .22f), look.night) else Color.White
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { here[0] = it }) {
            val k = c.lift.value; val o = place(); val hand = c.at + l.off * .35f + Offset(0f, -18.dp.toPx() * k.coerceIn(0f, 1f)); val s = if (c.fell) seat() else null; val rise = k.coerceIn(0f, 1f)
            // on its way up it leaves the way it stood; on its way down it takes the way it will stand
            val lie = if (c.fell) c.seat?.lying ?: 0 else l.lying; val turn0 = if (c.fell) (if (c.seat?.front == true) 90f else 0f) else l.turn; val tip0 = if (c.fell) 0f else l.tip; val size0 = if (lie != 0) .78f else if (c.fell && c.seat?.front == true && s != null) s.height / h else 1f
            val mid = if (s != null) lerpTo(s.center, hand, rise) else if (c.fell) hand else lerpTo(c.at + l.off, hand, rise)
            val size = size0 + (big - size0) * rise; val turn = turn0 + (52f - turn0) * rise; val tip = tip0 + (17f - tip0) * rise; val fade = if (c.fell && s == null) rise else 1f; val cv = drawContext.canvas.nativeCanvas
            solid.pose(w, h, th, turn, tip, size); Solid.centre(solid, Offset.Zero)
            withTransform({ translate(mid.x + o.x, mid.y + o.y); if (lie != 0) rotate(-90f * lie * (1 - rise), Offset.Zero) }) {
                val layer = if (fade < 1f) cv.saveLayerAlpha(null, (fade * 255).toInt()) else -1
                solid.shadow(cv, look.shadow.copy(alpha = .5f * rise).toArgb(), 8.dp.toPx() * rise, 16.dp.toPx() * rise, (6 + 22 * rise).dp.toPx(), 3.dp.toPx())
                solid.draw(cv, spine?.asAndroidBitmap(), front?.asAndroidBitmap(), b.color, warm.toArgb()); if (layer >= 0) cv.restoreToCount(layer)
            }
        }
    } else if (t != null) {
        val it = THINGS[t.kind] ?: return; val on = if (t.lit && it.lights) 1f else 0f
        Box(Modifier.fillMaxSize().onGloballyPositioned { x -> here[0] = x }) {
            fun spot(): Offset { val rise = c.lift.value.coerceIn(0f, 1f); val hand = c.at + l.off + Offset(0f, -10.dp.value * dens * rise); val s = if (c.fell) seat() else null; return (if (s != null) lerpTo(s.center, hand, rise) else hand) + place() }
            val m = Modifier.graphicsLayer { val p = spot(); val k = c.lift.value.coerceIn(0f, 1f); translationX = p.x - size.width / 2; translationY = p.y - size.height / 2; scaleX = 1 + .06f * k; scaleY = 1 + .06f * k; alpha = if (c.fell && c.seat == null) k else 1f }.size((it.w * S).dp, (it.h * S).dp)
            if (on > 0) Canvas(m) { lampLight(Offset(size.width * it.source.x, size.height * it.source.y), 150f * u, on, look, false) }
            Box(m) { Figure(it, on, Modifier.fillMaxSize()) }
            if (on > 0) Canvas(m) { lampLight(Offset(size.width * it.source.x, size.height * it.source.y), 150f * u, on, look, true) }
        }
    }
}
private fun lerpTo(a: Offset, b: Offset, k: Float) = a + (b - a) * k

/** Leaves the place of a thing empty while it is still on its way there, and says where that place is. */
fun Modifier.seated(c: Carry, hidden: Boolean, lying: Int = 0, front: Boolean = false) = if (!hidden) this else graphicsLayer { alpha = 0f }.onGloballyPositioned { c.seat = Seat(it, lying, front) }
