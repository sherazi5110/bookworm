package app.bookworm.ui

import android.graphics.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * An open book lying in front of the reader, seen from a little above its foot: boards, two blocks of paper that rise from the
 * gutter, and one sheet that can be on its way over. Everything is worked out in space and then put on the screen; x runs from the
 * spine to the right, y from the middle down, z towards the reader. A page is [w] wide and [h] high.
 */
class Spread {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG); private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val path = Path()
    private val verts = FloatArray((N + 1) * (M + 1) * 2); private val tints = IntArray((N + 1) * (M + 1)); private val out = FloatArray(2)
    private var w = 0f; private var h = 0f; private var cx = 0f; private var cy = 0f; private var eye = 1f; private var sn = 0f; private var cs = 1f

    private var tl = 0f; private var tr = 0f; private var low = 0f
    private fun put(x: Float, y: Float, z: Float) { val yy = y * cs - z * sn; val far = -y * sn + z * -cs; val k = eye / (eye + far); out[0] = cx + x * k; out[1] = cy + yy * k }
    private fun to(x: Float, y: Float, z: Float, first: Boolean = false) { put(x, y, z); if (first) path.moveTo(out[0], out[1]) else path.lineTo(out[0], out[1]) }
    private fun gray(k: Float, a: Int = 255): Int { val v = (255 * k.coerceIn(0f, 1f)).toInt(); return Color.argb(a, v, v, v) }

    /** How high the paper stands [u] of the way from the spine to the edge, for a block [t] thick. */
    private fun rise(u: Float, t: Float, low: Float): Float { val q = (u / .30f).coerceAtMost(1f); val s = sin(q * PI.toFloat() / 2); return low + (t - low) * s + h * .012f * sin(u * PI.toFloat()) }

    /**
     * [done] is how much of the book lies on the left. [turn] runs from 0, when the moving sheet lies on the right, to 1; [front] is its
     * right-hand side and [back] the other. [warm] multiplies the paper, to dim it at night.
     */
    fun draw(c: Canvas, size: RectF, page: Float, thick: Float, done: Float, left: Bitmap?, right: Bitmap?, turn: Float?, front: Bitmap?, back: Bitmap?, cloth: Int, tone: Int, warm: Float, shadow: Int, blur: BlurMaskFilter) {
        val tilt = TILT * PI.toFloat() / 180; sn = sin(tilt); cs = cos(tilt)
        // the largest page of this shape that fits, boards and all
        w = min(size.width() / 2.16f, size.height() / 1.02f / page); h = w * page; eye = h * 4.2f; cx = size.centerX(); val t = w * thick; cy = size.centerY() + t * sn * .4f
        val m = w * .030f; tl = t * (.16f + .84f * done.coerceIn(0f, 1f)); tr = t * (.16f + .84f * (1 - done.coerceIn(0f, 1f))); low = min(tl, tr) * .45f

        // what it throws on the table
        for (i in 0..1) { path.rewind(); val o = m + h * if (i == 0) .012f else -.01f; to(-w - o, -h / 2 + h * .05f, 0f, true); to(w + o, -h / 2 + h * .05f, 0f); to(w + o, h / 2 + o, 0f); to(-w - o, h / 2 + o, 0f); path.close()
            fill.shader = null; fill.color = shadow; fill.alpha = if (i == 0) 90 else 150; fill.maskFilter = blur; c.save(); c.translate(0f, h * if (i == 0) .075f else .03f); c.drawPath(path, fill); c.restore(); fill.maskFilter = null }

        // the boards, with the thickness of their front edge
        val b = w * .022f; val x1 = w + m; val y1 = h / 2 + m
        path.rewind(); to(-x1, y1, 0f, true); to(x1, y1, 0f); to(x1, y1, -b); to(-x1, y1, -b); path.close(); fill.color = shade(cloth, .50f); fill.alpha = 255; c.drawPath(path, fill)
        path.rewind(); to(-x1, -y1, 0f, true); to(x1, -y1, 0f); to(x1, y1, 0f); to(-x1, y1, 0f); path.close(); put(0f, -y1, 0f); val top = out[1]; put(0f, y1, 0f); val foot = out[1]
        fill.shader = LinearGradient(0f, top, 0f, foot, shade(cloth, .72f), shade(cloth, 1.06f), Shader.TileMode.CLAMP); c.drawPath(path, fill); fill.shader = null

        block(c, -1, tl, low, tone, warm); block(c, 1, tr, low, tone, warm)
        val q = turn?.coerceIn(0f, 1f)
        sheet(c, left, -1, tl, low, tone, warm, if (q == null) 0f else max(0f, (q - .5f) * 2)); sheet(c, right, 1, tr, low, tone, warm, if (q == null) 0f else max(0f, (.5f - q) * 2))
        if (q != null) over(c, q, front, back, tl, tr, low, tone, warm)
    }

    /** What lies under a point of the last drawing: -1 for the left page or 1 for the right, and how far across and down that page. */
    fun find(x: Float, y: Float): Triple<Int, Float, Float>? {
        if (w <= 0f) return null; var best: Triple<Int, Float, Float>? = null; var near = w * w * .0016f
        fun look(side: Int, us: Float, vs: Float, step: Float, n: Int) { for (i in -n..n) for (j in -n..n) { val u = us + i * step; val v = vs + j * step; if (u !in 0f..1f || v !in 0f..1f) continue; put(side * u * w, (v - .5f) * h, rise(u, if (side > 0) tr else tl, low)); val d = (out[0] - x) * (out[0] - x) + (out[1] - y) * (out[1] - y); if (d < near) { near = d; best = Triple(side, u, v) } } }
        look(if (x < cx) -1 else 1, .5f, .5f, .02f, 25); best?.let { (s, u, v) -> look(s, u, v, .0025f, 8) }
        return best?.let { (s, u, v) -> Triple(s, if (s > 0) u else 1 - u, v) }
    }

    /** Light on a part of a page: [side] as in [find], [r] in parts of the page as it is drawn. */
    fun light(c: Canvas, side: Int, r: RectF, color: Int) {
        if (w <= 0f) return; val t = if (side > 0) tr else tl; path.rewind(); val n = 12; fun at(i: Int, v: Float, first: Boolean = false) { val f = r.left + (r.right - r.left) * i / n; val u = (if (side > 0) f else 1 - f).coerceIn(0f, 1f); to(side * u * w, (v - .5f) * h, rise(u, t, low), first) }
        for (i in 0..n) at(i, r.top, i == 0); for (i in n downTo 0) at(i, r.bottom); path.close(); fill.shader = null; fill.color = color; fill.style = Paint.Style.FILL; fill.blendMode = BlendMode.MULTIPLY; fill.strokeJoin = Paint.Join.ROUND
        c.drawPath(path, fill); fill.blendMode = null
    }

    /** The cut edges of the paper: the foot and the fore-edge, where the lower sheets reach a little further out. */
    private fun block(c: Canvas, side: Int, t: Float, low: Float, tone: Int, warm: Float) {
        val out0 = w * .012f + t * .16f; val paper = mul(tone, warm)
        path.rewind(); to(0f, h / 2, 0f, true); to(side * (w + out0), h / 2, 0f); for (i in N downTo 0) { val u = i / N.toFloat(); to(side * u * w, h / 2 - h * .008f, rise(u, t, low)) }; path.close()
        put(side * w * .5f, h / 2, t); val a = out[1]; put(side * w * .5f, h / 2, 0f); val z = out[1]
        fill.shader = LinearGradient(0f, a, 0f, z, shade(paper, .90f), shade(paper, .62f), Shader.TileMode.CLAMP); c.drawPath(path, fill); fill.shader = null
        // single sheets
        val lines = (t * sn / (h * .0042f)).toInt().coerceIn(1, 14); fill.style = Paint.Style.STROKE; fill.strokeWidth = h * .0011f; fill.color = Color.argb(70, 84, 62, 36)
        for (l in 1..lines) { val f = l / (lines + 1f); path.rewind(); for (i in 0..N) { val u = i / N.toFloat(); to(side * u * (w + out0 * (1 - f)), h / 2, rise(u, t, low) * f, i == 0) }; c.drawPath(path, fill) }
        fill.style = Paint.Style.FILL
        path.rewind(); to(side * w * .992f, -h / 2, rise(1f, t, low), true); to(side * (w + out0), -h / 2, 0f); to(side * (w + out0), h / 2, 0f); to(side * w * .992f, h / 2, rise(1f, t, low)); path.close(); fill.color = shade(paper, .74f); c.drawPath(path, fill)
    }

    /** One page lying on its block. [dark] is the shadow of a sheet above it. */
    private fun sheet(c: Canvas, img: Bitmap?, side: Int, t: Float, low: Float, tone: Int, warm: Float, dark: Float) {
        for (j in 0..M) for (i in 0..N) {
            val f = i / N.toFloat(); val u = if (side > 0) f else 1 - f; val k = j * (N + 1) + i; put(side * u * w, (j / M.toFloat() - .5f) * h, rise(u, t, low)); verts[k * 2] = out[0]; verts[k * 2 + 1] = out[1]
            // the paper falls away towards the gutter, and the light comes from the left
            val slope = cos((u / .30f).coerceAtMost(1f) * PI.toFloat() / 2); val g = 1 - slope * slope * (if (side > 0) .20f else .30f) - (1 - u) * (1 - u) * .05f; tints[k] = gray(g * warm * (1 - dark * .34f * (1 - u * .55f)))
        }
        lay(c, img, tone)
        // a mesh has rough edges: a fine line of paper goes over them
        path.rewind(); for (i in 0..N) { val u = i / N.toFloat(); to(side * u * w, -h / 2, rise(u, t, low), i == 0) }; to(side * w, h / 2, rise(1f, t, low)); for (i in N downTo 0) { val u = i / N.toFloat(); to(side * u * w, h / 2, rise(u, t, low)) }; edge(c, mul(tone, warm * .93f * (1 - dark * .15f)))
    }
    private fun edge(c: Canvas, color: Int) { fill.shader = null; fill.style = Paint.Style.STROKE; fill.strokeJoin = Paint.Join.ROUND; fill.strokeWidth = (h * .0028f).coerceAtLeast(1.6f); fill.color = color; c.drawPath(path, fill); fill.style = Paint.Style.FILL }

    /** The sheet on its way over: it bends against the air, most when it stands upright. */
    private fun over(c: Canvas, q: Float, front: Bitmap?, back: Bitmap?, tl: Float, tr: Float, low: Float, tone: Int, warm: Float) {
        val xs = FloatArray(N + 1); val zs = FloatArray(N + 1); val an = FloatArray(N + 1); val base = q * PI.toFloat(); val bend = sin(base) * 1.15f; var x = 0f; var z = low + (tr + (tl - tr) * q - low) * .5f
        for (i in 0..N) { val f = i / N.toFloat(); val a = (base - bend * (f - .42f) * 1.25f).coerceIn(0f, PI.toFloat()); an[i] = a; xs[i] = x; zs[i] = max(z, if (x > 0) rise(x / w, tr, low) + h * .002f else rise(-x / w, tl, low) + h * .002f); x += cos(a) * w / N; z += sin(a) * w / N }
        for (face in 0..1) {
            for (j in 0..M) for (i in 0..N) {
                val s = if (face == 0) i else N - i; val k = j * (N + 1) + i; put(xs[s], (j / M.toFloat() - .5f) * h, zs[s]); verts[k * 2] = out[0]; verts[k * 2 + 1] = out[1]
                val up = cos(an[s]); val seen = if (face == 0) up > .02f else up < -.02f; val light = .80f + .20f * kotlin.math.abs(up) - (if (face == 0) .10f else .04f) * (1 - kotlin.math.abs(up)); tints[k] = gray(light * warm, if (seen) 255 else 0)
            }
            lay(c, if (face == 0) front else back, tone)
        }
        path.rewind(); for (i in 0..N) to(xs[i], -h / 2, zs[i], i == 0); to(xs[N], h / 2, zs[N]); for (i in N downTo 0) to(xs[i], h / 2, zs[i]); edge(c, mul(tone, warm * .90f))
    }

    private fun lay(c: Canvas, img: Bitmap?, tone: Int) { p.colorFilter = null; c.drawBitmapMesh(img ?: plain(tone), N, M, verts, 0, tints, 0, p) }
    private var none: Bitmap? = null; private var noneTone = 0
    private fun plain(tone: Int): Bitmap = none?.takeIf { noneTone == tone } ?: Bitmap.createBitmap(N, M, Bitmap.Config.ARGB_8888).also { it.eraseColor(tone); none = it; noneTone = tone }

    private fun mul(c: Int, k: Float) = Color.rgb((Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt())
    private fun shade(c: Int, k: Float) = Color.rgb((Color.red(c) * k).toInt().coerceIn(0, 255), (Color.green(c) * k).toInt().coerceIn(0, 255), (Color.blue(c) * k).toInt().coerceIn(0, 255))

    companion object { private const val N = 24; private const val M = 6; private const val TILT = 24f }
}
