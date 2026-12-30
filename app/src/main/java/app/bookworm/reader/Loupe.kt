package app.bookworm.reader

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.abs

/** A part of a page, drawn for the size it is looked at in. */
class Sharp(val page: Int, val at: Rect, val image: ImageBitmap)

/** How near the open pages are held, and which part of them is in view. */
class Loupe {
    var zoom by mutableFloatStateOf(1f); private set
    /** Where the top left corner of the pages lies on the screen. */
    var pan by mutableStateOf(Offset.Zero); private set
    /** Fingers are on it. */
    var held by mutableStateOf(false)
    /** The size of letters two fingers are asking for, or 0. */
    var hint by mutableIntStateOf(0)
    var size = Size.Zero

    private fun keep(p: Offset, z: Float) = Offset(p.x.coerceIn(size.width * (1 - z), 0f), p.y.coerceIn(size.height * (1 - z), 0f))
    fun reset() { zoom = 1f; pan = Offset.Zero; held = false }
    /** A new page is looked at from where its first line begins. */
    fun top(rtl: Boolean) { pan = keep(Offset(if (rtl) -Float.MAX_VALUE else 0f, 0f), zoom) }
    fun under(p: Offset) = (p - pan) / zoom
    fun over(r: Rect) = Rect(r.left * zoom + pan.x, r.top * zoom + pan.y, r.right * zoom + pan.x, r.bottom * zoom + pan.y)
    fun move(d: Offset) { pan = keep(pan + d, zoom) }
    fun pinch(by: Float, at: Offset, d: Offset) = set(zoom * by, at, d)
    private fun set(to: Float, at: Offset, d: Offset = Offset.Zero) { val z = to.coerceIn(1f, MOST); val spot = under(at); pan = keep(at + d - spot * z, z); zoom = z }
    /** Whether the page cannot go any further the way the finger is going. */
    fun brink(dx: Float) = if (dx < 0) pan.x <= size.width * (1 - zoom) + 1 else pan.x >= -1f
    fun rest() { if (zoom < 1.06f) reset() }
    fun near(z: Float) { set(z, Offset(size.width / 2, size.height / 2)); rest() }

    suspend fun to(z: Float, at: Offset) { val from = zoom; val spot = under(at); val p = pan; animate(0f, 1f, animationSpec = tween(260, easing = FastOutSlowInEasing)) { k, _ -> val now = from + (z - from) * k; pan = if (z <= 1f) p * (1 - k) else keep(at - spot * now, now); zoom = now }; rest() }
    /** Fills the screen with a panel. */
    suspend fun frame(r: Rect) { val z = minOf(size.width / r.width, size.height / r.height).times(.97f).coerceIn(1f, MOST); val was = zoom; val from = pan; val to = keep(Offset(size.width / 2 - r.center.x * z, size.height / 2 - r.center.y * z), z); if (abs(was - z) < .005f && (from - to).getDistance() < 2) return
        animate(0f, 1f, animationSpec = tween(380, easing = FastOutSlowInEasing)) { k, _ -> zoom = was + (z - was) * k; pan = from + (to - from) * k } }
    suspend fun jump(at: Offset) = to(if (zoom > 1.04f) 1f else 2.2f, at)
    suspend fun glide(v: Offset) { val from = pan; if (v.getDistance() < 80) return; AnimationState(Offset.VectorConverter, from, v).animateDecay(exponentialDecay(1.6f)) { if (held) cancelAnimation(); pan = keep(value, zoom) } }
    /** Brings a line into view if it is not. */
    suspend fun show(r: Rect) { if (held) return; val o = over(r); var x = pan.x; var y = pan.y
        if (o.top < size.height * .12f || o.bottom > size.height * .80f) y += size.height * .4f - o.center.y
        if (o.width < size.width) { if (o.left < 0) x -= o.left - 16 else if (o.right > size.width) x -= o.right - size.width + 16 } else if (abs(o.left) > size.width * .1f) x -= o.left - 16
        val to = keep(Offset(x, y), zoom); val from = pan; if ((to - from).getDistance() > 4) animate(0f, 1f, animationSpec = tween(420, easing = FastOutSlowInEasing)) { k, _ -> if (!held) pan = from + (to - from) * k } }

    companion object { const val MOST = 6f }
}
