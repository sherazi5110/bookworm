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
    fun find(page: Bitmap): List<RectF> {
        val k = 500f / max(page.width.toFloat(), page.height * .7f); val w = (page.width * k).roundToInt().coerceAtLeast(8); val h = (page.height * k).roundToInt().coerceAtLeast(8)
        val s = shrink(page, w, h); val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h); if (s !== page) s.recycle(); return find(px, w, h)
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
