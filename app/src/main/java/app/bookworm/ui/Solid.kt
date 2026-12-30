package app.bookworm.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.bookworm.data.Book
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** How far a book that was drawn out of the shelf is turned round, and how far one looks down on it. */
const val TURNED = 58f
const val TIPPED = 21f

/** The proportions of a book on the shelf: its cover's width and its thickness, for a height of 1. */
fun shapeOf(b: Book): Pair<Float, Float> { val h = tall(b); return (h * b.widthMm / b.heightMm).coerceAtMost(200f) / h to thick(b) / h }

/** Cut edges of paper: thin lines that run along the whole length. Made once. */
private val leaves: Bitmap by lazy {
    val r = java.util.Random(7); val b = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888)
    for (y in 0 until 96) { val k = if (y % 4 == 0) .86f + r.nextFloat() * .05f else .95f + r.nextFloat() * .05f; for (x in 0 until 64) { val n = k * (.985f + r.nextFloat() * .03f); b.setPixel(x, y, Color.rgb((252 * n).toInt().coerceAtMost(255), (246 * n).toInt().coerceAtMost(255), (231 * n).toInt().coerceAtMost(255))) } }
    b
}

/**
 * A book as one solid thing: two boards, a rounded spine and the pages between them, all seen by one eye.
 * It turns about the edge where the spine meets the front board. At a [turn] of 0 the spine faces the room, at 90 the cover does.
 * [tip] is how many degrees one looks down on it, which brings the tops of the pages into view.
 * The surfaces are matt: a side is lighter or darker by the way it faces, and nothing shines.
 */
class Solid(private val rtl: Boolean) {
    private var w = 1f; private var h = 1f; private var t = 1f; private var eye = 4f; private var scale = 1f; private var x = 0f; private var y = 0f
    private var sn = 0f; private var cs = 1f; private var st = 0f; private var ct = 1f; private var bulge = 0f; private var turn = 0f; private var tip = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val m = Matrix(); private val src = FloatArray(8); private val dst = FloatArray(8); private val path = Path(); private val from = android.graphics.Rect(); private val to = RectF()
    private val sheet = FloatArray(27 * 4); private val hues = IntArray(27 * 4)
    private val board get() = min(h * .013f, t * .16f)

    /** [w], [h] and [t] are the cover's width, the height and the thickness before [scale]; ([x], [y]) is the middle of the edge it turns about. */
    fun pose(w: Float, h: Float, t: Float, turn: Float, tip: Float, scale: Float = 1f, x: Float = 0f, y: Float = 0f): Solid {
        this.w = w; this.h = h; this.t = t; this.turn = turn; this.tip = tip; this.scale = scale; this.x = x; this.y = y; eye = h * 4.4f
        val a = turn * PI / 180; val b = tip * PI / 180; sn = sin(a).toFloat(); cs = cos(a).toFloat(); st = sin(b).toFloat(); ct = cos(b).toFloat(); bulge = t * .13f * min(1f, turn / 26f); return this
    }
    fun move(x: Float, y: Float): Solid { this.x = x; this.y = y; return this }

    /** The place on the screen of a point [u] along the cover, [v] down from the top and [d] in from the front board. */
    private fun put(u: Float, v: Float, d: Float, o: FloatArray, i: Int) {
        val z = -u * cs - d * sn; val q = v - h / 2; val far = z * ct - q * st; val k = scale * eye / (eye - far); val s = u * sn - d * cs
        o[i] = x + (if (rtl) -s else s) * k; o[i + 1] = y + (q * ct + z * st) * k
    }
    private fun four(a: FloatArray) { for (i in 0 until 4) put(a[i * 3], a[i * 3 + 1], a[i * 3 + 2], dst, i * 2) }
    /** Whether the four points in [dst] are seen from their front. */
    private fun seen(): Boolean { val c = (dst[2] - dst[0]) * (dst[5] - dst[3]) - (dst[3] - dst[1]) * (dst[4] - dst[2]); return if (rtl) c < -.01f else c > .01f }

    /** All that the book covers on the screen. */
    fun bounds(): Rect {
        var l = Float.MAX_VALUE; var r = -l; var a = l; var b = -l; val o = src
        for (i in 0 until 10) { put(if (i > 7) -bulge else if (i and 1 == 0) 0f else w, if ((if (i > 7) i and 1 else i shr 1 and 1) == 0) 0f else h, if (i > 7) t / 2 else if (i < 4) 0f else t, o, 0); l = min(l, o[0]); r = max(r, o[0]); a = min(a, o[1]); b = max(b, o[1]) }
        return Rect(l, a, r, b)
    }

    private val blurs = HashMap<Int, android.graphics.BlurMaskFilter>()
    /** The shadow it throws on what is behind it: its own outline, moved by ([dx], [dy]), softened by [blur] and drawn in a little at the edges by [less]. */
    fun shadow(c: Canvas, color: Int, dx: Float, dy: Float, blur: Float, less: Float = 0f) {
        val pts = ArrayList<Offset>(10); val o = src
        for (i in 0 until 10) { put(if (i > 7) -bulge else if (i and 1 == 0) 0f else w, if ((if (i > 7) i and 1 else i shr 1 and 1) == 0) 0f else h, if (i > 7) t / 2 else if (i < 4) 0f else t, o, 0); pts += Offset(o[0], o[1]) }
        // the tightest line round all of its corners
        pts.sortWith(compareBy({ it.x }, { it.y })); val hull = ArrayList<Offset>(12)
        for (pass in 0..1) { val base = hull.size; for (q in if (pass == 0) pts else pts.asReversed()) { while (hull.size >= base + 2) { val a = hull[hull.size - 2]; val b = hull[hull.size - 1]; if ((b.x - a.x) * (q.y - a.y) - (b.y - a.y) * (q.x - a.x) <= 0) hull.removeAt(hull.size - 1) else break }; hull += q }; hull.removeAt(hull.size - 1) }
        if (hull.size < 3) return
        val m = bounds().let { it.center }; val kx = 1 - less * 2 / (hull.maxOf { it.x } - hull.minOf { it.x }).coerceAtLeast(less * 4 + 1); val ky = 1 - less * 2 / (hull.maxOf { it.y } - hull.minOf { it.y }).coerceAtLeast(less * 4 + 1)
        path.rewind(); hull.forEachIndexed { i, q -> val x = m.x + (q.x - m.x) * kx + dx; val y = m.y + (q.y - m.y) * ky + dy; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }; path.close()
        val sigma = (blur / 2).toInt().coerceAtLeast(1); p.colorFilter = null; p.shader = null; p.color = color; p.maskFilter = blurs.getOrPut(sigma) { android.graphics.BlurMaskFilter(sigma.toFloat(), android.graphics.BlurMaskFilter.Blur.NORMAL) }; c.drawPath(path, p); p.maskFilter = null; p.color = Color.BLACK
    }

    /** How much light falls on a side that faces [nu] along the cover and [nd] into the book. The lamp stands a little to the cover's side. */
    private fun lit(nu: Float, nd: Float): Float { val n = kotlin.math.sqrt(nu * nu + nd * nd); val f = ((nu * sn - nd * cs) * .40f + (-nu * cs - nd * sn) * .92f) / n; return (.55f + .45f * f.coerceIn(0f, 1f) / .92f).coerceAtMost(1f).let { it + (1 - it) * (1 - min(1f, turn / 26f)) } }

    private fun shade(k: Float, warm: Int) {
        fun c(v: Int) = (v * k).toInt().coerceIn(0, 255)
        p.colorFilter = if (k > .996f && warm == Color.WHITE) null else LightingColorFilter(Color.rgb(c(Color.red(warm)), c(Color.green(warm)), c(Color.blue(warm))), 0) }

    /** Lays the part of [b] from [x0] to [x1] (0 to 1) onto the four points in [dst]. [more] pixels beyond it are drawn as well, to go under the next part. */
    private fun lay(c: Canvas, b: Bitmap, x0: Float, x1: Float, more: Int = 0) {
        val bw = b.width.toFloat(); val bh = b.height.toFloat(); src[0] = x0 * bw; src[1] = 0f; src[2] = x1 * bw; src[3] = 0f; src[4] = x1 * bw; src[5] = bh; src[6] = x0 * bw; src[7] = bh
        if (!m.setPolyToPoly(src, 0, dst, 0, 4)) return
        val l = min(x0, x1) * bw; val r = max(x0, x1) * bw; from.set(l.toInt(), 0, kotlin.math.ceil(r).toInt(), b.height); if (more < 0) from.left = max(0, from.left + more) else from.right = min(b.width, from.right + more); if (from.width() < 1) return
        to.set(from); c.save(); c.concat(m); c.drawBitmap(b, from, to, p); c.restore()
    }
    private fun fill(c: Canvas, color: Int, k: Float, warm: Int) {
        p.colorFilter = null; fun f(a: Int, b: Int) = (a * b / 255f * k).toInt().coerceIn(0, 255)
        p.color = Color.rgb(f(Color.red(color), Color.red(warm)), f(Color.green(color), Color.green(warm)), f(Color.blue(color), Color.blue(warm)))
        path.rewind(); path.moveTo(dst[0], dst[1]); path.lineTo(dst[2], dst[3]); path.lineTo(dst[4], dst[5]); path.lineTo(dst[6], dst[7]); path.close(); c.drawPath(path, p); p.color = Color.BLACK
    }
    private fun flat(v: Float, u0: Float, u1: Float, d0: Float, d1: Float) { put(u0, v, d1, dst, 0); put(u1, v, d1, dst, 2); put(u1, v, d0, dst, 4); put(u0, v, d0, dst, 6) }

    /** Draws the closed book. [cloth] is the colour of its boards, [warm] the colour of the light in the room. */
    fun draw(c: Canvas, spine: Bitmap?, front: Bitmap?, cloth: Int, warm: Int = Color.WHITE) {
        val b = board; val low = h * .018f; val edge = w * .024f
        if (tip > .3f) {
            // ---- from above: the back board's inner side, the pages, then what stands round them ----
            put(0f, 0f, t - b, dst, 0); put(w, 0f, t - b, dst, 2); put(w, low * 1.5f, t - b, dst, 4); put(0f, low * 1.5f, t - b, dst, 6); fill(c, 0xFFE9DEC6.toInt(), .72f, warm)
            flat(low, -bulge * .4f, w - edge, b, t - b); shade(.98f, warm); lay(c, leaves, 0f, 1f)
            // the pages lie deeper than the boards, so they are in shade along the back board and by the spine
            fun dim(x0: Float, y0: Float, x1: Float, y1: Float, a: Int) { p.colorFilter = null; p.shader = LinearGradient(x0, y0, x1, y1, Color.argb(a, 40, 24, 8), 0x00281808, Shader.TileMode.CLAMP); path.rewind(); path.moveTo(dst[0], dst[1]); path.lineTo(dst[2], dst[3]); path.lineTo(dst[4], dst[5]); path.lineTo(dst[6], dst[7]); path.close(); c.drawPath(path, p); p.shader = null }
            val ax = (dst[0] + dst[2]) / 2; val ay = (dst[1] + dst[3]) / 2; val bx = (dst[4] + dst[6]) / 2; val by = (dst[5] + dst[7]) / 2; dim(ax, ay, ax + (bx - ax) * .35f, ay + (by - ay) * .3f, 58); dim(bx, by, bx + (ax - bx) * .3f, by + (ay - by) * .22f, 44)
            val ex = (dst[0] + dst[6]) / 2; val ey = (dst[1] + dst[7]) / 2; val fx = (dst[2] + dst[4]) / 2; val fy = (dst[3] + dst[5]) / 2; dim(ex, ey, ex + (fx - ex) * .16f, ey + (fy - ey) * .12f, 70)
            // the headband, sewn on where the pages meet the spine
            flat(low * .7f, -bulge * .5f, -bulge * .5f + w * .016f, b, t - b); fill(c, 0xFFB4463C.toInt(), .9f, warm)
            flat(0f, 0f, w, t - b, t); fill(c, cloth, .80f, warm)
            // the top of the spine: a strip that follows its curve
            val o = src; path.rewind(); for (i in 0..8) { val d = t * i / 8; put(-curve(d), 0f, d, o, 0); if (i == 0) path.moveTo(o[0], o[1]) else path.lineTo(o[0], o[1]) }; for (i in 8 downTo 0) { val d = t * i / 8; put(-curve(d) + b * 1.1f, 0f, d, o, 0); path.lineTo(o[0], o[1]) }; path.close()
            p.colorFilter = null; p.color = mix(cloth, warm, .74f); c.drawPath(path, p); p.color = Color.BLACK
            flat(0f, 0f, w, 0f, b); fill(c, cloth, .90f, warm)
        }
        // ---- the spine, in strips round its curve ----
        val n = if (bulge > .01f) 10 else 1
        for (i in n - 1 downTo 0) {
            val d0 = t * i / n; val d1 = t * (i + 1) / n; val u0 = -curve(d0); val u1 = -curve(d1)
            put(u1, 0f, d1, dst, 0); put(u0, 0f, d0, dst, 2); put(u0, h, d0, dst, 4); put(u1, h, d1, dst, 6); if (!seen()) continue
            val k = lit(-(d1 - d0), u1 - u0); if (spine == null) { fill(c, cloth, k, warm); continue }
            shade(k, warm); if (rtl) lay(c, spine, d1 / t, d0 / t, if (i > 0) -1 else 0) else lay(c, spine, 1 - d1 / t, 1 - d0 / t, if (i > 0) 1 else 0)
        }
        // ---- the cover ----
        if (turn > .5f) { put(0f, 0f, 0f, dst, 0); put(w, 0f, 0f, dst, 2); put(w, h, 0f, dst, 4); put(0f, h, 0f, dst, 6); if (seen()) { val k = lit(0f, -1f); if (front == null) fill(c, cloth, k, warm) else { shade(k, warm); if (rtl) lay(c, front, 1f, 0f) else lay(c, front, 0f, 1f) } } }
        p.colorFilter = null
    }
    private fun curve(d: Float): Float { val q = 2 * d / t - 1; return bulge * (1 - q * q) }
    private fun mix(a: Int, b: Int, k: Float) = Color.rgb((Color.red(a) * Color.red(b) / 255f * k).toInt(), (Color.green(a) * Color.green(b) / 255f * k).toInt(), (Color.blue(a) * Color.blue(b) / 255f * k).toInt())

    // ---- the book open in the hand ----
    private fun hold(r: Rect) { h = r.height; w = r.width; eye = h * 3.4f; x = if (rtl) r.right else r.left; y = r.center.y }
    /** A point [s] sideways from the fold and [z] towards the reader, [v] down the page. */
    private fun up(s: Float, z: Float, v: Float, i: Int) { val k = eye / (eye - z); dst[i] = x + (if (rtl) -s else s) * k; dst[i + 1] = y + (v - h / 2) * k }

    /**
     * Draws the book as it opens. [r] is where the page beside the fold lies, [k] runs from 0, shut, to 1, open.
     * The board swings over first, a few leaves follow it one after another, and the last of them carries [left], the page that ends up on the other side.
     */
    fun open(c: Canvas, r: Rect, k: Float, front: Bitmap?, page: Bitmap?, left: Bitmap?, tone: Int, cloth: Int, thick: Float) {
        hold(r); val b = h * .013f * (1 - k); val still = 1 - k; val inset = h * .014f * still; val body = thick * .30f * still; val W = w - inset; fun ease(q: Float): Float { val v = q.coerceIn(0f, 1f); return v * v * (3 - 2 * v) }
        val dark = Color.luminance(tone) < .2f; p.shader = null; p.colorFilter = null
        // the back board and the pages that stay
        dst.let { val a = 0f; up(a, 0f, 0f, 0); up(w + b, 0f, 0f, 2); up(w + b, 0f, h, 4); up(a, 0f, h, 6) }; fill(c, cloth, .7f, Color.WHITE)
        if (body > .5f) { up(0f, 0f, h - inset, 0); up(0f, 0f, inset, 2); up(W, 0f, inset, 4); up(W, 0f, h - inset, 6); fill(c, tone, .9f, Color.WHITE); side(c, W - body, W, inset, dark) }
        fun sheet(img: Bitmap?, s0: Float, s1: Float) { up(s0, 0f, inset, 0); up(s1, 0f, inset, 2); up(s1, 0f, h - inset, 4); up(s0, 0f, h - inset, 6); if (img != null) { shade(1f, Color.WHITE); lay(c, img, 0f, 1f) } else fill(c, tone, 1f, Color.WHITE) }
        sheet(page, 0f, W - body)
        val n = 5; val lid = 180 * ease(k / .66f); val turns = FloatArray(n) { 180 * ease((k - .13f - it * .055f) / .62f) }
        // the shadow of whatever is still in the air falls on the page
        val over = turns.last(); if (over < 90f && over > 1f) { val a = ((1 - over / 90f) * 70).toInt(); p.shader = null; p.color = Color.argb(a, 20, 12, 4); val e = W * cos(over * PI / 180).toFloat(); up(0f, 0f, inset, 0); up(min(W, e * 1.12f), 0f, inset, 2); up(min(W, e * 1.12f), 0f, h - inset, 4); up(0f, 0f, h - inset, 6); path.rewind(); path.moveTo(dst[0], dst[1]); path.lineTo(dst[2], dst[3]); path.lineTo(dst[4], dst[5]); path.lineTo(dst[6], dst[7]); path.close(); c.drawPath(path, p); p.color = Color.BLACK }
        fun leaf(i: Int) = bend(c, turns[i], W - body, inset, if (i == n - 1) left else null, tone, i)
        fun lid() = plate(c, lid, w, b * 1.6f, front, tone, cloth, inset)
        if (lid > 90) lid(); for (i in 0 until n) if (turns[i] > 90) leaf(i); for (i in n - 1 downTo 0) if (turns[i] in .2f..90f) leaf(i); if (lid <= 90) lid()
        p.colorFilter = null
    }

    /** The cut edges of the pages, down the side of an open book. */
    private fun side(c: Canvas, s0: Float, s1: Float, inset: Float, dark: Boolean) { up(s0, 0f, h - inset, 0); up(s0, 0f, inset, 2); up(s1, 0f, inset, 4); up(s1, 0f, h - inset, 6); shade(if (dark) .28f else .95f, Color.WHITE); lay(c, leaves, 0f, 1f) }

    /** The front board, [a] degrees open. */
    private fun plate(c: Canvas, a: Float, w: Float, b: Float, front: Bitmap?, tone: Int, cloth: Int, inset: Float) {
        val q = a * PI / 180; val s = cos(q).toFloat(); val z = sin(q).toFloat(); val k = .58f + .42f * abs(s); val x1 = w * s; val z1 = w * z; val ox = z * b; val oz = -s * b // its inner side lies this much away
        fun face(dx: Float, dz: Float, u0: Float, u1: Float, v: Float) { up(u0 * s + dx, u0 * z + dz, v, 0); up(u1 * s + dx, u1 * z + dz, v, 2); up(u1 * s + dx, u1 * z + dz, h - v, 4); up(u0 * s + dx, u0 * z + dz, h - v, 6) }
        face(0f, 0f, 0f, w, 0f)
        if (seen()) { if (front == null) fill(c, cloth, k, Color.WHITE) else { shade(k, Color.WHITE); if (rtl) lay(c, front, 1f, 0f) else lay(c, front, 0f, 1f) } }
        else { face(ox, oz, 0f, w, 0f); fill(c, cloth, k * .9f, Color.WHITE); face(ox, oz, 0f, w - inset * 1.6f, inset * 1.4f); fill(c, tone, k * .96f, Color.WHITE) }
        if (a in 1f..179f) { up(x1, z1, 0f, 0); up(x1 + ox, z1 + oz, 0f, 2); up(x1 + ox, z1 + oz, h, 4); up(x1, z1, h, 6); fill(c, cloth, .8f, Color.WHITE) }
    }

    /** One leaf of paper on its way over. The free side trails behind, the more so in the middle of the turn. */
    private fun bend(c: Canvas, a: Float, len: Float, inset: Float, back: Bitmap?, tone: Int, i: Int) {
        val n = 26; val q = a * PI / 180; val lag = sin(q) * (.95 + .12 * i); var s = 0f; var z = 0f; val step = len / n
        // plain paper is drawn in one piece, its shade running smoothly round the curve; the printed side is laid over it
        var s0 = 0f; var z0 = 0f; val dark = Color.red(tone); val green = Color.green(tone); val blue = Color.blue(tone)
        for (j in 0..n) {
            val g = q - lag * (j.toDouble() / n - .25); val k = .70f + .285f * abs(cos(g)).toFloat(); up(s0, z0, inset, 0); up(s0, z0, h - inset, 2); System.arraycopy(dst, 0, sheet, j * 4, 4); val col = Color.rgb((dark * k).toInt(), (green * k).toInt(), (blue * k).toInt()); hues[j * 2] = col; hues[j * 2 + 1] = col
            val m = q - lag * ((j + .5) / n - .25); s0 += step * cos(m).toFloat(); z0 += step * sin(m).toFloat()
        }
        p.colorFilter = null; p.color = Color.WHITE; c.drawVertices(Canvas.VertexMode.TRIANGLE_STRIP, (n + 1) * 4, sheet, 0, null, 0, hues, 0, null, 0, 0, p); p.color = Color.BLACK; if (back == null) return
        for (j in 0 until n) {
            val g = q - lag * ((j + .5) / n - .25); val s1 = s + step * cos(g).toFloat(); val z1 = z + step * sin(g).toFloat(); val more = if (j < n - 1) 1.4f else 0f; val s2 = s + (step + more) * cos(g).toFloat(); val z2 = z + (step + more) * sin(g).toFloat()
            up(s, z, inset, 0); up(s2, z2, inset, 2); up(s2, z2, h - inset, 4); up(s, z, h - inset, 6); val k = .70f + .30f * abs(cos(g)).toFloat()
            if (!seen()) { up(s1, z1, inset, 2); up(s1, z1, h - inset, 4); shade(k, Color.WHITE); lay(c, back, 1 - j / n.toFloat(), 1 - (j + 1f) / n, if (j < n - 1) -2 else 0) }
            s = s1; z = z1
        }
    }

    companion object {
        /** The size and place at which a book in the given pose fills the height of [r], with its middle in the middle of [r]. */
        fun fit(s: Solid, wide: Float, thick: Float, turn: Float, tip: Float, r: Rect): Float { val b = s.pose(wide, 1f, thick, turn, tip).bounds(); return r.height / b.height }
        fun centre(s: Solid, at: Offset): Solid { val b = s.move(0f, 0f).bounds(); return s.move(at.x - b.center.x, at.y - b.center.y) }
    }
}
