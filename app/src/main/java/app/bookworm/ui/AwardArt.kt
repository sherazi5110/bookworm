package app.bookworm.ui

import android.graphics.*

import kotlin.math.*

/**
 * The 1,000 awards, drawn by code at whatever size is asked for, so they are sharp on every screen. There are three families
 * of glass: T frosted tiles on a 3 by 4 grid, P glowing pillars, O discs with a frosted ring. Sizes are in units of a
 * drawing 129.6 wide and 151.2 high.
 */
class AwardArt(private val face: Typeface) {
    companion object {
        const val FAMILY = "TOPPTPTOTPTPOOTTPTTT"; const val INK = 0xFF17122B.toInt(); const val LEFT = 12.64f; const val TOP = 8.52f; const val WIDE = 129.6f
        fun l(s: String) = s.split(' '); fun ls(s: String) = s.split('|').map(::l)
        val FOOT = ls("#ffffff #cfd3e2|#8edcff #2a9be6|#ffb0cf #f0407f|#ffd65a #ff8a00|#ff5a4a #a80012")
        val TILE = ls("#ff9fc0 #ff1747 #b8000f #3d0006|#f3a8ff #8f6fe0 #124a9c #ff3f7d|#ffc21a #ff5a00 #a31200 #57c6ff|#5cc8ff #ffb000 #43366f #ff2a10|#ff8ec7 #5cb8ff #cc0052 #3b1d54|#ff2e86 #4f8ff0 #4b3672 #ffb3d0|#ffd21f #3ec6b8 #0b5f78 #ff6a00|#9fe6d4 #ff6a5e #b3154b #2b3fd6|#ffb46b #c47be0 #2a3bd0 #ff4a1f|#ffe15a #ff8a00 #963200 #e0004d")
        val PILLAR = ls("#f4f28c #ffc36b #ff7a1a|#ffdcec #d9c8ff #a194ff|#c4e4ff #b0b8f0 #7a66cc|#e6f08a #bfe5c4 #86d0f0|#ffdde2 #ffb48e #ff5a00|#e4eeff #e8e88a #c9d62a|#f0f291 #ffc6b0 #ff6f8f|#b8efee #f0e6ca #ffc24a|#ffd8ea #ff9ac2 #ff3b82|#d8e6ff #9cc2ff #4f7dff")
        val ORB = ls("#8fd2f2 #bdb4e0 #ee86c0 #ff9a2e #ff4a1f #c9c2e4|#ffd36b #ffa27a #ff7f9c #ff5a3c #ff2e6d #ffd9c2|#a8f0dc #9ed4f4 #a9b2f5 #5cc8ff #3f6bff #d5e6ff|#ffc4dd #e2b0f5 #a9b6ff #c47be0 #7a4be0 #f2d5f5|#f2f08a #bfe6b8 #7fd6d8 #ffc21a #1fb5a8 #e2f2d2|#ffd9a8 #ffb0b8 #d6a5ee #ff6a5e #c2188f #ffe0e6")
        val COLS = mapOf(2 to "24 46 8", 3 to "56 30 50|18 40 12", 5 to "60 26 66|40 30 38|12 42 10", 9 to "14 32 56|40 42 12", 11 to "16 62 40", 16 to "66 20 30|10 20 46|28 42 10").mapValues { ls(it.value).map { r -> r.map(String::toFloat) } }
        val RING = mapOf(1 to (90 to 270), 7 to (0 to 180), 12 to (180 to 360), 13 to (20 to 290))
    }

    /** Always the same numbers for the same award, so that every award keeps its own look for ever. */
    class Dice(n: Int) { private var z = (n * 7919L + 101) % 2147483647; fun roll(): Double { z = z * 16807 % 2147483647; return z / 2147483647.0 } }

    private fun tint(hex: String, turn: Double, up: Int = 0): Int {
        val c = Color.parseColor(hex); val r = Color.red(c) / 255.0; val g = Color.green(c) / 255.0; val b = Color.blue(c) / 255.0; val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn; val l = (mx + mn) / 2; val s = if (d == 0.0) 0.0 else d / (1 - abs(2 * l - 1))
        val h = (((if (d == 0.0) 0.0 else if (mx == r) ((g - b) / d) % 6 else if (mx == g) (b - r) / d + 2 else (r - g) / d + 4) * 60 + turn + 360) % 360); val li = min(97.0, l * 100 + up) / 100
        val a = s * min(li, 1 - li); fun f(n: Int): Int { val k = (n + h / 30) % 12; return ((li - a * max(-1.0, minOf(k - 3, 9 - k, 1.0))) * 255).roundToInt().coerceIn(0, 255) }
        return Color.rgb(f(0), f(8), f(4))
    }

    /** The outline of a set of grid cells with every corner rounded by half a cell, inner corners too. */
    fun outline(cells: Collection<Int>, y0: Float, cell: Float = 28f, x0: Float = 8f): Path {
        class Edge(val a: Pair<Int, Int>, val b: Pair<Int, Int>, val d: Int)
        val from = LinkedHashMap<Pair<Int, Int>, ArrayList<Edge>>(); fun has(x: Int, y: Int) = x in 0..2 && y in 0..3 && y * 3 + x in cells
        fun put(ax: Int, ay: Int, bx: Int, by: Int, d: Int) { from.getOrPut(ax to ay) { ArrayList() } += Edge(ax to ay, bx to by, d) }
        for (c in cells.distinct()) { val x = c % 3; val y = c / 3; if (!has(x, y - 1)) put(x, y, x + 1, y, 0); if (!has(x + 1, y)) put(x + 1, y, x + 1, y + 1, 1); if (!has(x, y + 1)) put(x + 1, y + 1, x, y + 1, 2); if (!has(x - 1, y)) put(x, y + 1, x, y, 3) }
        val path = Path(); val v = arrayOf(1 to 0, 0 to 1, -1 to 0, 0 to -1); val r = cell / 2
        for (k in from.keys.toList()) while (from.getValue(k).isNotEmpty()) {
            var e = from.getValue(k).removeAt(from.getValue(k).size - 1); val first = e; val run = arrayListOf(e)
            while (e.b != first.a) { val next = from.getValue(e.b); val i = next.indexOfFirst { it.d == (e.d + 1) % 4 }.coerceAtLeast(0); e = next.removeAt(i); run += e }
            run.forEachIndexed { i, n ->
                val m = run[(i + 1) % run.size]; val px = x0 + n.b.first * cell; val py = y0 + n.b.second * cell; val (a, b) = v[n.d]; val (c, d) = v[m.d]
                if (i == 0) path.moveTo(x0 + n.a.first * cell + a * r, y0 + n.a.second * cell + b * r)
                if (n.d != m.d) { path.lineTo(px - a * r, py - b * r); val k4 = r * .5523f; path.cubicTo(px - a * r + a * k4, py - b * r + b * k4, px + c * r - c * k4, py + d * r - d * k4, px + c * r, py + d * r) }
            }
            path.close()
        }
        return path
    }

    fun draw(n: Int, big: String, small: String, width: Int): Bitmap {
        val u = width / WIDE; val height = (151.2f * u).roundToInt(); val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); val c = Canvas(out); val g = Pen(c, u, width, height)
        c.scale(u, u); c.translate(LEFT, TOP)
        val set = n / 50 % 20; val k = n % 50; val foot = FOOT[k / 10].map(Color::parseColor); val z = Dice(n); z.roll(); z.roll(); val turn = z.roll() * 16 - 8
        when (FAMILY[set]) { 'P' -> pillars(g, set, k, z, turn, foot, big, small); 'O' -> disc(g, set, k, z, turn, foot, big, small); else -> tiles(g, set, k, z, turn, foot, big, small) }
        return out
    }

    private fun stand(g: Pen, glow: Int, foot: List<Int>) {
        g.oval(50f, 127f, 40f, 4f, 0xFF180838.toInt(), .45f, 1.8f); g.oval(66f, 130f, 38f, 4.5f, glow, .85f, 1.8f); g.oval(74f, 130f, 15f, 1.8f, Color.WHITE, .6f, 1.8f); g.oval(50f, 129f, 46f, 3.5f, foot[1], .4f, 4.5f)
        val bar = Path().apply { addRoundRect(13f, 121.5f, 87f, 129.5f, 4f, 4f, Path.Direction.CW) }; g.fill(bar, LinearGradient(13f, 0f, 87f, 0f, foot[0], foot[1], Shader.TileMode.CLAMP))
        g.line(Path().apply { addRoundRect(13.5f, 122f, 86.5f, 129f, 3.5f, 3.5f, Path.Direction.CW) }, Color.WHITE, .85f, .7f); g.line(Path().apply { moveTo(18f, 124f); lineTo(60f, 124f) }, Color.WHITE, .8f, 1f)
    }

    private fun words(g: Pen, big: String, small: String, x: Float, y1: Float, y2: Float, s1: Float, s2: Float, align: Paint.Align, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; this.color = color; textAlign = align; isLinearText = true }
        p.textSize = s1; p.letterSpacing = -.5f / s1; g.c.drawText(big, x, y1, p); p.textSize = s2; p.letterSpacing = 0f; g.c.drawText(small, x, y2, p)
    }
    private fun fit(t: String, most: Float, room: Float, k: Float) = min(most, room / (max(1, t.length) * k))

    /** What the browser does to four shuffled things; kept so that the tiles fall as they did in the design. */
    fun shuffled(a: MutableList<Int>, z: Dice): List<Int> {
        fun cmp() = z.roll() - .5
        var run = 2
        val down = cmp() < 0
        while (run < a.size) { val o = cmp(); if (down && o >= 0 || !down && o < 0) break; run++ }
        if (down) a.subList(0, run).reverse()
        for (start in run until a.size) { val pivot = a[start]; var l = 0; var r = start; while (l < r) { val mid = l + (r - l) / 2; if (cmp() < 0) r = mid else l = mid + 1 }; a.removeAt(start); a.add(l, pivot) }
        return a
    }

    private fun tiles(g: Pen, set: Int, k: Int, z: Dice, turn: Double, foot: List<Int>, big: String, small: String) {
        fun near(q: Int): List<Int> { val x = q % 3; val y = q / 3; return listOfNotNull(if (x > 0) q - 1 else null, if (x < 2) q + 1 else null, if (y > 0) q - 3 else null, if (y < 3) q + 3 else null) }
        fun grow(start: Int, size: Int): List<Int> { val l = arrayListOf(start); while (l.size < size) { val next = l.flatMap(::near).filter { it !in l }; l += next[(z.roll() * next.size).toInt()] }; return l }
        val row = listOf(1, 0, 2, 1)[(set + k / 3) % 4]; val left = z.roll() < .5; val front = arrayListOf(row * 3, row * 3 + 1, row * 3 + 2, row * 3 + 3 + if (left) 0 else 2, row * 3 + 4)
        val extra = front.flatMap(::near).distinct().filter { it !in front }; if (z.roll() < .75) front += extra[(z.roll() * extra.size).toInt()]
        val free = (0..11).filter { it !in front }; val corners = shuffled(mutableListOf(0, 2, 9, 11), z); val back = grow(corners[0], 6 + (z.roll() * 3).toInt()); val mid = grow(corners[1], 4 + (z.roll() * 3).toInt())
        val dots = free.filter { it in back || it in mid || near(it).any { v -> v in front } }; val dot = dots.getOrNull((z.roll() * dots.size).toInt()) ?: free[0]
        val hex = TILE[(set * 3 + k * 7) % TILE.size]; val y = 8 + 28f * (3 - (back + mid + front + dot).maxOf { it / 3 }); val ga = if (z.roll() < .5) 0f else 1f
        val p = hex.map { tint(it, turn) }; val lite = hex.mapIndexed { i, h -> tint(h, turn, if (i == 2) 8 else 14) }; val rim = hex.map { tint(it, turn, 26) }
        val shapes = listOf(back, mid, front, listOf(dot)).map { outline(it, y) }; val (B, M, F, D) = shapes
        val paint = shapes.mapIndexed { i, s -> val b = RectF(); s.computeBounds(b, true); LinearGradient(b.left + ga * b.width(), b.top, b.left + .6f * b.width(), b.bottom, intArrayOf(lite[i], p[i], p[i]), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP) }
        fun rim(s: Path, i: Int) { g.line(s, rim[i], .75f, 5f, 1.8f); g.line(s, rim[i], 1f, 1.3f); g.c.save(); g.c.translate(.9f, .9f); g.line(s, Color.WHITE, .8f, 1.1f); g.c.restore() }
        stand(g, p[1], foot)
        g.c.save(); g.c.translate(5f, 7f); listOf(B, M, F).forEachIndexed { i, s -> g.fill(s, p[i], .55f, 4.5f) }; g.c.restore()
        g.pane { g.fill(B, paint[0], .86f) }; g.within(B) { g.fill(M, p[1], .5f, 4.5f); rim(B, 0) }
        g.pane { g.within(M) { g.fill(M, paint[1], .9f); g.fill(B, paint[0], .62f); g.line(B, Color.WHITE, .85f, 1.6f); rim(M, 1) } }
        g.pane { g.fill(D, paint[3], 1f) }; g.within(D) { rim(D, 3) }
        g.pane { g.within(F) { g.fill(F, paint[2], .93f); g.fill(B, paint[0], .3f); g.fill(M, paint[1], .42f); g.line(B, Color.WHITE, .5f, 1.5f); g.line(M, Color.WHITE, .6f, 1.5f); rim(F, 2) } }
        val s1 = fit(big, 27f, 66f, .58f); words(g, big, small, if (left) 17f else 83f, y + row * 28 + 14 + s1 * .37f, y + row * 28 + 36.5f, s1, fit(small, 11.5f, 44f, .54f), if (left) Paint.Align.LEFT else Paint.Align.RIGHT, Color.WHITE)
    }

    private fun pillars(g: Pen, set: Int, k: Int, z: Dice, turn: Double, foot: List<Int>, big: String, small: String) {
        val list = COLS.getValue(set); val main = list.size - 1; class Col(val p: List<Int>, val stop: Float, val front: Path, val side: Path, val roof: Path, val edge: Path, val top: Float)
        val cols = list.mapIndexed { i, (x, w, top) ->
            val p = PILLAR[(set * 3 + k * 7 + (main - i) * 4) % 10].map { tint(it, turn) }; val t = top + (if (i == main) z.roll() * 8 else z.roll() * 22 - 11).toFloat(); val d = min(15f, w * .34f); val e = d * .42f
            val cut = if (set != 11 && (set == 3 || set == 16) && i == main) (10 * z.roll()).toFloat() else 0f; val stop = (38 + z.roll() * 30).toFloat() / 100
            fun poly(vararg a: Float) = Path().apply { moveTo(a[0], a[1]); for (q in 2 until a.size step 2) lineTo(a[q], a[q + 1]); close() }
            Col(p, stop, poly(x, t + e + cut, x + w, t + e, x + w, 122f, x, 122f), poly(x + w, t + e, x + w + d, t, x + w + d, 122 - e, x + w, 122f), poly(x, t + e + cut, x + d, t + cut, x + w + d, t, x + w, t + e), Path().apply { moveTo(x + w, t + e); lineTo(x + w, 122f) }, t + e + cut)
        }
        stand(g, cols[main].p[2], foot)
        val ribs = LinearGradient(0f, 0f, 7f, 0f, intArrayOf(0x8CFFFFFF.toInt(), 0x14FFFFFF, 0x332A0A60, 0x66FFFFFF), floatArrayOf(0f, .2f, .78f, 1f), Shader.TileMode.REPEAT)
        cols.forEach { q ->
            fun shade(s: Path): Shader { val b = RectF(); s.computeBounds(b, true); return LinearGradient(b.left, b.top, b.left + .12f * b.width(), b.bottom, intArrayOf(q.p[0], q.p[1], q.p[2]), floatArrayOf(0f, q.stop, 1f), Shader.TileMode.CLAMP) }
            val b = RectF(); q.front.computeBounds(b, true); g.c.save(); g.c.translate(3f, 4f); g.fill(q.front, q.p[1], .6f, 4.5f); g.c.restore()
            g.pane { g.fill(q.side, shade(q.side), .9f); g.fill(q.side, 0xFF2A1040.toInt(), .14f); g.fill(q.front, shade(q.front), .88f); g.fill(q.front, RadialGradient(b.left + b.width() * .3f, b.top + b.height() * .3f, b.height() * .8f, 0x6BFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)); g.fill(q.roof, q.p[0], 1f); g.fill(q.roof, Color.WHITE, .55f) }
            g.fill(q.front, ribs); g.line(q.front, Color.WHITE, .75f, .7f); g.line(q.edge, Color.WHITE, .9f, 1.3f)
        }
        val (x, w) = list[main]; val s1 = fit(big, if (set == 11) 24f else 19f, w - 9, .6f); val s2 = fit(small, 9.5f, w - 9, .55f); val y1 = cols[main].top + 7 + s1 * .8f; words(g, big, small, x + 5, y1, y1 + s2 * 1.25f, s1, s2, Paint.Align.LEFT, INK)
    }

    private fun disc(g: Pen, set: Int, k: Int, z: Dice, turn: Double, foot: List<Int>, big: String, small: String) {
        val p = ORB[(set * 3 + k * 7) % ORB.size].map { tint(it, turn) }; val (a, b) = RING.getValue(set); val go = (z.roll() * 40 - 20).toFloat(); val q = (24 + z.roll() * 4).toFloat(); val cy = 74f
        val dx = 50 + (z.roll() * 8 - 4).toFloat(); val dy = cy + (z.roll() * 5 - 2).toFloat(); val stop = (34 + z.roll() * 30).toFloat() / 100; val rad = (36 + z.roll() * 5).toFloat()
        val disc = Path().apply { addCircle(dx, dy, rad, Path.Direction.CW) }; val sweep = (b - a).toFloat()
        val ring = Path().apply { arcTo(RectF(5f, cy - 45, 95f, cy + 45), a + go, sweep, true); arcTo(RectF(50 - q, cy - q, 50 + q, cy + q), a + go + sweep, -sweep, false); close() }
        val face = LinearGradient(0f, dy - rad, 0f, dy + rad, intArrayOf(p[0], p[1], p[2]), floatArrayOf(0f, stop, 1f), Shader.TileMode.CLAMP); val rb = RectF(); ring.computeBounds(rb, true)
        stand(g, p[4], foot); g.oval(57f, dy, rad, rad, p[4], .85f, 4.5f); g.pane { g.fill(disc, face, .92f) }; g.within(disc) { g.line(disc, p[3], 1f, 9f, 1.8f); g.line(disc, Color.WHITE, .8f, 1f) }
        g.c.save(); g.c.translate(2f, 4f); g.fill(ring, p[4], .35f, 1.8f); g.c.restore()
        g.pane { g.within(ring) { g.fill(ring, LinearGradient(rb.left, rb.top, rb.left + rb.width() * .3f, rb.bottom, p[5], p[4], Shader.TileMode.CLAMP), .72f); g.fill(disc, face, .62f); g.line(disc, Color.WHITE, .9f, 1.8f) } }; g.line(ring, Color.WHITE, .9f, 1f)
        val s1 = fit(big, 23f, 42f, .58f); val s2 = fit(small, 10f, 40f, .54f); val y1 = cy + s1 * .22f; words(g, big, small, 50f, y1, y1 + s2 * 1.2f, s1, s2, Paint.Align.CENTER, INK)
    }

    /** Draws in award units, and turns what is drawn inside [pane] into thick, polished glass. */
    private class Pen(var c: Canvas, val u: Float, val w: Int, val h: Int) {
        private fun paint(alpha: Float, blur: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.alpha = (alpha * 255).roundToInt(); if (blur > 0) maskFilter = BlurMaskFilter(((blur * u - .5f) / .57735f / u).coerceAtLeast(.1f), BlurMaskFilter.Blur.NORMAL) }
        fun fill(p: Path, color: Int, alpha: Float, blur: Float = 0f) = c.drawPath(p, paint(alpha, blur).apply { this.color = Color.argb((alpha * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color)) })
        fun fill(p: Path, s: Shader, alpha: Float = 1f) = c.drawPath(p, paint(alpha, 0f).apply { shader = s })
        fun line(p: Path, color: Int, alpha: Float, width: Float, blur: Float = 0f) = c.drawPath(p, paint(alpha, blur).apply { this.color = Color.argb((alpha * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color)); style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND })
        fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int, alpha: Float, blur: Float) = fill(Path().apply { addOval(x - rx, y - ry, x + rx, y + ry, Path.Direction.CW) }, color, alpha, blur)
        inline fun within(p: Path, draw: () -> Unit) { c.save(); c.clipPath(p); draw(); c.restore() }

        /**
         * The pane's own outline, blurred, is its thickness. The slope of that surface bends what is seen through it, a little
         * more for blue than for red, and catches a white lamp at the upper left and a warm one at the lower right.
         */
        fun pane(draw: () -> Unit) {
            val layer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val was = c; c = Canvas(layer); c.setMatrix(was.matrix0(u)); draw(); c = was
            val n = w * h; val px = IntArray(n); layer.getPixels(px, 0, w, 0, 0, w, h); val cut = FloatArray(n); val thick = FloatArray(n); val near = Array(3) { FloatArray(n) }; val wide = FloatArray(n)
            for (i in 0 until n) { val a = (px[i] ushr 24) / 255f; cut[i] = min(1f, a * 1.5f); thick[i] = min(1f, a * 6); wide[i] = a; near[0][i] = Color.red(px[i]) * a; near[1][i] = Color.green(px[i]) * a; near[2][i] = Color.blue(px[i]) * a }
            val soft = blur(thick, 3.2f * u); val spread = blur(wide, 3f * u); val c3 = Array(3) { blur(near[it], 3f * u) }
            // colour continues past the edge of the pane, so bending near the edge never finds nothing
            fun channel(k: Int, x: Float, y: Float): Float {
                val fx = x.coerceIn(0f, w - 1.001f); val fy = y.coerceIn(0f, h - 1.001f); val x0 = fx.toInt(); val y0 = fy.toInt(); val tx = fx - x0; val ty = fy - y0; var v = 0f; var m = 0f
                for (q in 0..3) { val i = (y0 + (q shr 1)) * w + x0 + (q and 1); val t = (if (q and 1 == 0) 1 - tx else tx) * (if (q shr 1 == 0) 1 - ty else ty); val a = (px[i] ushr 24) / 255f; val o = spread[i]; val far = if (o > .002f) c3[k][i] / o else 0f; val own = (px[i] shr (16 - 8 * k)) and 255; v += t * (own * a + far * (1 - a)); m += t }
                return v / m
            }
            val slope = u; val out = IntArray(n); val r45 = .70711f
            val l1 = light(235f, 46f); val l2 = light(50f, 34f)
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x; if (cut[i] <= .004f) continue
                val gx = (soft[y * w + min(w - 1, x + 1)] - soft[y * w + max(0, x - 1)]) / 2 * slope; val gy = (soft[min(h - 1, y + 1) * w + x] - soft[max(0, y - 1) * w + x]) / 2 * slope
                val sx = -gx * 4.67f; val sy = -gy * 4.67f; val len = sqrt(sx * sx + sy * sy + 1); val nx = ((sx + 1) * r45 / len).coerceIn(0f, 1f) * 1.1f - .278f - .5f; val ny = ((sy + 1) * r45 / len).coerceIn(0f, 1f) * 1.1f - .278f - .5f
                fun at(k: Int, s: Float) = channel(k, x - s * u * nx, y - s * u * ny)
                val qx = -gx * 4f; val qy = -gy * 4f; val ql = sqrt(qx * qx + qy * qy + 1); val s1 = min(1f, 1.25f * max(0f, (qx * l1[0] + qy * l1[1] + l1[2]) / ql).pow(26)); val s2 = min(1f, .8f * max(0f, (qx * l2[0] + qy * l2[1] + l2[2]) / ql).pow(16))
                fun mix(v: Float, warm: Float): Int { val a = v + (warm - v) * s2; return (a + (255 - a) * s1).roundToInt().coerceIn(0, 255) }
                out[i] = ((cut[i] * 255).roundToInt() shl 24) or (mix(at(0, 15f), 255f) shl 16) or (mix(at(1, 16.5f), 180f) shl 8) or mix(at(2, 18f), 138f)
            }
            layer.setPixels(out, 0, w, 0, 0, w, h); was.save(); was.scale(1 / u, 1 / u); was.drawBitmap(layer, -LEFT * u, -TOP * u, null); was.restore(); layer.recycle()
        }
        private fun Canvas.matrix0(u: Float) = Matrix().apply { setScale(u, u); preTranslate(LEFT, TOP) }
        /** Half way between the light and the eye. */
        private fun light(azimuth: Float, height: Float): FloatArray { val a = Math.toRadians(azimuth.toDouble()); val e = Math.toRadians(height.toDouble()); val v = floatArrayOf((cos(a) * cos(e)).toFloat(), (sin(a) * cos(e)).toFloat(), (sin(e) + 1).toFloat()); val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); return FloatArray(3) { v[it] / l } }

        /** Three running averages come very close to a true soft blur, and cost the same at any width. */
        private fun blur(a: FloatArray, sigma: Float): FloatArray {
            val r = max(1, ((sqrt(4 * sigma * sigma + 1) - 1) / 2).roundToInt()); var s = a; var d = FloatArray(a.size); val k = 1f / (2 * r + 1)
            repeat(3) {
                for (y in 0 until h) { var t = 0f; val o = y * w; for (x in 0..min(r, w - 1)) t += s[o + x]; for (x in 0 until w) { d[o + x] = t * k; if (x + r + 1 < w) t += s[o + x + r + 1]; if (x - r >= 0) t -= s[o + x - r] } }
                val e = if (s === a) FloatArray(a.size) else s
                for (x in 0 until w) { var t = 0f; for (y in 0..min(r, h - 1)) t += d[y * w + x]; for (y in 0 until h) { e[y * w + x] = t * k; if (y + r + 1 < h) t += d[(y + r + 1) * w + x]; if (y - r >= 0) t -= d[(y - r) * w + x] } }
                s = e
            }
            return s
        }
    }
}
