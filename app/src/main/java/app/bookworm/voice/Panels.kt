package app.bookworm.voice

import android.graphics.Bitmap
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Finds the drawings a comic page is made of, and the order in which they are read. */
object Panels {
    /** Smaller by halves first, so that thin lines do not get lost. */
    fun shrink(b: Bitmap, w: Int, h: Int): Bitmap {
        var x = b; while (x.width >= w * 2 && x.height >= h * 2) { val y = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true); if (x !== b) x.recycle(); x = y }
        return Bitmap.createScaledBitmap(x, w, h, true).also { if (x !== b && x !== it) x.recycle() }
    }

    /** The panels of a page, in parts of its size; the whole page if they cannot be told apart. */
    fun find(page: Bitmap, tight: Boolean = false): List<RectF> {
        val k = 500f / max(page.width.toFloat(), page.height * .7f); val w = (page.width * k).roundToInt().coerceAtLeast(8); val h = (page.height * k).roundToInt().coerceAtLeast(8)
        val s = shrink(page, w, h); val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h); if (s !== page) s.recycle(); return slice(px, w, h, find(px, w, h), tight)
    }

    // ---- slanted panels, and those that run off the page ----
    /** Four sides: the flat ones by their height at the left and right rim, the steep ones by their place at the top and the bottom. */
    private class Piece(val top: Pair<Float, Float>, val foot: Pair<Float, Float>, val left: Pair<Float, Float>, val right: Pair<Float, Float>)

    /** Cuts [from] on along every pale strip that runs right through it, level or aslant. If [tight], a slanted piece ends in the middle of its slope, so that neighbours do not overlap. */
    private fun slice(px: IntArray, w: Int, h: Int, from: List<RectF>, tight: Boolean): List<RectF> {
        val rim = ArrayList<Int>(); for (y in 0 until h) for (x in 0 until w) if (x < 3 || y < 3 || x >= w - 3 || y >= h - 3) rim += px[y * w + x]
        fun mid(shift: Int) = rim.map { it shr shift and 255 }.sorted()[rim.size / 2]
        val cr = mid(16); val cg = mid(8); val cb = mid(0)
        fun like(c: Int) = abs((c shr 16 and 255) - cr) < 30 && abs((c shr 8 and 255) - cg) < 30 && abs((c and 255) - cb) < 30
        val even = rim.count(::like) > rim.size * .7f
        val pale = BooleanArray(w * h) { val c = px[it]; val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; min(r, min(g, b)) > 205 && max(r, max(g, b)) - min(r, min(g, b)) < 28 || even && like(c) }
        // black and white: much of the drawing is as white as the paper, so a gap only counts between the borders of two panels
        val step = max(1, px.size / 4000); val grey = (px.indices step step).count { val c = px[it]; val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; max(r, max(g, b)) - min(r, min(g, b)) < 22 } > .97f * (px.size / step)
        val ink = if (grey) BooleanArray(w * h) { (px[it] shr 8 and 255) < 150 } else null
        val out = ArrayList<RectF>(); for (r in from) cut(pale, ink, w, h, Piece(r.top * h to r.top * h, r.bottom * h to r.bottom * h, r.left * w to r.left * w, r.right * w to r.right * w), tight, out, 0)
        val good = out.filter { r -> if (r.width() < .05f * w || r.height() < .03f * h) return@filter false; var n = 0; var all = 0; for (y in r.top.toInt() until min(h, r.bottom.toInt())) for (x in r.left.toInt() until min(w, r.right.toInt())) { all++; if (pale[y * w + x]) n++ }; n < all * .94f }
        return if (good.size <= from.size) from else good.map { RectF(it.left / w, it.top / h, it.right / w, it.bottom / h) }
    }

    private fun cut(pale: BooleanArray, ink: BooleanArray?, w: Int, h: Int, q: Piece, tight: Boolean, out: ArrayList<RectF>, deep: Int) {
        fun at(s: Pair<Float, Float>, t: Float, n: Int) = s.first + (s.second - s.first) * t / n
        fun corner(flat: Pair<Float, Float>, steep: Pair<Float, Float>): FloatArray { var x = steep.first; var y = 0f; repeat(4) { y = at(flat, x, w); x = at(steep, y, h) }; return floatArrayOf(x, y) }
        val tl = corner(q.top, q.left); val tr = corner(q.top, q.right); val bl = corner(q.foot, q.left); val br = corner(q.foot, q.right); val high = (bl[1] - tl[1] + br[1] - tr[1]) / 2; val broad = (tr[0] - tl[0] + br[0] - bl[0]) / 2
        /** The best strip from side to side: its two ends. */
        fun strip(flat: Boolean): FloatArray? {
            val a0 = tl; val a1 = if (flat) bl else tr; val b0 = if (flat) tr else bl; val b1 = br; val n = (if (flat) broad else high).toInt(); val size = (if (flat) high else broad).toInt(); val least = max(12f, if (flat) .06f * h else .10f * w).toInt(); if (size < 2 * least || n < 20) return null
            val lean = min(.17f * n, size * .45f).toInt(); var best: FloatArray? = null; var top = 0f; val share = FloatArray(size); val step = max(1, n / 160); val jump = max(1, n / 200)
            for (s in -lean..lean step step) {
                for (p in 0 until size) { val e = p + s; share[p] = if (p < least || p > size - least || e < least || e > size - least) -1f else { val u = p / size.toFloat(); val v = e / size.toFloat(); val ax = a0[0] + (a1[0] - a0[0]) * u; val ay = a0[1] + (a1[1] - a0[1]) * u; val bx = b0[0] + (b1[0] - b0[0]) * v; val by = b0[1] + (b1[1] - b0[1]) * v
                    var hit = 0; var all = 0; var i = 0; while (i < n) { val t = (i + .5f) / n; if (pale[(ay + (by - ay) * t).toInt().coerceIn(0, h - 1) * w + (ax + (bx - ax) * t).toInt().coerceIn(0, w - 1)]) hit++; all++; i += jump }; hit / all.toFloat() } }
                for (p in 0 until size) { val f = share[p]; if (f < .8f || f - abs(s) / n.toFloat() * .05f <= top) continue
                    // a strip with drawings on both sides, not a bright wall
                    if (f < .97f) { var g = 1; while (p + g < size && share[p + g] > .75f * f) g++; var k = 1; while (p - k >= 0 && share[p - k] > .75f * f) k++; if (g + k - 1 > .035f * max(w, h)) continue }
                    if (ink != null) { if (f < .93f) continue
                        fun line(p: Int): Float { if (p !in 0 until size || p + s !in 0 until size) return 1f; val u = p / size.toFloat(); val v = (p + s) / size.toFloat(); val ax = a0[0] + (a1[0] - a0[0]) * u; val ay = a0[1] + (a1[1] - a0[1]) * u; val bx = b0[0] + (b1[0] - b0[0]) * v; val by = b0[1] + (b1[1] - b0[1]) * v; var hit = 0; var all = 0; var i = 0; while (i < n) { val t = (i + .5f) / n; if (ink[(ay + (by - ay) * t).toInt().coerceIn(0, h - 1) * w + (ax + (bx - ax) * t).toInt().coerceIn(0, w - 1)]) hit++; all++; i += jump }; return hit / all.toFloat() }
                        val reach = max(8, (.045f * max(w, h)).toInt()); if ((1..reach).none { line(p + it) > .5f } || (1..reach).none { line(p - it) > .5f }) continue }
                    top = f - abs(s) / n.toFloat() * .05f; val u = p / size.toFloat(); val v = (p + s) / size.toFloat(); best = floatArrayOf(a0[0] + (a1[0] - a0[0]) * u, a0[1] + (a1[1] - a0[1]) * u, b0[0] + (b1[0] - b0[0]) * v, b0[1] + (b1[1] - b0[1]) * v) }
            }
            return best
        }
        val flat = if (deep < 8) strip(true) else null; val c = flat ?: if (deep < 8) strip(false) else null
        if (c == null) { out += if (tight) RectF((tl[0] + bl[0]) / 2, (tl[1] + tr[1]) / 2, (tr[0] + br[0]) / 2, (bl[1] + br[1]) / 2) else RectF(min(tl[0], bl[0]).coerceAtLeast(0f), min(tl[1], tr[1]).coerceAtLeast(0f), max(tr[0], br[0]).coerceAtMost(w.toFloat()), max(bl[1], br[1]).coerceAtMost(h.toFloat())); return }
        if (flat != null) { val k = (c[3] - c[1]) / (c[2] - c[0]); val s = c[1] - k * c[0] to c[1] + k * (w - c[0]); cut(pale, ink, w, h, Piece(q.top, s, q.left, q.right), tight, out, deep + 1); cut(pale, ink, w, h, Piece(s, q.foot, q.left, q.right), tight, out, deep + 1) }
        else { val k = (c[2] - c[0]) / (c[3] - c[1]); val s = c[0] - k * c[1] to c[0] + k * (h - c[1]); cut(pale, ink, w, h, Piece(q.top, q.foot, q.left, s), tight, out, deep + 1); cut(pale, ink, w, h, Piece(q.top, q.foot, s, q.right), tight, out, deep + 1) }
    }

    // ---- which balloon comes next ----
    private val RUNS = Regex("(…|\\.\\.\\.|—|,)[\"”]?$"); private val ON = Regex("^[\"“]?(…|\\.\\.\\.|—|\\p{Ll})"); private val LONG = Regex("\\p{L}{6,}")
    /** Words in the name of a book or its file that say it is a manga. */
    val MANGA = Regex("manga|tankobon|shonen|shounen|shojo|seinen|one[- _]?piece|one[- _]?punch|naruto|boruto|bleach|dragon[- _]?ball|attack on titan|shingeki|demon slayer|kimetsu|jujutsu|chainsaw man|my hero academia|boku no hero|death ?note|hunter ?x ?hunter|fullmetal|berserk|vagabond|tokyo ghoul|tokyo revengers|haikyu+|spy ?x ?family|vinland saga|black clover|fairy tail|gintama|jojo|kingdom ch|slam dunk|sailor moon|inuyasha|dr\\.? ?stone|blue lock|frieren|monster (?:vol|ch)|akira|20th century boys|uzumaki|gantz|hellsing|dandadan|kaiju no|oshi no ko|mob psycho|parasyte|detective conan|case closed|(?:\\b|_)raws?(?:\\b|_)", RegexOption.IGNORE_CASE)
    /** Two balloons side by side of which one plainly goes on with what the other began: +1 for each pair read from the right, -1 for each read from the left. */
    fun <T> beside(l: List<T>, box: (T) -> RectF, text: (T) -> String): List<Int> { val out = ArrayList<Int>()
        for (a in l) for (b in l) { val p = box(a); val q = box(b); if (p.right > q.left + q.width() * .2f || min(p.bottom, q.bottom) - max(p.top, q.top) < .5f * min(p.height(), q.height())) continue // a stands to the left of b
            fun on(x: T, y: T) = RUNS.containsMatchIn(text(x).trim()) && ON.containsMatchIn(text(y).trim())
            val left = on(a, b); val right = on(b, a); if (left != right) out += if (right) 1 else -1 }
        return out }
    private fun gap(a: RectF, b: RectF) = kotlin.math.hypot(max(0f, max(a.left - b.right, b.left - a.right)), max(0f, max(a.top - b.bottom, b.top - a.bottom)))

    /**
     * The balloons of one panel in the order they are said. The eye goes from the top to the bottom and from the side the book is read from,
     * but rather on to a balloon that hangs on the last one than across the picture; what is said counts too. Of all the ways through the
     * panel, the one with the least against it. [tall] is how high the page is for its width.
     */
    fun <T> talk(l: List<T>, rtl: Boolean, tall: Float, box: (T) -> RectF, text: (T) -> String): List<T> {
        val n = l.size; if (n < 2) return l; if (n > 12) return order(l, rtl, .3f, box)
        val b = l.map { box(it).let { r -> if (rtl) RectF(1 - r.right, r.top * tall, 1 - r.left, r.bottom * tall) else RectF(r.left, r.top * tall, r.right, r.bottom * tall) } }
        /** How wrong it is to read [i] before [j]. */
        fun early(i: Int, j: Int): Float { val a = b[i]; val c = b[j]; val v = (min(a.bottom, c.bottom) - max(a.top, c.top)) / min(a.height(), c.height()).coerceAtLeast(1e-4f); val h = (min(a.right, c.right) - max(a.left, c.left)) / min(a.width(), c.width()).coerceAtLeast(1e-4f)
            val under = a.centerY() > c.centerY(); val after = c.centerX() < a.centerX() && h < .5f
            return if (v < .15f) { if (under) 1f else 0f } else if (v > .6f || h < .1f && v > .45f) { if (after) 1f else if (under && h >= .5f) .4f else 0f } else (if (under) .12f else 0f) + if (after) .06f else 0f }
        val e = Array(n) { i -> FloatArray(n) { j -> if (i == j) 0f else early(i, j) } }; val rare = l.map { t -> LONG.findAll(text(t).lowercase()).map { it.value }.toSet() }; val hang = Array(n) { i -> BooleanArray(n) { j -> gap(b[i], b[j]) < .014f } }
        val way = Array(n) { i -> FloatArray(n) { j -> gap(b[i], b[j]) - (if (RUNS.containsMatchIn(text(l[i])) && ON.containsMatchIn(text(l[j]))) .1f else 0f) - if (rare[i].any { it in rare[j] }) .04f else 0f } }
        val cost = Array(1 shl n) { FloatArray(n) { Float.MAX_VALUE } }; val came = Array(1 shl n) { IntArray(n) { -1 } }; for (i in 0 until n) cost[1 shl i][i] = e[i].sum()
        for (m in 1 until (1 shl n)) for (i in 0 until n) { val c = cost[m][i]; if (c == Float.MAX_VALUE) continue
            for (j in 0 until n) { if (m shr j and 1 != 0) continue; var x = c + way[i][j]
                for (k in 0 until n) if (k != j && m shr k and 1 == 0) x += if (hang[i][j] && b[i].top <= b[k].bottom) min(e[j][k], .15f) else e[j][k]
                val to = m or (1 shl j); if (x < cost[to][j]) { cost[to][j] = x; came[to][j] = i } } }
        var m = (1 shl n) - 1; var i = (0 until n).minByOrNull { cost[m][it] }!!; val out = ArrayList<T>(); while (i >= 0) { out += l[i]; val p = came[m][i]; m = m and (1 shl i).inv(); i = p }; return out.asReversed()
    }

    fun find(px: IntArray, w: Int, h: Int): List<RectF> {
        val whole = listOf(RectF(0f, 0f, 1f, 1f)); val r = max(2, w / 80); val rim = ArrayList<Int>(); for (y in 0 until h) for (x in 0 until w) if (x < r || y < r || x >= w - r || y >= h - r) rim += px[y * w + x]
        fun mid(shift: Int) = rim.map { it shr shift and 255 }.sorted()[rim.size / 2]
        val cr = mid(16); val cg = mid(8); val cb = mid(0)
        val near = BooleanArray(w * h) { val c = px[it]; abs((c shr 16 and 255) - cr) < 34 && abs((c shr 8 and 255) - cg) < 34 && abs((c and 255) - cb) < 34 }
        // the gutter: all of the paper that can be reached from the rim
        val out = BooleanArray(w * h); val stack = IntArray(w * h); var n = 0
        fun pour(i: Int) { if (near[i] && !out[i]) { out[i] = true; stack[n++] = i } }
        for (x in 0 until w) { pour(x); pour((h - 1) * w + x) }; for (y in 0 until h) { pour(y * w); pour(y * w + w - 1) }
        while (n > 0) { val i = stack[--n]; val x = i % w; if (x > 0) pour(i - 1); if (x < w - 1) pour(i + 1); if (i >= w) pour(i - w); if (i < w * (h - 1)) pour(i + w) }
        val seen = out.copyOf(); val l = ArrayList<IntArray>()
        for (s in seen.indices) { if (seen[s]) continue; var x0 = w; var y0 = h; var x1 = 0; var y1 = 0; seen[s] = true; stack[n++] = s
            fun go(i: Int) { if (!seen[i]) { seen[i] = true; stack[n++] = i } }
            while (n > 0) { val i = stack[--n]; val x = i % w; val y = i / w; if (x < x0) x0 = x; if (x + 1 > x1) x1 = x + 1; if (y < y0) y0 = y; if (y + 1 > y1) y1 = y + 1; if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); if (y > 0) go(i - w); if (y < h - 1) go(i + w) }
            if ((x1 - x0) * (y1 - y0) > .012f * w * h && min(x1 - x0, y1 - y0) > .06f * w) l += intArrayOf(x0, y0, x1, y1) }
        fun over(a: IntArray, b: IntArray) = max(0, min(a[2], b[2]) - max(a[0], b[0])) * max(0, min(a[3], b[3]) - max(a[1], b[1]))
        var again = true
        while (again) { again = false; find@ for (i in l.indices) for (j in l.indices) if (i != j && over(l[i], l[j]) > .6f * (l[j][2] - l[j][0]) * (l[j][3] - l[j][1])) { val a = l[i]; val b = l[j]; l[i] = intArrayOf(min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3])); l.removeAt(j); again = true; break@find } }
        if (l.sumOf { (it[2] - it[0]) * (it[3] - it[1]) } < .35f * w * h) return whole
        return l.map { RectF(it[0] / w.toFloat(), it[1] / h.toFloat(), it[2] / w.toFloat(), it[3] / h.toFloat()) }
    }

    /** Puts things in the order they are read: row after row, and in a row from the side the book is read from. [slack] is how far two rows may run into each other. */
    fun <T> order(l: List<T>, rtl: Boolean, slack: Float = .12f, box: (T) -> RectF): List<T> {
        if (l.size < 2) return l
        fun lo(t: T, down: Boolean) = box(t).let { if (down) it.top else if (rtl) -it.right else it.left }
        fun hi(t: T, down: Boolean) = box(t).let { if (down) it.bottom else if (rtl) -it.left else it.right }
        for (down in listOf(true, false)) { val s = l.sortedBy { lo(it, down) }
            for (i in 1 until s.size) { val a = s.subList(0, i); val b = s.subList(i, s.size); val room = slack * min(a.minOf { hi(it, down) - lo(it, down) }, b.minOf { hi(it, down) - lo(it, down) })
                if (a.maxOf { hi(it, down) } - b.minOf { lo(it, down) } <= room) return order(a, rtl, slack, box) + order(b, rtl, slack, box) } }
        return l.sortedBy { lo(it, true) + .35f * lo(it, false) }
    }
}
