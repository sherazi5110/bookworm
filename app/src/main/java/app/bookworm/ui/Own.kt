package app.bookworm.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Ornaments made from the reader's own pictures. They are kept with the other pictures, so a backup has them too, and never leave the device. */
object Own {
    private const val MARK = "own_"
    /** The ornaments that came with the app together with these, or null while there are none. */
    var whole by mutableStateOf<Map<String, Ornament>?>(null); private set
    private fun home(c: Context) = File(c.filesDir, "pictures").apply { mkdirs() }

    fun load(c: Context) {
        val all = home(c).listFiles().orEmpty().filter { it.name.startsWith(MARK) }.sortedBy { it.name }.mapNotNull { f ->
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); if (o.outWidth <= 0 || o.outHeight <= 0) null else f.nameWithoutExtension to made(f, o.outWidth.toFloat() / o.outHeight) }.toMap(LinkedHashMap())
        whole = if (all.isEmpty()) null else SHIPPED + all
    }
    private fun made(f: File, ratio: Float): Ornament { val h = minOf(102f, 140f / ratio); return Ornament("Figurine", "Figurines", 0, h * ratio, h, file = f.path) }

    /** Takes the plain background off a picture and keeps what is on it, each thing by itself. Empty if the picture cannot be opened. */
    fun add(c: Context, uri: Uri): List<String> {
        val b = try { ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, i, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = max(i.size.width, i.size.height) / 2048f; if (k > 1) d.setTargetSize((i.size.width / k).toInt().coerceAtLeast(1), (i.size.height / k).toInt().coerceAtLeast(1)) } } catch (_: Exception) { return emptyList() }
        val stamp = System.currentTimeMillis().toString(36)
        val keys = cut(b.copy(Bitmap.Config.ARGB_8888, false)).map(::smooth).mapIndexed { i, o -> val k = max(o.width, o.height) / 900f; val s = if (k > 1) Bitmap.createScaledBitmap(o, (o.width / k).toInt().coerceAtLeast(1), (o.height / k).toInt().coerceAtLeast(1), true) else o
            "$MARK${stamp}_%02d".format(i).also { n -> File(home(c), "$n.png").outputStream().use { s.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
        load(c); return keys
    }
    fun remove(c: Context, key: String) { if (key.startsWith(MARK)) { File(home(c), "$key.png").delete(); load(c) } }

    /**
     * Clears what lies round the things in the picture, if that is all of nearly one colour: from the edges inwards, step by step, as long as the colour
     * hardly changes. How much it may change depends on how even the background is, so that a white figure on white keeps its outline. What is then left
     * in separate pieces becomes separate ornaments. A picture with a busy background gets a frame instead and stands on the shelf as a photograph.
     */
    fun cut(b: Bitmap): List<Bitmap> {
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); val out = BooleanArray(w * h); val line = IntArray(w * h)
        val rim = ((0 until w).flatMap { listOf(it, (h - 1) * w + it) } + (0 until h).flatMap { listOf(it * w, it * w + w - 1) }).toIntArray()
        fun far(a: Int, c: Int) = max(abs(Color.red(a) - Color.red(c)), max(abs(Color.green(a) - Color.green(c)), abs(Color.blue(a) - Color.blue(c))))
        if (rim.count { Color.alpha(px[it]) < 20 } >= rim.size / 2) for (i in px.indices) out[i] = Color.alpha(px[i]) < 24
        else {
            fun mid(f: (Int) -> Int) = rim.map { f(px[it]) }.sorted()[rim.size / 2]
            val back = Color.rgb(mid(Color::red), mid(Color::green), mid(Color::blue)); val rough = rim.map { far(px[it], back) }.sorted()[rim.size * 3 / 4]
            if (rough > 26) return listOf(framed(b)); val most = (14 + rough * 2).coerceAtMost(44); val step = (6 + rough).coerceAtMost(16)
            var end = 0; for (i in rim) if (!out[i] && far(px[i], back) < most) { out[i] = true; line[end++] = i }
            var at = 0; while (at < end) { val i = line[at++]; beside(i, w, h) { j -> if (!out[j] && far(px[j], back) < most && far(px[j], px[i]) < step) { out[j] = true; line[end++] = j } } }
            if (end > w * h * .98f) return listOf(framed(b))
            gaps(px, out, line, w, h, back, most * 4 / 7)
            crumbs(px, out, line, w, h, back)
            clean(px, out, w, h, back)
        }
        // the pieces
        class Piece(val n: Int, var l: Int, var t: Int, var r: Int, var d: Int, val of: MutableList<Int>)
        val mark = IntArray(w * h); val all = mutableListOf<Piece>()
        for (s in px.indices) if (!out[s] && mark[s] == 0) { val id = all.size + 1; var end = 0; var at = 0; line[end++] = s; mark[s] = id; var l = w; var t = h; var r = 0; var d = 0
            while (at < end) { val i = line[at++]; val x = i % w; val y = i / w; if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > d) d = y; beside(i, w, h) { j -> if (!out[j] && mark[j] == 0) { mark[j] = id; line[end++] = j } } }
            all += Piece(end, l, t, r, d, mutableListOf(id)) }
        val top = all.maxOfOrNull { it.n } ?: return listOf(framed(b)); val big = all.filter { it.n > top * .12f && it.r - it.l > 24 && it.d - it.t > 24 }.sortedByDescending { it.n }; val whole = mutableListOf<Piece>()
        // a piece that lies mostly within the outline of a larger one belongs to it; crumbs count only there
        fun within(p: Piece, q: Piece): Boolean { val x = minOf(p.r, q.r) - max(p.l, q.l) + 1; val y = minOf(p.d, q.d) - max(p.t, q.t) + 1; return x > 0 && y > 0 && x.toFloat() * y > .6f * (p.r - p.l + 1) * (p.d - p.t + 1) }
        for (p in big) { val q = whole.find { within(p, it) }; if (q == null) whole += p else { q.of += p.of; q.l = minOf(q.l, p.l); q.t = minOf(q.t, p.t); q.r = max(q.r, p.r); q.d = max(q.d, p.d) } }
        if (whole.isEmpty()) return listOf(framed(b)); if (whole.size == 1) for (p in all) if (p.n > 20 && p !in big) { val q = whole[0]; q.of += p.of; q.l = minOf(q.l, p.l); q.t = minOf(q.t, p.t); q.r = max(q.r, p.r); q.d = max(q.d, p.d) }
        if (whole.size > 1) for (p in all) if (p.n > 6 && p !in big) whole.find { within(p, it) }?.let { it.of += p.of }
        val high = whole.maxOf { it.d - it.t }
        return whole.sortedWith(compareBy({ it.t / (high * 2 / 3 + 1) }, { it.l })).take(60).map { p -> val W = p.r - p.l + 1; val H = p.d - p.t + 1; val mine = p.of.toHashSet(); Bitmap.createBitmap(IntArray(W * H) { i -> val j = (p.t + i / W) * w + p.l + i % W; if (mark[j] in mine) px[j] else 0 }, W, H, Bitmap.Config.ARGB_8888) }
    }
    private inline fun beside(i: Int, w: Int, h: Int, f: (Int) -> Unit) { val x = i % w; if (x > 0) f(i - 1); if (x < w - 1) f(i + 1); if (i >= w) f(i - w); if (i < w * (h - 1)) f(i + w) }

    /**
     * Clears background that is closed in, such as between an arm and the body. White of an eye or a badge looks the same, so it only counts
     * when it lies right behind the outline, stands out from all that is round it, and has nothing in the middle.
     */
    private fun gaps(px: IntArray, out: BooleanArray, line: IntArray, w: Int, h: Int, back: Int, most: Int) {
        fun far(a: Int) = max(abs(Color.red(a) - Color.red(back)), max(abs(Color.green(a) - Color.green(back)), abs(Color.blue(a) - Color.blue(back))))
        val seen = BooleanArray(w * h); val least = max(40, w * h / 9000); val reach = max(w, h) / 32; val found = mutableListOf<IntArray>()
        for (s in px.indices) if (!out[s] && !seen[s] && far(px[s]) <= most) {
            var end = 0; var at = 0; line[end++] = s; seen[s] = true; var l = w; var t = h; var r = 0; var d = 0
            while (at < end) { val i = line[at++]; val x = i % w; val y = i / w; if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > d) d = y; beside(i, w, h) { j -> if (!out[j] && !seen[j] && far(px[j]) <= most) { seen[j] = true; line[end++] = j } } }
            if (end < least) continue
            val mine = line.copyOf(end); val own = mine.toHashSet(); var ring = 0; var other = 0; var near = false
            for (i in mine) { val x = i % w; val y = i / w; for ((dx, dy) in WAYS) { val a = x + dx * 3; val c = y + dy * 3; if (a !in 0 until w || c !in 0 until h || c * w + a in own) continue; ring++; if (far(px[c * w + a]) > 60) other++
                if (!near) for (n in 3..reach) { val e = x + dx * n; val g = y + dy * n; if (e in 0 until w && g in 0 until h && out[g * w + e]) { near = true; break } } } }
            if (!near || other < ring * .5f) continue
            // anything in the middle, like a pupil? Walk round it from the frame of its own box and see what is not reached
            val W = r - l + 3; val H = d - t + 3; val free = BooleanArray(W * H); val q = IntArray(W * H); var z = 0; var k = 0; free[0] = true; q[z++] = 0
            while (k < z) beside(q[k++], W, H) { j -> if (!free[j] && (t - 1 + j / W) * w + l - 1 + j % W !in own) { free[j] = true; q[z++] = j } }
            if (W * H - z - end > end / 12) continue
            found += mine
        }
        for (m in found) for (i in m) { out[i] = true; val x = i % w; val y = i / w; for (dy in -1..1) for (dx in -1..1) { val a = x + dx; val c = y + dy; if (a in 0 until w && c in 0 until h && far(px[c * w + a]) < 90) out[c * w + a] = true } }
    }
    /** Clears crumbs of background that stayed in narrow corners of the outline: small, nearly of its colour, open to the outside and beside something quite different. */
    private fun crumbs(px: IntArray, out: BooleanArray, line: IntArray, w: Int, h: Int, back: Int) {
        fun far(a: Int) = max(abs(Color.red(a) - Color.red(back)), max(abs(Color.green(a) - Color.green(back)), abs(Color.blue(a) - Color.blue(back))))
        val seen = BooleanArray(w * h); val most = max(60, w * h / 9000)
        for (s in px.indices) if (!out[s] && !seen[s] && far(px[s]) < 60) {
            var end = 0; var at = 0; line[end++] = s; seen[s] = true; var open = false
            while (at < end) beside(line[at++], w, h) { j -> if (out[j]) open = true else if (!seen[j] && far(px[j]) < 60) { seen[j] = true; line[end++] = j } }
            if (!open || end > most) continue
            var ring = 0; var other = 0; for (k in 0 until end) { val x = line[k] % w; val y = line[k] / w; for ((dx, dy) in WAYS) { val a = x + dx * 2; val c = y + dy * 2; if (a in 0 until w && c in 0 until h) { val j = c * w + a; if (!out[j] && far(px[j]) >= 60) { ring++; if (far(px[j]) > 95) other++ } } } }
            if (ring == 0 || other > ring * .5f) for (k in 0 until end) out[line[k]] = true
        }
    }
    private val WAYS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    /** Makes a small picture larger with an even outline, so that no steps show at its edges. */
    private fun smooth(b: Bitmap): Bitmap {
        val k = (560f / max(b.width, b.height)).coerceAtMost(3f); if (k < 1.3f) return b
        // room all round, so that the outline can fade there too
        val room = Bitmap.createBitmap(b.width + 4, b.height + 4, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).drawBitmap(b, 2f, 2f, null) }; var o = room; val W = (room.width * k).toInt(); val H = (room.height * k).toInt()
        o = Bitmap.createScaledBitmap(o, (room.width * kotlin.math.sqrt(k)).toInt(), (room.height * kotlin.math.sqrt(k)).toInt(), true); o = Bitmap.createScaledBitmap(o, W, H, true); val px = IntArray(W * H); o.getPixels(px, 0, W, 0, 0, W, H)
        // the outline, evened out over its neighbours and drawn tight again
        val a = FloatArray(W * H) { Color.alpha(px[it]) / 255f }; val c = FloatArray(W * H); val n = 2
        for (y in 0 until H) for (x in 0 until W) { var s = 0f; for (d in -n..n) s += a[y * W + (x + d).coerceIn(0, W - 1)]; c[y * W + x] = s / (2 * n + 1) }
        for (y in 0 until H) for (x in 0 until W) { val i = y * W + x; var s = 0f; for (d in -n..n) s += c[(y + d).coerceIn(0, H - 1) * W + x]; val e = ((s / (2 * n + 1) - .42f) / .4f).coerceIn(0f, 1f); px[i] = (px[i] and 0xFFFFFF) or ((minOf(e * e * (3 - 2 * e), (a[i] * 1.6f).coerceAtMost(1f)) * 255).toInt() shl 24) }
        var l = W; var t = H; var r = -1; var d = -1; for (i in px.indices) if (px[i] ushr 24 > 24) { val x = i % W; val y = i / W; if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > d) d = y }
        return if (r <= l || d <= t) b else Bitmap.createBitmap(Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888), l, t, r - l + 1, d - t + 1)
    }

    /** Takes the background out of the edges, where both were mixed: the colour comes from just inside, and as much shows through as there was background. */
    private fun clean(px: IntArray, out: BooleanArray, w: Int, h: Int, back: Int) {
        val deep = IntArray(w * h) { if (out[it]) 0 else 9 }; for (r in 1..4) for (i in deep.indices) if (deep[i] == 9) { var near = false; beside(i, w, h) { if (deep[it] == r - 1) near = true }; if (near) deep[i] = r }
        val old = px.copyOf(); fun dot(r: Int, g: Int, b: Int, k: Int) = r * (Color.red(k) - Color.red(back)) + g * (Color.green(k) - Color.green(back)) + b * (Color.blue(k) - Color.blue(back))
        for (i in px.indices) if (out[i]) px[i] = 0 else if (deep[i] <= 3) {
            val x = i % w; val y = i / w; var best = -1; var how = 99; for (dy in -5..5) for (dx in -5..5) { val a = x + dx; val c = y + dy; if (a in 0 until w && c in 0 until h) { val j = c * w + a; val m = dx * dx + dy * dy; if (deep[j] > 3 && m < how) { how = m; best = j } } }
            if (best < 0) { if (deep[i] == 1) px[i] = (old[i] and 0xFFFFFF) or (150 shl 24); continue }
            val k = old[best]; val full = dot(Color.red(k) - Color.red(back), Color.green(k) - Color.green(back), Color.blue(k) - Color.blue(back), k); val now = dot(Color.red(old[i]) - Color.red(back), Color.green(old[i]) - Color.green(back), Color.blue(old[i]) - Color.blue(back), k)
            // a figure of nearly the colour of the background: nothing to tell them apart by, so only the outline is softened
            if (full < 3600) { if (deep[i] == 1) px[i] = (old[i] and 0xFFFFFF) or (140 shl 24); continue }
            val a = (now.toFloat() / full).coerceIn(0f, 1f); if (a < .97f) px[i] = (k and 0xFFFFFF) or ((a * 255).toInt() shl 24)
        }
    }
    private fun framed(b: Bitmap): Bitmap { val e = (max(b.width, b.height) * .055f).toInt().coerceAtLeast(3); val o = Bitmap.createBitmap(b.width + e * 2, b.height + e * 2, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(o); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF2A241F.toInt(); c.drawRoundRect(0f, 0f, o.width.toFloat(), o.height.toFloat(), e * .3f, e * .3f, p); p.color = 0xFFF6F1E6.toInt(); c.drawRect(e * .4f, e * .4f, o.width - e * .4f, o.height - e * .4f, p); c.drawBitmap(b, e.toFloat(), e.toFloat(), null); return o }
}
