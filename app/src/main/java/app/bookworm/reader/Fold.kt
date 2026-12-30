package app.bookworm.reader

import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * How a sheet folds. The crease is the line halfway between where a point of the paper's edge was ([home]) and where it
 * is now; what lies beyond it is reflected over it. Paper does not stretch, so the point stays within reach of the spine.
 */
class Fold(private val w: Float, private val h: Float, home: Offset, now: Offset) {
    val point = reach(now, home, h)
    private val gap = home - point; private val far = gap.getDistance()
    val flat = far < 1.5f
    private val n = if (flat) Offset(1f, 0f) else gap / far
    private val mid = (home + point) / 2f
    private val c = n.x * mid.x + n.y * mid.y
    private val page = listOf(Offset.Zero, Offset(w, 0f), Offset(w, h), Offset(0f, h))
    private val lifted = cut(page, 1); private val kept = cut(page, -1)
    val flap = lifted.map(::mirror)

    fun mirror(p: Offset): Offset { val d = 2 * (p.x * n.x + p.y * n.y - c); return Offset(p.x - d * n.x, p.y - d * n.y) }

    private fun cut(poly: List<Offset>, side: Int): List<Offset> {
        val out = ArrayList<Offset>()
        fun f(p: Offset) = (p.x * n.x + p.y * n.y - c) * side
        poly.indices.forEach { i -> val a = poly[i]; val b = poly[(i + 1) % poly.size]; val u = f(a); val v = f(b); if (u >= 0) out += a; if (u * v < 0) out += a + (b - a) * (u / (u - v)) }
        return out
    }

    /** Draws the sheet over whatever is already there. [front] is its face, [back] its other side. */
    fun draw(s: DrawScope, front: ImageBitmap?, back: ImageBitmap?, tone: Color, plainBack: Boolean) = with(s) {
        if (flat) { sheet(front, tone); return }
        val r = (far * .3f).coerceAtMost(w * .17f).coerceAtLeast(14f); val lift = min(1f, far / (w * .5f)); val low = ((2 * w - far) / (w * .35f)).coerceIn(0f, 1f)
        fun dark(a: Float) = Color(30, 18, 6).copy(alpha = a * low)
        fun light(a: Float) = Color.White.copy(alpha = a * low)
        fun band(dir: Offset, len: Float, vararg stops: Pair<Float, Color>) = Brush.linearGradient(*stops.map { it.first / len to it.second }.toTypedArray(), start = mid, end = mid + dir * len)
        clipPath(path(lifted)) { drawRect(band(n, r * 1.9f, 0f to dark(.42f), r * .3f to dark(.2f), r * .9f to dark(.07f), r * 1.9f to dark(0f)), Offset.Zero, Size(w, h)) }
        clipPath(path(kept)) { sheet(front, tone); drawRect(band(-n, r * 1.4f, 0f to dark(.16f), r * .5f to dark(.05f), r * 1.4f to dark(0f)), Offset.Zero, Size(w, h)) }
        if (flap.size < 3) return
        val shape = path(flap)
        drawContext.canvas.nativeCanvas.drawPath(shape.asAndroidPath(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone.toArgb(); setShadowLayer((5 + 11 * lift) * density, -n.x * 5 * lift * density, (3 + 4 * lift) * density, Color(24, 14, 4).copy(alpha = .34f * low).toArgb()) })
        clipPath(shape) {
            if (back != null) {
                val m = android.graphics.Matrix().apply { setScale(-1f, 1f); postTranslate(w, 0f); postConcat(reflection()) }
                drawContext.canvas.nativeCanvas.apply { save(); concat(m); drawBitmap(back.asAndroidBitmap(), null, android.graphics.RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG).apply { if (plainBack) alpha = 26 }); restore() }
            }
            // the sheet rolls over a small cylinder: dark where it stands on edge, a bright crest, then it lies flat again
            drawRect(band(-n, r * 4, 0f to dark(.36f), r * .16f to dark(.17f), r * .4f to dark(.02f), r * .62f to light(if (tone.luminance() < .3f) .1f else .42f), r * .95f to light(.05f), r * 1.5f to dark(.05f), r * 2.6f to dark(.02f), r * 4 to dark(0f)), Offset(-w, -h), Size(w * 3, h * 3))
        }
    }

    private fun reflection() = android.graphics.Matrix().apply { setValues(floatArrayOf(1 - 2 * n.x * n.x, -2 * n.x * n.y, 2 * c * n.x, -2 * n.x * n.y, 1 - 2 * n.y * n.y, 2 * c * n.y, 0f, 0f, 1f)) }
    private fun DrawScope.sheet(b: ImageBitmap?, tone: Color) { if (b != null) drawImage(b, dstOffset = IntOffset.Zero, dstSize = IntSize(w.toInt(), h.toInt())) else drawRect(tone, Offset.Zero, Size(w, h)) }
    private fun path(p: List<Offset>) = Path().apply { if (p.size > 2) { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() } }

    companion object {
        fun reach(now: Offset, home: Offset, h: Float): Offset {
            var p = now
            repeat(3) { for (s in floatArrayOf(0f, h)) { val r = hypot(home.x, home.y - s); val d = hypot(p.x, p.y - s); if (d > r) p = Offset(p.x * r / d, s + (p.y - s) * r / d) } }
            return p
        }
    }
}

/** A sheet on its way over. [forward] sheets start on the right, others come back from the left. */
class Turn(val forward: Boolean, private val w: Float, private val h: Float, y: Float, val from: Int, val to: Int) {
    val home = Offset(w, y.coerceIn(0f, h)); val over = Offset(-w, home.y)
    var at = if (forward) home else over; private set
    var speed = Offset.Zero
    var held by mutableStateOf(false)
    var goal by mutableStateOf(if (forward) over else home)
    /** Nothing to do until the finger moves again. */
    val resting get() = held && (at - goal).getDistance() < 1f && speed.getDistance() < 20f
    val lands get() = goal == if (forward) over else home
    /** 0 when the sheet has not moved, 1 when it is all the way over. */
    val gone get() = part(at.x)
    /** The same for the finger, which a quick swipe carries ahead of the paper. */
    val pulled get() = part(goal.x)
    private fun part(x: Float) = (if (forward) home.x - x else x - over.x) / (2 * w)

    /** Moves on by [dt] seconds on a spring that does not overshoot. True when it has come to rest. */
    fun step(dt: Float): Boolean {
        val k = if (held) 900f else 78f; val c = 2 * kotlin.math.sqrt(k); val n = max(1, (dt / .004f).toInt()); val s = dt / n
        repeat(n) { speed += ((goal - at) * k - speed * c) * s; at += speed * s }
        at = Offset(at.x.coerceIn(-w, w), at.y)
        return !held && (at - goal).getDistance() < 2f && speed.getDistance() < 60f
    }
}
