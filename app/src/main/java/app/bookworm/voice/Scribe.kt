package app.bookworm.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.RectF
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.util.zip.GZIPInputStream
import kotlin.math.*

/**
 * Reads pages in a joined-up hand, such as Urdu's hanging Nastaliq, which the ordinary letter reader cannot follow.
 * One network finds the lines, a second reads each line, and a list of common words settles what the eye leaves open.
 */
class Scribe(finder: File, reader: File, letters: File, words: File? = null) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private fun session(f: File) = OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); env.createSession(f.path, o) }
    private val lines = session(finder); private val eye = try { session(reader) } catch (e: Throwable) { lines.close(); throw e }
    private val chars: List<String>; private val high: Int; private val wide: Int; private val space: Int
    private val common = HashMap<String, Float>(120_000)

    init {
        val v = JSONObject(letters.readText()); val a = v.getJSONArray("chars"); chars = (0 until a.length()).map(a::getString); high = v.getInt("img_height"); wide = v.getInt("max_width"); space = chars.indexOf(" ") + 1
        var all = 0.0; val n = HashMap<String, Double>(120_000)
        if (words != null) GZIPInputStream(words.inputStream()).bufferedReader().forEachLine { l -> val t = l.indexOf('\t'); val c = l.substring(t + 1).trim().toDoubleOrNull(); if (t > 0 && c != null) { val k = bare(l.substring(0, t)); n[k] = (n[k] ?: 0.0) + c; all += c } }
        for ((k, c) in n) common[k] = ln(c / all).toFloat()
    }

    private class Line(val x0: Float, val y0: Float, val x1: Float, val y1: Float) { val h get() = y1 - y0; val mid get() = (y0 + y1) / 2 }
    private class Seen(val text: String, val x0: Float, val x1: Float, val sure: Float)

    /** The words of a page given as shades of grey, in the order they are read. */
    fun read(grey: FloatArray, w: Int, h: Int, alive: () -> Boolean = { true }): List<Word> {
        val g = even(grey, w, h); val rows = rows(find(g, w, h), g, w); if (rows.isEmpty()) return emptyList()
        val left = rows.flatten().minOf { it.x0 }; val right = rows.flatten().maxOf { it.x1 }; val mids = rows.map { r -> r.map { it.mid }.average().toFloat() }; val pitch = mids.zipWithNext { a, b -> b - a }.sorted().let { it.getOrNull(it.size / 2) ?: 0f }
        val out = ArrayList<Word>(); var line = -1; var block = 0; var short = true
        rows.forEachIndexed { n, row ->
            row.forEachIndexed { i, l ->
                if (!alive()) return emptyList(); val seen = look(g, w, h, l); if (seen.isEmpty() || seen.sumOf { it.sure.toDouble() } / seen.size < .45) return@forEachIndexed
                // a line of a poem, a heading, or the first line after one that ended early stands by itself
                val apart = row.size > 1 || short || l.x1 < right - (right - left) * .07f || n > 0 && mids[n] - mids[n - 1] > pitch * 1.55f
                line++; if (apart) block++
                for (s in seen) out += Word(s.text, RectF(s.x0 / w, (l.y0 / h).coerceIn(0f, 1f), s.x1 / w, (l.y1 / h).coerceIn(0f, 1f)), line, block)
                short = row.size > 1 || l.x0 > left + (right - left) * .12f
            }
        }
        return out
    }

    // ---- where the lines are ----
    private fun find(g: FloatArray, w: Int, h: Int): List<Line> {
        val k = min(1f, (if (max(w, h) > 1900) 1600f else 1280f) / max(w, h)); val rh = max(32, (h * k / 32).roundToInt() * 32); val rw = max(32, (w * k / 32).roundToInt() * 32)
        val s = resize(g, w, h, 0f, 0f, w.toFloat(), h.toFloat(), rw, rh, false); val n = rw * rh; val x = FloatArray(3 * n); val mean = floatArrayOf(.485f, .456f, .406f); val dev = floatArrayOf(.229f, .224f, .225f)
        for (c in 0..2) for (i in 0 until n) x[c * n + i] = (s[i] / 255f - mean[c]) / dev[c]
        val p = FloatArray(n); val on = BooleanArray(n)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, 3, rh.toLong(), rw.toLong())).use { t -> lines.run(mapOf("image" to t)).use { r ->
            (r.get("prob").get() as OnnxTensor).floatBuffer.get(p); val e = FloatArray(n); (r.get("sep").get() as OnnxTensor).floatBuffer.get(e); for (i in 0 until n) on[i] = p[i] * (1 - .65f * e[i]).coerceIn(0f, 1f) > .34f } }
        val out = ArrayList<Line>(); val todo = IntArray(n); val sx = w / rw.toFloat(); val sy = h / rh.toFloat()
        for (start in 0 until n) if (on[start]) {
            var a = 0; var b = 0; todo[b++] = start; on[start] = false; var x0 = rw; var x1 = 0; var y0 = rh; var y1 = 0; var sum = 0f
            while (a < b) { val i = todo[a++]; val cx = i % rw; val cy = i / rw; sum += p[i]; x0 = min(x0, cx); x1 = max(x1, cx + 1); y0 = min(y0, cy); y1 = max(y1, cy + 1)
                for (dy in -1..1) for (dx in -1..1) { val nx = cx + dx; val ny = cy + dy; if (nx in 0 until rw && ny in 0 until rh) { val j = ny * rw + nx; if (on[j]) { on[j] = false; todo[b++] = j } } } }
            if (x1 - x0 >= 6 && y1 - y0 >= 3 && sum / b >= .44f) out += Line(x0 * sx, y0 * sy, x1 * sx, y1 * sy)
        }
        return out
    }

    /**
     * From the top down, and in each row from the right. The halves of couplets stand side by side with a gutter between them that
     * runs down the page; a wide gap found in one row only is just a wide gap.
     */
    private fun rows(l: List<Line>, g: FloatArray, w: Int): List<List<Line>> {
        val rows = ArrayList<ArrayList<Line>>()
        for (b in l.sortedBy { it.mid }) { val r = rows.lastOrNull(); if (r != null && b.mid - r.map { it.mid }.average() < .5f * min(b.h, r[0].h) && r.none { min(it.x1, b.x1) - max(it.x0, b.x0) > .3f * min(it.x1 - it.x0, b.x1 - b.x0) }) r += b else rows += arrayListOf(b) }
        val whole = rows.map { r -> Line(r.minOf { it.x0 }, r.minOf { it.y0 }, r.maxOf { it.x1 }, r.maxOf { it.y1 }) }
        val spaces = whole.map { r -> val a = r.x0.toInt(); val b = min(w, r.x1.toInt()); val h = r.h; val out = ArrayList<Pair<Float, Float>>(); var from = -1
            for (x in a..b) { val ink = x == b || (r.y0.toInt() until r.y1.toInt()).any { g[it * w + x] < 180f }; if (!ink && from < 0) from = x; if (ink && from >= 0) { if (x - from > 2 && x < b) out += from.toFloat() to x.toFloat(); from = -1 } }
            out.filter { (p, q) -> q - p > h * .4f && p - a > h && b - q > h } to (out.map { it.second - it.first }.sorted().let { it.getOrNull(it.size / 2) ?: 0f }) }
        val gaps = spaces.map { (l, usual) -> l.filter { (p, q) -> q - p > usual * 2.6f } }
        val gutter = gaps.flatten().map { (a, b) -> (a + b) / 2 }.maxByOrNull { x -> gaps.count { r -> r.any { (a, b) -> x in a..b } } }?.takeIf { x -> gaps.count { r -> r.any { (a, b) -> x in a..b } } >= max(3, rows.size / 4) }
        return whole.mapIndexed { i, r -> val cut = gaps[i].filter { (a, b) -> b - a > 2.2f * r.h }.ifEmpty { listOfNotNull(gutter?.let { x -> spaces[i].first.filter { (a, b) -> x in a - r.h..b + r.h }.maxByOrNull { (a, b) -> b - a } }) }; var x1 = r.x1
            cut.asReversed().map { (a, b) -> Line(b - (b - a) * .15f, r.y0, x1, r.y1).also { x1 = a + (b - a) * .15f } } + Line(r.x0, r.y0, x1, r.y1) }
    }

    // ---- what a line says ----
    private fun look(g: FloatArray, w: Int, h: Int, l: Line): List<Seen> {
        val x0 = (l.x0 - .6f * l.h).coerceAtLeast(0f); val x1 = (l.x1 + .6f * l.h).coerceAtMost(w.toFloat()); val y0 = (l.y0 - .45f * l.h).coerceAtLeast(0f); val y1 = (l.y1 + .45f * l.h).coerceAtMost(h.toFloat())
        val nw = ceil(((x1 - x0) * high / (y1 - y0)).roundToInt().coerceIn(16, wide) / 4f).toInt() * 4; val s = resize(g, w, h, x0, y0, x1, y1, nw, high, true); for (i in s.indices) s[i] = s[i].coerceIn(0f, 255f) / 127.5f - 1f
        val steps: Int; val n: Int; val p: FloatArray
        OnnxTensor.createTensor(env, FloatBuffer.wrap(s), longArrayOf(1, 1, high.toLong(), nw.toLong())).use { t -> eye.run(mapOf("image" to t)).use { r -> val o = r.get(0) as OnnxTensor; steps = o.info.shape[1].toInt(); n = o.info.shape[2].toInt(); p = FloatArray(steps * n); o.floatBuffer.get(p) } }
        val best = IntArray(steps)
        for (t in 0 until steps) { var m = 0; for (c in 1 until n) if (p[t * n + c] > p[t * n + m]) m = c; best[t] = m; val top = p[t * n + m]; var sum = 0.0; for (c in 0 until n) sum += exp((p[t * n + c] - top).toDouble()); val z = top + ln(sum).toFloat(); for (c in 0 until n) p[t * n + c] -= z }
        // words from the left of the line to the right, as they lie on the paper
        val seen = ArrayList<Seen>(); var a = 0; fun x(t: Float) = x0 + (t * 4f / nw).coerceIn(0f, 1f) * (x1 - x0)
        while (a < steps) {
            if (best[a] == space) { a++; continue }; var b = a; while (b < steps && best[b] != space) b++
            val ink = (a until b).filter { best[it] != 0 }
            if (ink.isNotEmpty()) { val plain = StringBuilder(); for (t in ink) if (t == a || best[t - 1] != best[t]) plain.append(chars[best[t] - 1]); val sure = ink.map { exp(p[it * n + best[it]]) }
                val t = if (plain.any { Character.isLetter(it) && app.bookworm.data.Script.rtl(it) } && !(sure.min() > .9f && bare(turn(plain.toString())) in common)) weigh(p, n, a, b) ?: plain.toString() else plain.toString()
                seen += Seen(turn(t), x(ink.first() - 1f), x(ink.last() + 2f), sure.average().toFloat()) }
            a = b
        }
        return order(seen)
    }

    /** From how words lie to how they are read: from the right, but a run of Latin words from the left. */
    private fun order(l: List<Seen>): List<Seen> {
        val out = ArrayList<Seen>(); var i = l.size - 1; fun latin(s: Seen) = s.text.any { it in 'A'..'Z' || it in 'a'..'z' }
        while (i >= 0) { var j = i; if (latin(l[i])) { while (j > 0 && latin(l[j - 1])) j--; for (k in j..i) out += l[k] } else out += l[i]; i = j - 1 }
        // a vowel sign that slipped over the gap belongs to the word before it
        for (k in 1 until out.size) { val t = out[k].text; val n = t.takeWhile(::sign); if (n.isNotEmpty()) { out[k - 1] = out[k - 1].let { Seen(it.text + n, it.x0, it.x1, it.sure) }; out[k] = out[k].let { Seen(t.substring(n.length), it.x0, it.x1, it.sure) } } }
        return out.filter { it.text.isNotBlank() }
    }

    private class Path(val up: Path?, val c: Int) { val next = HashMap<Int, Path>(4); fun to(c: Int) = next.getOrPut(c) { Path(this, c) } }
    private class Odds(var blank: Float = LOW, var ink: Float = LOW) { val all get() = add(blank, ink) }

    /** The likeliest reading of one word, weighing what was seen against how common the word is. */
    private fun weigh(p: FloatArray, n: Int, from: Int, to: Int): String? {
        val root = Path(null, 0); var now = mapOf(root to Odds(0f)); val top = IntArray(5)
        for (t in from until to) {
            val o = t * n; var k = 0; for (c in 0 until n) if (p[o + c] > -9f && c != space) { if (k < top.size) top[k++] = c else { var low = 0; for (i in 1 until k) if (p[o + top[i]] < p[o + top[low]]) low = i; if (p[o + c] > p[o + top[low]]) top[low] = c } }
            val next = HashMap<Path, Odds>()
            for ((path, was) in now) for (i in 0 until k) { val c = top[i]; val q = p[o + c]
                if (c == 0) next.getOrPut(path) { Odds() }.let { it.blank = add(it.blank, was.all + q) }
                else if (path.c == c) { next.getOrPut(path) { Odds() }.let { it.ink = add(it.ink, was.ink + q) }; if (was.blank > LOW) next.getOrPut(path.to(c)) { Odds() }.let { it.ink = add(it.ink, was.blank + q) } }
                else next.getOrPut(path.to(c)) { Odds() }.let { it.ink = add(it.ink, was.all + q) } }
            now = if (next.size > BEAM) next.entries.sortedByDescending { it.value.all }.take(BEAM).associate { it.key to it.value } else next
        }
        return now.mapNotNull { (path, odds) -> val b = StringBuilder(); var x: Path? = path; while (x != null && x.up != null) { b.append(chars[x.c - 1].reversed()); x = x.up }; if (b.isEmpty()) null else b.reverse().toString().let { s -> s to odds.all + if (common.isEmpty()) 0f else .4f * (common[bare(turn(s))] ?: RARE) } }.maxByOrNull { it.second }?.first
    }

    override fun close() { lines.close(); eye.close() }

    companion object {
        private const val LOW = -1e9f; private const val BEAM = 14; private const val RARE = -18f
        private fun add(a: Float, b: Float) = if (a <= LOW) b else if (b <= LOW) a else max(a, b) + ln(1f + exp(-abs(a - b)))
        /** Old paper is yellow and unevenly lit; this makes it white all over. */
        fun even(g: FloatArray, w: Int, h: Int): FloatArray {
            val b = 16; val sw = (w + b - 1) / b; val sh = (h + b - 1) / b; var s = resize(g, w, h, 0f, 0f, w.toFloat(), h.toFloat(), sw, sh, false)
            fun over(a: FloatArray, most: Boolean) = FloatArray(a.size).also { o -> for (y in 0 until sh) for (x in 0 until sw) { var v = if (most) 0f else 999f; for (j in max(0, y - 2)..min(sh - 1, y + 2)) for (i in max(0, x - 2)..min(sw - 1, x + 2)) { val q = a[j * sw + i]; v = if (most) max(v, q) else min(v, q) }; o[y * sw + x] = v } }
            s = over(over(s, true), false)
            repeat(3) { s = FloatArray(s.size).also { o -> for (y in 0 until sh) for (x in 0 until sw) { var v = 0f; var n = 0; for (j in max(0, y - 2)..min(sh - 1, y + 2)) for (i in max(0, x - 2)..min(sw - 1, x + 2)) { v += s[j * sw + i]; n++ }; o[y * sw + x] = v / n } } }
            val out = FloatArray(g.size)
            for (y in 0 until h) { val fy = ((y + .5f) / b - .5f).coerceIn(0f, sh - 1f); val y0 = fy.toInt(); val y1 = min(sh - 1, y0 + 1); val ty = fy - y0
                for (x in 0 until w) { val fx = ((x + .5f) / b - .5f).coerceIn(0f, sw - 1f); val x0 = fx.toInt(); val x1 = min(sw - 1, x0 + 1); val tx = fx - x0
                    val p = (s[y0 * sw + x0] * (1 - tx) + s[y0 * sw + x1] * tx) * (1 - ty) + (s[y1 * sw + x0] * (1 - tx) + s[y1 * sw + x1] * tx) * ty; out[y * w + x] = (g[y * w + x] / max(p, 40f) * 250f).coerceIn(0f, 255f) } }
            return out
        }
        private fun sign(c: Char) = Character.getType(c) == Character.NON_SPACING_MARK.toInt()
        private fun bare(s: String) = buildString(s.length) { for (c in s) if (Character.isLetter(c)) append(c) }
        private val AS_IS = Regex("[0-9A-Za-z\u06F0-\u06F9\u0660-\u0669]+(?:[.,:/٫٬-][0-9A-Za-z\u06F0-\u06F9\u0660-\u0669]+)*"); private const val PAIRS = "()[]{}<>«»"

        /** The letters of a word as they lie on the paper, put in the order they are written; numbers stay as they are. */
        fun turn(s: String): String {
            if (s.none { app.bookworm.data.Script.rtl(it) } && s.any { it.isLetterOrDigit() }) return s
            val out = StringBuilder(); val runs = AS_IS.findAll(s).toList(); var end = s.length
            for (m in runs.asReversed()) { for (i in end - 1 downTo m.range.last + 1) out.append(mirror(s[i])); out.append(m.value); end = m.range.first }
            for (i in end - 1 downTo 0) out.append(mirror(s[i])); return out.toString()
        }
        private fun mirror(c: Char): Char { val i = PAIRS.indexOf(c); return if (i < 0) c else PAIRS[i xor 1] }

        /** A piece of a picture at another size: smooth when made larger, averaged when made smaller. */
        fun resize(g: FloatArray, w: Int, h: Int, x0: Float, y0: Float, x1: Float, y1: Float, W: Int, H: Int, cubic: Boolean): FloatArray {
            fun near(a: Float) = abs(a).let { x -> if (!cubic) max(0f, 1 - x) else if (x < 1) (1.5f * x - 2.5f) * x * x + 1 else if (x < 2) ((-.5f * x + 2.5f) * x - 4) * x + 2 else 0f }
            class Tap(val from: Int, val by: FloatArray)
            fun taps(a: Float, b: Float, n: Int, size: Int): Array<Tap> { val k = (b - a) / n; val f = max(1f, k); val reach = (if (cubic) 2f else 1f) * f
                return Array(n) { i -> val c = a + (i + .5f) * k; val lo = max(0, (c - reach + .5f).toInt()); val hi = min(size, (c + reach + .5f).toInt()).coerceAtLeast(lo + 1).coerceAtMost(size); val lo2 = min(lo, hi - 1); val v = FloatArray(hi - lo2) { near((lo2 + it + .5f - c) / f) }; val s = v.sum(); if (s != 0f) for (j in v.indices) v[j] /= s else v[0] = 1f; Tap(lo2, v) } }
            val tx = taps(x0, x1, W, w); val ty = taps(y0, y1, H, h); val a = ty.minOf { it.from }; val b = ty.maxOf { it.from + it.by.size }; val mid = FloatArray((b - a) * W)
            for (y in a until b) for (x in 0 until W) { val t = tx[x]; var v = 0f; val o = y * w + t.from; for (i in t.by.indices) v += g[o + i] * t.by[i]; mid[(y - a) * W + x] = v }
            val out = FloatArray(W * H); for (y in 0 until H) { val t = ty[y]; for (i in t.by.indices) { val q = t.by[i]; val o = (t.from + i - a) * W; for (x in 0 until W) out[y * W + x] += mid[o + x] * q } }
            return out
        }
    }
}
