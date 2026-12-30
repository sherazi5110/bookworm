package app.bookworm.ui

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Everything a binder can press into a cover or a spine. All of it is drawn as shapes, so it is sharp at any size.

private fun shape(f: Path.() -> Unit) = Path().apply(f)
private fun Path.turned(deg: Float, x: Float = 0f, y: Float = 0f, k: Float = 1f) = Path(this).apply { transform(Matrix().apply { setScale(k, k); postRotate(deg); postTranslate(x, y) }) }
/** A line as a shape of its own. */
private fun Path.line(w: Float) = Path().also { Paint().apply { style = Paint.Style.STROKE; strokeWidth = w; strokeJoin = Paint.Join.MITER; strokeCap = Paint.Cap.ROUND; strokeMiter = 6f }.getFillPath(this, it) }
private operator fun Path.plus(o: Path) = Path(this).apply { op(o, Path.Op.UNION) }
private operator fun Path.minus(o: Path) = Path(this).apply { op(o, Path.Op.DIFFERENCE) }
private fun ring(n: Int, start: Float = 0f, f: (Float) -> Path) = (0 until n).fold(Path()) { a, i -> a + f(start + 360f * i / n) }
private fun dot(r: Float, x: Float = 0f, y: Float = 0f) = shape { addCircle(x, y, r, Path.Direction.CW) }
/** A petal from the middle to [l], [w] wide, pointing up. [blunt] ones are round at the end. */
private fun petal(l: Float, w: Float, blunt: Boolean = false) = shape { moveTo(0f, 0f); if (blunt) { cubicTo(-w * .4f, -l * .3f, -w * 1.1f, -l * .95f, 0f, -l); cubicTo(w * 1.1f, -l * .95f, w * .4f, -l * .3f, 0f, 0f) } else { cubicTo(-w * .9f, -l * .35f, -w * .6f, -l * .75f, 0f, -l); cubicTo(w * .6f, -l * .75f, w * .9f, -l * .35f, 0f, 0f) } }
private fun many(n: Int, r: Float, start: Float = 0f) = shape { for (i in 0 until n) { val a = (start - 90 + 360f * i / n) * PI / 180; val x = (cos(a) * r).toFloat(); val y = (sin(a) * r).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
private fun star8(r: Float) = many(4, r) + many(4, r, 45f)
private fun star6(r: Float) = many(3, r) + many(3, r, 60f)
private fun mirrored(p: Path) = p + Path(p).apply { transform(Matrix().apply { setScale(-1f, 1f) }) }

private fun rose() = ring(6) { petal(47f, 26f, true).turned(it) } - ring(6) { petal(47f, 26f, true).turned(it).line(2.2f) } + dot(31f).minus(dot(29f).line(2.4f)) - ring(5, 20f) { petal(28f, 17f, true).turned(it).line(2.4f) } - dot(8f).line(2.4f)
private fun daisy() = ring(12) { petal(47f, 10f, true).turned(it) } - dot(15f) + dot(11f) - dot(4f)
private fun tulip() = mirrored(shape { moveTo(0f, -46f); cubicTo(12f, -34f, 13f, -16f, 0f, -4f); close() } + shape { moveTo(20f, -42f); cubicTo(30f, -22f, 22f, -2f, 2f, 0f); cubicTo(12f, -10f, 16f, -24f, 13f, -32f); close() } + petal(44f, 11f).turned(38f, 2f, 40f)) + shape { addRect(-1.6f, -2f, 1.6f, 48f, Path.Direction.CW) }
private fun lotus() = mirrored(listOf(74f to 40f, 50f to 48f, 25f to 54f).fold(Path()) { a, (t, l) -> a - petal(l, 13f).turned(t, 0f, 22f).line(4f) + petal(l, 13f).turned(t, 0f, 22f) }) - petal(60f, 14f).turned(0f, 0f, 22f).line(4f) + petal(60f, 14f).turned(0f, 0f, 22f) + mirrored(shape { moveTo(0f, 34f); quadTo(18f, 40f, 34f, 28f) }.line(3f)) + dot(4f, 0f, 42f)
private fun lily() = mirrored(shape { moveTo(0f, -48f); cubicTo(17f, -30f, 15f, -14f, 6f, 6f); lineTo(0f, 6f); close() } + shape { moveTo(9f, 6f); cubicTo(12f, -14f, 26f, -28f, 38f, -18f); cubicTo(47f, -9f, 40f, 6f, 30f, 3f); cubicTo(36f, -4f, 30f, -12f, 25f, -7f); cubicTo(19f, -2f, 17f, 2f, 16f, 6f); close() } + shape { addRect(0f, 9f, 21f, 15f, Path.Direction.CW) } + shape { moveTo(0f, 18f); lineTo(6f, 18f); cubicTo(8f, 28f, 16f, 30f, 22f, 26f); cubicTo(20f, 38f, 8f, 38f, 0f, 48f); close() })
private fun medallion() = ring(16) { petal(48f, 9f).turned(it) } - dot(31f) + dot(28f).minus(dot(25.5f)) + star8(23f).minus(star8(17.5f)) + daisy().turned(0f, k = .28f)
private fun eight() = star8(48f).minus(star8(41f)) + star8(35f).minus(star8(31f)) + ring(8) { petal(23f, 6.5f).turned(it) } + dot(4f)
private fun six() = star6(48f).minus(star6(39f)) + many(6, 21f).minus(many(6, 17f)) + ring(6) { petal(14f, 4.5f).turned(it) } + ring(6, 30f) { dot(3f, 0f, 0f).turned(0f, (sin(it * PI / 180) * 41).toFloat(), (-cos(it * PI / 180) * 41).toFloat()) }
private fun arch(w: Float, h: Float) = shape { moveTo(-w, 46f); lineTo(-w, -h * .2f); cubicTo(-w, -h * .62f, -w * .35f, -h * .72f, 0f, -h); cubicTo(w * .35f, -h * .72f, w, -h * .62f, w, -h * .2f); lineTo(w, 46f); close() }
private fun mihrab() = arch(34f, 48f).minus(arch(29f, 41f)) + arch(25f, 34f).minus(arch(23f, 31f)) + lotus().turned(0f, 0f, 12f, .38f) + shape { addRect(-38f, 45f, 38f, 49f, Path.Direction.CW) }
private fun quatrefoil() = ring(4) { dot(22f, 0f, 0f).turned(0f, (sin(it * PI / 180) * 24).toFloat(), (cos(it * PI / 180) * 24).toFloat()) }.let { q -> q.minus(ring(4) { dot(17f, 0f, 0f).turned(0f, (sin(it * PI / 180) * 24).toFloat(), (cos(it * PI / 180) * 24).toFloat()) } + dot(16f)) } + many(4, 14f) - many(4, 7f)
private fun knot() = ring(4, 45f) { a -> shape { moveTo(0f, 0f); cubicTo(-30f, -18f, -20f, -50f, 0f, -48f); cubicTo(20f, -50f, 30f, -18f, 0f, 0f) }.line(5f).turned(a) } + dot(27f).line(4.4f)

// ---- helpers for the designs below ----
private fun star(n: Int, r: Float, q: Float, start: Float = 0f) = shape { for (i in 0 until 2 * n) { val a = (start - 90 + 180f * i / n) * PI / 180; val l = if (i % 2 == 0) r else q; val x = (cos(a) * l).toFloat(); val y = (sin(a) * l).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
private fun poly(vararg p: Float) = shape { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }
private fun track(vararg p: Float) = shape { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }
private fun box(l: Float, t: Float, r: Float, b: Float) = shape { addRect(l, t, r, b, Path.Direction.CW) }
/** Petals that lie over one another, each with a thin gap round it, from the outside in. */
private fun layered(p: List<Path>, gap: Float = 3f) = p.fold(Path()) { a, x -> a - x.line(gap) + x }
private fun fan(l: Float, w: Float, to: Int, step: Int, y: Float, blunt: Boolean = true, gap: Float = 3f): Path { val t = (to downTo step step step).toList(); return layered(t.flatMap { listOf(petal(l, w, blunt).turned(it.toFloat(), 0f, y), petal(l, w, blunt).turned(-it.toFloat(), 0f, y)) } + petal(l, w, blunt).turned(0f, 0f, y), gap) }
private fun place(a: Float, r: Float) = (cos((a - 90) * PI / 180) * r).toFloat() to (sin((a - 90) * PI / 180) * r).toFloat()
private fun around(n: Int, r: Float, p: Path, start: Float = 0f, spin: Boolean = true) = (0 until n).fold(Path()) { a, i -> val g = start + 360f * i / n; val (x, y) = place(g, r); a + p.turned(if (spin) g else 0f, x, y) }

// ---- Arabic ----
private fun twelve() = star(12, 48f, 34f).minus(star(12, 43f, 30.5f)) + star(12, 28f, 18f).minus(star(12, 22.5f, 14.5f)) + star(12, 11f, 6f)
private fun crescent() = dot(44f, -4f) - dot(36f, 8f, -2f) + star(5, 16f, 6.4f, 18f).turned(0f, 24f, -2f)
private fun lantern() = dot(6f, 0f, -43f).minus(dot(3f, 0f, -43f)) + mirrored(shape { moveTo(0f, -38f); cubicTo(12f, -36f, 20f, -30f, 22f, -21f); lineTo(0f, -21f); close() }) + poly(-25f, -18f, 25f, -18f, 29f, 6f, 20f, 27f, -20f, 27f, -29f, 6f).let { it - it.turned(0f, 0f, .8f, .86f) } + star8(15f).minus(star8(9.5f)).turned(0f, 0f, 4f) + poly(-16f, 30f, 16f, 30f, 23f, 37f, -23f, 37f) + petal(10f, 5f).turned(180f, 0f, 38f)
private fun horseshoe() = box(-41f, -48f, 41f, 48f).minus(box(-37.5f, -44.5f, 37.5f, 44.5f)) + (dot(30f, 0f, -11f) + box(-25f, 4f, 25f, 46f)).let { o -> o - (dot(24.5f, 0f, -11f) + box(-19.5f, 4f, 19.5f, 47f)) } + star8(15f).minus(star8(10.5f)).turned(0f, 0f, -11f) + dot(4f, 0f, -11f) + mirrored(petal(15f, 5f).turned(45f, 26f, -31f)) + petal(26f, 6f).turned(0f, 0f, 40f)
private fun dome() = mirrored(shape { moveTo(0f, -40f); cubicTo(3f, -31f, 27f, -26f, 27f, -6f); cubicTo(27f, 2f, 24f, 6f, 22f, 10f); lineTo(0f, 10f); close() } + shape { addRect(0f, 12.5f, 27f, 17f, Path.Direction.CW) } + shape { addRect(0f, 19.5f, 25f, 48f, Path.Direction.CW) } + shape { addRect(34f, -14f, 42f, 48f, Path.Direction.CW) } + shape { addRect(32f, -20f, 44f, -16f, Path.Direction.CW) } + petal(16f, 6f, true).turned(0f, 38f, -20f)) - (arch(15f, 46f).turned(0f, 0f, 38f, .34f) + box(-5.1f, 44f, 5.1f, 60f)) - mirrored(arch(12f, 46f).turned(0f, 16f, 36f, .22f)) + dot(4f, 0f, -45f).minus(dot(3.4f, 1.6f, -46f))

// ---- Persian ----
private fun drop() = shape { moveTo(0f, 47f); cubicTo(-32f, 47f, -42f, 14f, -26f, -8f); cubicTo(-13f, -25f, 7f, -26f, 12f, -39f); cubicTo(14f, -46f, 5f, -48f, 1f, -43f); cubicTo(8f, -56f, 32f, -48f, 30f, -26f); cubicTo(29f, -8f, 38f, 4f, 34f, 22f); cubicTo(30f, 40f, 16f, 47f, 0f, 47f); close() }
private fun paisley(): Path { val d = drop(); val inner = d.turned(0f, 1f, 5f, .80f); val core = d.turned(0f, 1.6f, 8.5f, .62f); return d - inner + core - core.turned(0f, .8f, 3.5f, .84f) + daisy().turned(0f, 1f, 22f, .28f) + petal(20f, 5.5f).turned(24f, 4f, 6f) + petal(11f, 4f).turned(-50f, 0f, 7f) }
private fun shamsa(): Path { val o = ring(12) { petal(34f, 10f, true).turned(it) } + dot(26f); val leaf = petal(13f, 6.5f)
    return o - o.turned(0f, k = .90f) + o.turned(0f, k = .82f) - dot(20.5f) + ring(8) { petal(19f, 5.6f).turned(it) } - dot(5.5f) + dot(3.4f) - around(12, 24.2f, dot(1.7f), 15f) + leaf.turned(0f, 0f, -35.5f) + leaf.turned(180f, 0f, 35.5f) + leaf.turned(90f, 35.5f, 0f, .8f) + leaf.turned(-90f, -35.5f, 0f, .8f) + around(4, 37f, dot(2.2f), 45f) }
private fun cypress(): Path { val b = shape { moveTo(9f, -49f); cubicTo(-7f, -36f, -21f, -8f, -21f, 13f); cubicTo(-21f, 31f, -10f, 37f, 0f, 37f); cubicTo(10f, 37f, 21f, 31f, 21f, 13f); cubicTo(21f, -9f, 5f, -24f, 9f, -49f); close() }
    return b - listOf(30f to 13f, 20f to 15f, 10f to 15f, 0f to 13f, -10f to 11f, -20f to 7f).fold(Path()) { a, (y, w) -> a + track(-w, y - w * .8f, 0f, y, w, y - w * .8f).line(2.2f) } + box(-2.6f, 37f, 2.6f, 48f) + mirrored(petal(20f, 5f).turned(68f, 3f, 47f)) }
private fun palmette() = fan(46f, 12f, 100, 25, 12f) - petal(33f, 17f).turned(0f, 0f, 14f) - petal(33f, 17f).turned(0f, 0f, 14f).line(1.5f) + petal(29f, 13f).turned(0f, 0f, 13f) - petal(18f, 7f).turned(0f, 0f, 9f) + petal(11f, 3.6f).turned(0f, 0f, 6f) + mirrored(shape { moveTo(0f, 22f); cubicTo(12f, 18f, 26f, 22f, 34f, 34f); cubicTo(24f, 32f, 12f, 30f, 0f, 34f); close() }) + petal(16f, 5f).turned(180f, 0f, 33f)
private fun carnation() = layered(listOf(-64f, 64f, -33f, 33f, 0f).map { poly(0f, 4f, -11f, -36f, -7.5f, -33f, -5f, -41f, -2f, -35f, 0f, -43f, 2f, -35f, 5f, -41f, 7.5f, -33f, 11f, -36f).turned(it, 0f, 4f) }) + shape { moveTo(-10f, 5f); quadTo(0f, 1f, 10f, 5f); quadTo(7f, 18f, 0f, 22f); quadTo(-7f, 18f, -10f, 5f); close() } + box(-1.7f, 20f, 1.7f, 48f) + mirrored(petal(27f, 5f).turned(52f, 0f, 45f))
private fun pomegranate() = (dot(29f, 0f, 10f) + poly(-9f, -14f, -15f, -42f, -6f, -31f, 0f, -45f, 6f, -31f, 15f, -42f, 9f, -14f)) - petal(42f, 17f).turned(0f, 0f, 32f) + (petal(38f, 14f).turned(0f, 0f, 30f) - listOf(0f to 22f, -5f to 13f, 5f to 13f, 0f to 5f, -3f to -1f, 4f to 0f).fold(Path()) { a, (x, y) -> a + dot(2.5f, x, y) }) + mirrored(petal(30f, 8f).turned(104f, 3f, 42f))

// ---- French ----
private fun bee(): Path { val body = dot(6.5f, 0f, -31f) + dot(10f, 0f, -17f) + petal(50f, 19f, true).turned(180f, 0f, -10f).let { it - listOf(8f, 16f, 24f, 32f).fold(Path()) { a, y -> a + box(-20f, y - 1.3f, 20f, y + 1.3f) } }
    val wing = petal(46f, 14f, true).turned(133f, 5f, -20f); return mirrored(wing - petal(34f, 5f, true).turned(133f, 9f, -16f).line(1.6f)) - body.line(4f) - petal(50f, 19f, true).turned(180f, 0f, -10f) + body + mirrored(shape { moveTo(2f, -36f); cubicTo(5f, -44f, 10f, -47f, 14f, -47f) }.line(2.2f)) }
private fun laurel() = mirrored((0..7).fold(shape { addArc(-36f, -36f, 36f, 36f, -58f, 146f) }.line(2.2f)) { a, i -> val g = 168f - i * 19f; val (x, y) = place(g, 36f); a + petal(17f, 6f).turned(g - 90 - 34, x, y) + petal(17f, 6f).turned(g - 90 + 34, x, y) + if (i % 2 == 1) { val (u, v) = place(g + 8, 29f); dot(2.4f, u, v) } else Path() } + shape { moveTo(0f, 37f); cubicTo(8f, 34f, 12f, 40f, 18f, 48f) }.line(3f))
private fun acanthus() = mirrored(shape { moveTo(3f, 42f); cubicTo(8f, 18f, 45f, 34f, 43f, 6f); cubicTo(41f, -12f, 17f, -11f, 19f, 5f); cubicTo(20f, 15f, 33f, 13f, 30f, 3f) }.line(4.6f) + petal(17f, 6f).turned(62f, 37f, 20f) + petal(17f, 6f).turned(8f, 40f, -2f) + petal(14f, 5f).turned(-36f, 24f, -6f) + petal(14f, 5f).turned(150f, 26f, 26f)) - petal(64f, 14f).turned(0f, 0f, 20f).line(4f) + (petal(64f, 14f).turned(0f, 0f, 20f) - shape { addRect(-.9f, -34f, .9f, 14f, Path.Direction.CW) }) - mirrored(petal(40f, 9f).turned(30f, 0f, 24f).line(3f)) + mirrored(petal(40f, 9f).turned(30f, 0f, 24f)) + dot(5f, 0f, 34f)
private fun shell() = fan(66f, 11f, 72, 18, 32f, gap = 2.6f).turned(0f, 0f, 5f, .80f) - dot(11f, 0f, 31f) + dot(8.6f, 0f, 31f) - dot(4f, 0f, 31f) + mirrored(shape { moveTo(8f, 40f); cubicTo(16f, 46f, 30f, 46f, 34f, 38f); cubicTo(35f, 32f, 27f, 31f, 26f, 36f) }.line(3.4f))
private fun window() = dot(48f).minus(dot(44f)) + (dot(41.5f) - ring(12) { petal(39f, 8.6f, true).turned(it) } - dot(13f)) + around(12, 38f, dot(2.6f), 15f) + dot(10.5f).minus(dot(8f)) + ring(6) { petal(7f, 2.6f).turned(it) }
private fun bow() = mirrored(shape { moveTo(0f, -8f); cubicTo(12f, -36f, 48f, -36f, 45f, -12f); cubicTo(43f, 6f, 14f, 6f, 0f, -3f); close() }.let { it - shape { moveTo(9f, -8f); cubicTo(18f, -25f, 38f, -26f, 37f, -13f); cubicTo(35f, -3f, 18f, -2f, 9f, -6f); close() } } + shape { moveTo(1f, -2f); cubicTo(8f, 18f, 16f, 24f, 20f, 46f); lineTo(27f, 36f); lineTo(36f, 40f); cubicTo(30f, 20f, 18f, 8f, 5f, -2f); close() }) - dot(8f, 0f, -5f) + dot(6.4f, 0f, -5f)

// ---- English, Celtic and northern ----
private fun tudor(): Path { val h = shape { moveTo(0f, 0f); cubicTo(-14f, -12f, -24f, -36f, -14f, -44f); cubicTo(-8f, -48f, -3f, -44f, 0f, -39f); cubicTo(3f, -44f, 8f, -48f, 14f, -44f); cubicTo(24f, -36f, 14f, -12f, 0f, 0f); close() }; val out = layered((0 until 5).map { h.turned(it * 72f) }); val low = layered((0 until 5).map { h.turned(it * 72f + 36, k = .56f) }, 2.4f)
    return ring(5, 36f) { petal(46f, 7f).turned(it) } - dot(1f) - (0 until 5).fold(Path()) { a, i -> a + h.turned(i * 72f).line(3f) } + out - ring(5, 36f) { h.turned(it, k = .62f) } + low - dot(9f) + dot(6.5f) }
private fun triquetra() = ring(3) { shape { moveTo(0f, 14f); cubicTo(-30f, -2f, -22f, -34f, 0f, -47f); cubicTo(22f, -34f, 30f, -2f, 0f, 14f); close() }.line(4.8f).turned(it) }.turned(0f, 0f, 4f) + dot(24f, 0f, 4f).line(4f)
private fun triskele() = ring(3) { shape { moveTo(0f, 0f); cubicTo(-4f, -14f, -24f, -20f, -20f, -36f); cubicTo(-16f, -50f, 8f, -48f, 7f, -32f); cubicTo(6f, -21f, -9f, -21f, -9f, -31f); cubicTo(-9f, -37f, -1f, -37f, -1.500f, -32f) }.line(4.6f).turned(it) } + dot(5f)
private fun shamrock() = listOf(-88f, 0f, 88f).fold(Path()) { a, t -> a + shape { moveTo(0f, 0f); cubicTo(-10f, -9f, -23f, -20f, -17f, -34f); cubicTo(-12f, -43f, -3f, -41f, 0f, -34f); cubicTo(3f, -41f, 12f, -43f, 17f, -34f); cubicTo(23f, -20f, 10f, -9f, 0f, 0f); close() }.let { it - track(0f, -6f, 0f, -24f).line(1.6f) }.turned(t, 0f, -4f) } + shape { moveTo(-1.6f, -6f); cubicTo(-1f, 14f, 4f, 30f, 13f, 44f); lineTo(18f, 41f); cubicTo(9f, 28f, 3f, 14f, 2f, -6f); close() }
private fun snowflake() = ring(6) { (track(0f, 0f, 0f, -47f) + Path()).let { _ -> track(0f, 0f, 0f, -46f).line(4f) + track(-13f, -44f, 0f, -31f, 13f, -44f).line(3.6f) + track(-12f, -29f, 0f, -17f, 12f, -29f).line(3.6f) }.turned(it) } + many(6, 9f)
private fun quill() = shape { moveTo(30f, -48f); cubicTo(-6f, -40f, -26f, -6f, -20f, 24f); cubicTo(6f, 20f, 34f, -4f, 30f, -48f); close() } - shape { moveTo(-20f, 24f); cubicTo(-10f, 0f, 6f, -22f, 24f, -38f) }.line(2f) - track(-22f, -2f, -8f, 4f).line(2f) - track(4f, 20f, 0f, 2f).line(2f) + shape { moveTo(-19f, 22f); cubicTo(-22f, 32f, -26f, 40f, -31f, 48f) }.line(3.2f) + shape { moveTo(-30f, 48f); cubicTo(-10f, 40f, 8f, 52f, 30f, 44f) }.line(2.4f)
private fun anchor() = dot(8f, 0f, -39f).minus(dot(4.4f, 0f, -39f)) + box(-2.6f, -32f, 2.6f, 42f) + box(-17f, -26f, 17f, -21f) + shape { addArc(-34f, -26f, 34f, 42f, 12f, 156f) }.line(5.4f) + mirrored(poly(26f, 12f, 40f, 4f, 40f, 24f))

// ---- Indian ----
private fun mandala() = layered((0 until 16).map { petal(48f, 10f).turned(it * 22.5f) }, 2f) - dot(32f) + layered((0 until 8).map { petal(30.5f, 12f, true).turned(it * 45f) }, 2.4f) - dot(14f) + ring(8, 22.5f) { petal(12.5f, 4f).turned(it) } + around(16, 34f, dot(1.6f), 11.25f)
private fun feather() = petal(64f, 27f, true).turned(0f, 0f, 14f).let { it - it.turned(0f, 0f, -3.2f, .86f) } + petal(48f, 19f, true).turned(0f, 0f, 4f) - dot(12f, 0f, -26f) + dot(9f, 0f, -26f) - petal(10f, 5f).turned(0f, 0f, -29f) + shape { addRect(-1.4f, 8f, 1.4f, 49f, Path.Direction.CW) } + mirrored(listOf(20f, 28f, 36f, 44f).fold(Path()) { a, y -> a + petal(22f, 3f).turned(52f, 0f, y) })

// ---- Chinese and Japanese ----
private fun cloud() = mirrored(shape { moveTo(0f, 36f); cubicTo(16f, 36f, 46f, 32f, 45f, 8f); cubicTo(44f, -11f, 17f, -11f, 18f, 6f); cubicTo(19f, 18f, 34f, 17f, 32f, 6f) }.line(5f) + shape { moveTo(2f, 22f); cubicTo(12f, 8f, 26f, -10f, 21f, -25f); cubicTo(17f, -38f, 4f, -40f, 0f, -40f) }.line(5f) + shape { moveTo(0f, -26f); cubicTo(8f, -26f, 12f, -18f, 8f, -12f); cubicTo(5f, -8f, 1f, -10f, 1.500f, -14f) }.line(4f))
private fun chrysanthemum() = layered((0 until 16).map { petal(48f, 10.5f, true).turned(it * 22.5f) }, 2.2f) - dot(12f) + dot(9.5f) - ring(6) { petal(8f, 2.4f, true).turned(it) }
private fun plum() = layered((0 until 5).map { val (x, y) = place(it * 72f, 27f); dot(18.5f, x, y) }, 2.6f) - ring(10) { track(0f, 0f, 0f, -21f).line(1.8f).turned(it) } - around(10, 22f, dot(2.4f)) - dot(7f) + dot(4.6f)
private fun chinese(kind: String): Path? = when (kind) { "Cloud" -> cloud(); "Chrysanthemum" -> chrysanthemum(); "Plum blossom" -> plum(); else -> null }

private fun other(kind: String): Path? = when (kind) {
    "Twelve-point star" -> twelve(); "Crescent and star" -> crescent(); "Lantern" -> lantern(); "Horseshoe arch" -> horseshoe(); "Dome" -> dome()
    "Paisley" -> paisley(); "Sun medallion" -> shamsa(); "Cypress" -> cypress(); "Palmette" -> palmette(); "Carnation" -> carnation(); "Pomegranate" -> pomegranate()
    "Bee" -> bee(); "Laurel" -> laurel(); "Acanthus" -> acanthus(); "Shell" -> shell(); "Rose window" -> window(); "Bow" -> bow()
    "Tudor rose" -> tudor(); "Triquetra" -> triquetra(); "Triskele" -> triskele(); "Shamrock" -> shamrock(); "Snowflake" -> snowflake(); "Quill" -> quill(); "Anchor" -> anchor()
    "Mandala" -> mandala(); "Peacock feather" -> feather(); else -> chinese(kind)
}

private val made = HashMap<String, Path?>()
/** The shape called [kind], in a box from 0 to 100, or null if it is not one that is drawn. */
fun stamp(kind: String): Path? = synchronized(made) { made.getOrPut(kind) {
    ORNAMENTS[kind]?.let { PathParser.createPathFromPathData(it) } ?: when (kind) {
        "Rose" -> rose(); "Daisy" -> daisy(); "Tulip" -> tulip(); "Lotus" -> lotus(); "Fleur-de-lis" -> lily(); "Medallion" -> medallion(); "Eight-point star" -> eight(); "Six-point star" -> six(); "Arch" -> mihrab(); "Quatrefoil" -> quatrefoil(); "Knot" -> knot(); else -> other(kind)
    }?.turned(0f, 50f, 50f)
} }
/** What can be put on a cover. */
val STAMPS: List<String> by lazy { (DESIGNS.flatMap { it.stamps } + "Frame").distinct() }

/** A pattern that repeats: one cell [w] by [h], 100 across. */
private class Weave(val w: Float, val h: Float, val path: Path)
/** Pieces that do not overlap, laid side by side and cut to the cell. Joining them would fill in rings that only touch. */
private fun cell(w: Float, h: Float, vararg parts: Path) = Weave(w, h, Path().apply { fillType = Path.FillType.EVEN_ODD; val box = shape { addRect(0f, 0f, w, h, Path.Direction.CW) }; for (p in parts) addPath(Path(p).apply { op(box, Path.Op.INTERSECT) }) })
private fun corners(w: Float, h: Float, p: Path, k: Float = 1f) = listOf(0f to 0f, w to 0f, 0f to h, w to h).map { (x, y) -> p.turned(0f, x, y, k) }.toTypedArray()
private fun drop(w: Float, h: Float, p: Path, k: Float) = Weave(w, h, p.turned(0f, w / 4, h / 4, k) + p.turned(0f, w * .75f, h * .75f, k))
private fun lozenge(w: Float, h: Float, k: Float) = shape { moveTo(w / 2, h / 2 * (1 - k)); lineTo(w / 2 * (1 + k), h / 2); lineTo(w / 2, h / 2 * (1 + k)); lineTo(w / 2 * (1 - k), h / 2); close() }
/** The outline of a diamond that touches the middle of each side; [k] is its size, [line] how thick it is. */
private fun frame(w: Float, h: Float, line: Float, k: Float = 1f) = lozenge(w, h, k) - lozenge(w, h, k - line / 34f)
private fun Path.cut(w: Float, h: Float) = Path(this).apply { op(shape { addRect(0f, 0f, w, h, Path.Direction.CW) }, Path.Op.INTERSECT) }
/** Rows of scales, each row lying over the one above it and half a scale to the side. [one] is drawn round (0, 0) and is 100 across. */
private fun scales(w: Float, h: Float, round: Float = 50f, one: () -> Path): Weave {
    val p = one(); val disc = if (round == 50f) dot(50f) else petal(62f, 34f, true).turned(0f, 0f, 20f); var a = Path(); val row = h / 2
    for (i in 0..5) { val y = i * row; for (x in if (i % 2 == 0) listOf(0f, 100f) else listOf(50f, -50f, 150f)) a = a - disc.turned(0f, x, y) + p.turned(0f, x, y) }
    return Weave(w, h, a.turned(0f, 0f, -h).let { q -> Path(q).apply { op(shape { addRect(0f, 0f, w, h, Path.Direction.CW) }, Path.Op.INTERSECT) } })
}
/** A net of pointed ovals with [p] in each and [q] where they meet. */
private fun ogee(p: Path, k: Float, q: Path, l: Float): Weave {
    val side = shape { moveTo(50f, 0f); cubicTo(56f, 26f, 100f, 40f, 100f, 75f); cubicTo(100f, 110f, 56f, 124f, 50f, 150f) }; val half = side.line(4f) + side.turned(0f, -6.5f, 0f).line(1.4f).cut(94f, 150f)
    val net = half + Path(half).apply { transform(Matrix().apply { setScale(-1f, 1f); postTranslate(100f, 0f) }) }; val spots = listOf(0f to 75f, 100f to 75f, 50f to 0f, 50f to 150f); val c = spots.fold(Path()) { a, (x, y) -> a + dot(100 * l * .62f, x, y) }
    return Weave(100f, 150f, (net - c + spots.fold(Path()) { a, (x, y) -> a + q.turned(0f, x, y, l) } + p.turned(0f, 50f, 75f, k) + corners(100f, 150f, p, k).fold(Path()) { a, x -> a + x }).cut(100f, 150f))
}
private val woven = HashMap<String, Weave>()
private fun weave(kind: String): Weave? = synchronized(woven) { woven[kind] ?: when (kind) {
    "Stars and crosses" -> cell(100f, 100f, star8(50f).minus(star8(44f)).turned(0f, 50f, 50f), star8(27f).minus(star8(21f)).turned(22.5f, 50f, 50f), dot(8f, 50f, 50f), *corners(100f, 100f, ring(4) { petal(22f, 7f).turned(it) }))
    "Six stars" -> { val one = star6(50f).minus(star6(43f)).turned(30f); val hex = many(6, 17f).minus(many(6, 10f)); cell(100f, 173.2f, *corners(100f, 173.2f, one), one.turned(0f, 50f, 86.6f), *corners(100f, 173.2f, hex), hex.turned(0f, 50f, 86.6f)) }
    "Arabesque" -> { val vine = shape { moveTo(50f, 0f); cubicTo(96f, 22f, 96f, 48f, 50f, 60f); cubicTo(4f, 72f, 4f, 98f, 50f, 120f) }.line(4f); val curl = shape { moveTo(80f, 32f); cubicTo(66f, 14f, 36f, 20f, 38f, 36f); cubicTo(40f, 47f, 56f, 45f, 54f, 35f) }.line(3.6f); val leaf = petal(26f, 9f)
        val half = curl + leaf.turned(-72f, 40f, 40f, .8f) + leaf.turned(40f, 82f, 24f, .9f) + leaf.turned(140f, 82f, 40f, .9f) + leaf.turned(-20f, 50f, 34f, .7f); Weave(100f, 120f, vine + half + half.turned(180f, 100f, 120f)) }
    "Tiles" -> { val f = ring(8) { petal(26f, 6.5f).turned(it) }; cell(100f, 100f, frame(100f, 100f, 2.6f), frame(100f, 100f, 1.4f, .74f), f.turned(0f, 50f, 50f), *corners(100f, 100f, f)) }
    "Roses" -> drop(100f, 120f, rose(), .46f).let { Weave(it.w, it.h, it.path + listOf(75f to 30f, 25f to 90f).fold(Path()) { a, (x, y) -> a + ring(3) { d -> petal(20f, 7f).turned(d + 30, x, y) } + dot(4f, x, y) }) }
    "Daisies" -> drop(100f, 100f, daisy(), .46f).let { Weave(it.w, it.h, it.path + dot(4f, 75f, 25f) + dot(4f, 25f, 75f)) }
    "Trellis" -> cell(100f, 130f, frame(100f, 130f, 2.4f), tulip().turned(0f, 50f, 65f, .5f), *corners(100f, 130f, tulip(), .5f))
    "Lilies" -> drop(100f, 110f, lily(), .42f).let { Weave(it.w, it.h, it.path + many(4, 6f).turned(0f, 75f, 27.5f) + many(4, 6f).turned(0f, 25f, 82.5f)) }
    "Gothic" -> Weave(100f, 100f, (quatrefoil().turned(0f, 50f, 50f, 1.04f) + corners(100f, 100f, many(4, 16f).minus(many(4, 10f))).fold(Path()) { a, x -> a + x }).cut(100f, 100f))
    "Diamonds" -> cell(100f, 150f, frame(100f, 150f, 2.6f), frame(100f, 150f, 1.6f, .66f), many(4, 9f).turned(0f, 50f, 75f), *corners(100f, 150f, many(4, 14f).minus(many(4, 7f))))
    "Greek key" -> Weave(100f, 76f, (track(-10f, 52f, 80f, 52f, 80f, 14f, 24f, 14f, 24f, 38f, 56f, 38f).line(7f) + track(80f, 52f, 110f, 52f).line(7f) + box(-1f, 64f, 101f, 68f) + box(-1f, 0f, 101f, 3f)).cut(100f, 76f))
    // ---- Arabic ----
    "Twelve stars" -> { val t = star(12, 50f, 36f).minus(star(12, 45f, 32.5f)) + star(12, 24f, 15f).minus(star(12, 17f, 10.5f)); cell(100f, 100f, t.turned(0f, 50f, 50f), *corners(100f, 100f, star(4, 24f, 11f, 45f).minus(star(4, 16f, 7f, 45f)))) }
    "Zellige" -> { val t = star8(31f).minus(star8(22f)) + star8(15f); val q = many(4, 17f).minus(many(4, 9f)); cell(100f, 100f, t.turned(0f, 50f, 50f), *corners(100f, 100f, t), q.turned(0f, 50f, 0f), q.turned(0f, 50f, 100f), q.turned(0f, 0f, 50f), q.turned(0f, 100f, 50f)) }
    "Interlace" -> { val t = star8(66f).minus(star8(61f)); val all = corners(100f, 100f, t).fold(t.turned(0f, 50f, 50f)) { a, x -> a + x }; Weave(100f, 100f, (all + star8(12f).turned(22.5f, 50f, 50f) + corners(100f, 100f, dot(5f)).fold(Path()) { a, x -> a + x }).cut(100f, 100f)) }
    "Mashrabiya" -> Weave(100f, 100f, (box(0f, 46.5f, 100f, 53.5f) + box(46.5f, 0f, 53.5f, 100f) + dot(21f, 50f, 50f) - dot(9f, 50f, 50f) + listOf(0f to 50f, 100f to 50f, 50f to 0f, 50f to 100f).fold(Path()) { a, (x, y) -> a + dot(12f, x, y) }).cut(100f, 100f))
    "Arches" -> cell(100f, 120f, arch(48f, 52f).minus(arch(42f, 45f)).turned(0f, 50f, 62f), lotus().turned(0f, 50f, 76f, .46f), star8(9f).turned(0f, 0f, 14f), star8(9f).turned(0f, 100f, 14f), box(0f, 110f, 100f, 115f))
    // ---- Persian ----
    "Paisleys" -> { val p = paisley(); val q = Path(p).apply { transform(Matrix().apply { setScale(-1f, 1f) }) }; Weave(100f, 130f, p.turned(0f, 25f, 34f, .5f) + q.turned(0f, 75f, 99f, .5f) + listOf(75f to 32f, 25f to 97f).fold(Path()) { a, (x, y) -> a + daisy().turned(0f, x, y, .24f) + ring(4) { petal(9f, 3.4f).turned(it, x + place(it, 14f).first, y + place(it, 14f).second) } }) }
    "Palmettes" -> { val vine = shape { moveTo(25f, 0f); cubicTo(66f, 14f, 66f, 46f, 25f, 60f); cubicTo(-16f, 74f, -16f, 106f, 25f, 120f) }; val v = vine.line(2.6f).let { it + it.turned(0f, 100f, 0f) + it.turned(0f, 50f, 0f) + it.turned(0f, -50f, 0f) }; val gap = listOf(25f to 30f, 75f to 90f); val small = listOf(75f to 30f, 25f to 90f)
        val clear = gap.fold(Path()) { a, (x, y) -> a + dot(25f, x, y) } + small.fold(Path()) { a, (x, y) -> a + dot(13f, x, y) }; Weave(100f, 120f, (v - clear + gap.fold(Path()) { a, (x, y) -> a + palmette().turned(0f, x, y, .46f) } + small.fold(Path()) { a, (x, y) -> a + daisy().turned(0f, x, y, .22f) }).cut(100f, 120f)) }
    "Herati" -> { val fish = petal(44f, 13f).turned(0f, 0f, 22f).let { it - petal(30f, 6f).turned(0f, 0f, 15f) }; val dia = frame(100f, 130f, 2.4f, .62f); cell(100f, 130f, dia, daisy().turned(0f, 50f, 65f, .36f), fish.turned(-38f, 79f, 100f, .74f), fish.turned(38f, 21f, 100f, .74f), fish.turned(218f, 79f, 30f, .74f), fish.turned(142f, 21f, 30f, .74f), *corners(100f, 130f, daisy(), .34f)) }
    "Ten stars" -> { val t = star(10, 42f, 28f).minus(star(10, 37f, 24.5f)) + star(10, 19f, 11f).minus(star(10, 12f, 7f)); val f = star(5, 15f, 6f).minus(star(5, 7f, 3f)); cell(100f, 137.6f, t.turned(0f, 50f, 68.8f), *corners(100f, 137.6f, t), f.turned(0f, 50f, 8f), f.turned(180f, 50f, 129.6f), f.turned(0f, 0f, 76.8f), f.turned(0f, 100f, 76.8f)) }
    "Cypresses" -> Weave(100f, 116f, cypress().turned(0f, 25f, 29f, .5f) + cypress().turned(0f, 75f, 87f, .5f) + carnation().turned(0f, 75f, 29f, .42f) + carnation().turned(0f, 25f, 87f, .42f))
    "Pomegranates" -> ogee(pomegranate(), .52f, daisy(), .2f)
    "Kilim" -> { fun step(k: Int) = shape { val u = 50f / 5; val n = k; moveTo(50f, 60f - n * 12f); for (i in 0 until n) { lineTo(50f + (i + 1) * u, 60f - (n - i) * 12f); lineTo(50f + (i + 1) * u, 60f - (n - i - 1) * 12f) }; for (i in 0 until n) { lineTo(50f + (n - i) * u, 60f + (i + 1) * 12f); lineTo(50f + (n - i - 1) * u, 60f + (i + 1) * 12f) }; for (i in 0 until n) { lineTo(50f - (i + 1) * u, 60f + (n - i) * 12f); lineTo(50f - (i + 1) * u, 60f + (n - i - 1) * 12f) }; for (i in 0 until n) { lineTo(50f - (n - i) * u, 60f - (i + 1) * 12f); lineTo(50f - (n - i - 1) * u, 60f - (i + 1) * 12f) }; close() }
        val d = step(5) - step(4) + step(3) - step(2) + step(1); cell(100f, 120f, d, *corners(100f, 120f, (step(2) - step(1)).turned(0f, -50f, -60f), .9f)) }
    // ---- French ----
    "Damask" -> ogee(acanthus(), .60f, lily(), .22f)
    "Royal stripes" -> Weave(100f, 84f, box(3f, 0f, 6f, 84f) + box(9f, 0f, 17f, 84f) + box(20f, 0f, 23f, 84f) + lily().turned(0f, 62f, 24f, .40f) + many(4, 6f).turned(0f, 62f, 66f) + dot(2f, 50f, 66f) + dot(2f, 74f, 66f))
    "Versailles" -> { val g = listOf(-20f, 10f, 40f, 70f, 100f, 130f, 160f).fold(Path()) { a, c -> a + track(c - 100, 100f, c, 0f).line(3f) + track(c - 60, 0f, c + 40, 100f).line(3f) }; Weave(100f, 100f, (g.cut(100f, 100f) - (box(-9f, -9f, 109f, 109f) - box(9f, 9f, 91f, 91f)) + (box(0f, 0f, 100f, 100f) - box(2f, 2f, 98f, 98f)) + (box(6f, 6f, 94f, 94f) - box(9f, 9f, 91f, 91f)))) }
    "Fans" -> scales(100f, 100f) { val rays = (-75..75 step 25).fold(Path()) { a, t -> a + petal(34f, 5.5f, true).turned(t.toFloat()) }; dot(50f).minus(dot(46.5f)) + dot(42.5f).minus(dot(40f)) + rays }
    "Bees" -> drop(100f, 110f, bee(), .44f).let { Weave(it.w, it.h, it.path + many(4, 5f).turned(0f, 75f, 27.5f) + many(4, 5f).turned(0f, 25f, 82.5f)) }
    "Laurels" -> { val col = box(48.8f, 0f, 51.2f, 60f) + listOf(20f, 50f).fold(Path()) { a, y -> a + petal(30f, 10f).turned(42f, 51f, y + 6) + petal(30f, 10f).turned(-42f, 49f, y + 6) } + petal(30f, 10f).turned(42f, 51f, 86f) + petal(30f, 10f).turned(-42f, 49f, 86f) + petal(30f, 10f).turned(42f, 51f, 26f - 60f + 60f) ; Weave(100f, 60f, (col + box(4f, 0f, 6f, 60f) + box(94f, 0f, 96f, 60f) + dot(3.4f, 0f, 15f) + dot(3.4f, 100f, 15f) + dot(3.4f, 0f, 45f) + dot(3.4f, 100f, 45f)).cut(100f, 60f)) }
    // ---- Indian and Turkish ----
    "Mandalas" -> cell(100f, 100f, mandala().turned(0f, 50f, 50f, 1.02f), *corners(100f, 100f, ring(4, 45f) { petal(26f, 9f).turned(it) } - dot(4f)))
    "Peacock feathers" -> scales(100f, 120f, 60f) { petal(62f, 34f, true).turned(0f, 0f, 20f).let { it - it.turned(0f, 0f, -2f, .88f) } + petal(44f, 21f, true).turned(0f, 0f, 8f) - dot(11f, 0f, -20f) + dot(7.5f, 0f, -20f) }
    "Jali" -> { val c = dot(50f).minus(dot(45.5f)); Weave(100f, 100f, (listOf(0f to 0f, 100f to 0f, 0f to 100f, 100f to 100f, 50f to 50f).fold(Path()) { a, (x, y) -> a + c.turned(0f, x, y) } + listOf(50f to 0f, 50f to 100f, 0f to 50f, 100f to 50f).fold(Path()) { a, (x, y) -> a + many(4, 9f).turned(0f, x, y) }).cut(100f, 100f)) }
    "Ottoman tulips" -> ogee(tulip(), .56f, daisy(), .2f)
    // ---- Chinese and Japanese ----
    "Waves" -> scales(100f, 50f) { dot(50f).minus(dot(43f)) + dot(36f).minus(dot(29f)) + dot(22f).minus(dot(15f)) + dot(8f) }
    "Hemp leaf" -> { val v = 173.2f; var l = Path(); for (y0 in listOf(0f, v)) { val q = if (y0 == 0f) 1f else -1f; fun t(ax: Float, ay: Float, bx: Float, by: Float) { l = l + track(ax, y0 + q * ay, bx, y0 + q * by).line(3.4f) }
        t(0f, 0f, 100f, 0f); t(0f, 0f, 50f, 86.6f); t(100f, 0f, 50f, 86.6f); t(0f, 86.6f, 100f, 86.6f)
        for ((cx, cy, p) in listOf(Triple(50f, 28.9f, floatArrayOf(0f, 0f, 100f, 0f, 50f, 86.6f)), Triple(0f, 57.7f, floatArrayOf(0f, 0f, 50f, 86.6f, -50f, 86.6f)), Triple(100f, 57.7f, floatArrayOf(100f, 0f, 150f, 86.6f, 50f, 86.6f)))) for (i in 0..2) t(cx, cy, p[i * 2], p[i * 2 + 1]) }; Weave(100f, v, l.cut(100f, v)) }
    "Clouds" -> drop(100f, 100f, cloud(), .47f).let { Weave(it.w, it.h, it.path + listOf(75f to 25f, 25f to 75f).fold(Path()) { a, (x, y) -> a + shape { moveTo(-12f, 3f); cubicTo(-6f, -9f, 4f, -9f, 5f, -1f); cubicTo(5f, 5f, -3f, 4f, -2f, -1f) }.line(2.6f).turned(0f, x + 2, y) }) }
    "Blossoms" -> Weave(100f, 100f, plum().turned(0f, 27f, 28f, .46f) + plum().turned(20f, 74f, 74f, .38f) + plum().turned(36f, 76f, 22f, .22f) + plum().turned(10f, 24f, 78f, .20f) + listOf(52f to 10f, 50f to 52f, 92f to 46f, 8f to 54f, 48f to 92f).fold(Path()) { a, (x, y) -> a + dot(2.4f, x, y) })
    "Lattice" -> { val sq = box(30f, 30f, 70f, 70f) - box(35f, 35f, 65f, 65f); Weave(100f, 100f, (sq + box(47.5f, 0f, 52.5f, 32f) + box(47.5f, 68f, 52.5f, 100f) + box(0f, 47.5f, 32f, 52.5f) + box(68f, 47.5f, 100f, 52.5f) + corners(100f, 100f, box(-20f, -20f, 20f, 20f) - box(-15f, -15f, 15f, 15f)).fold(Path()) { a, x -> a + x } + many(4, 8f).turned(0f, 50f, 50f)).cut(100f, 100f)) }
    // ---- Celtic and northern ----
    "Braid" -> { fun strand(q: Float) = shape { moveTo(50f, 0f); cubicTo(50f + q * 44, 14f, 50f + q * 44, 36f, 50f, 50f); cubicTo(50f - q * 44, 64f, 50f - q * 44, 86f, 50f, 100f) }
        val a = strand(1f).line(13f) - strand(1f).line(5f); val b = strand(-1f).line(13f) - strand(-1f).line(5f); val wide = 17f
        val top = box(0f, -10f, 100f, 25f) + box(0f, 75f, 100f, 110f); val mid = box(0f, 25f, 100f, 75f); Weave(100f, 100f, (a - Path(strand(-1f).line(wide)).apply { op(top, Path.Op.INTERSECT) } + (b - Path(strand(1f).line(wide)).apply { op(mid, Path.Op.INTERSECT) }) + box(2f, 0f, 6f, 100f) + box(94f, 0f, 98f, 100f)).cut(100f, 100f)) }
    "Tartan" -> { val v = listOf(10f to 34f, 40f to 43f, 62f to 65f, 71f to 74f); cell(100f, 100f, *v.map { (a, b) -> box(a, 0f, b, 100f) }.toTypedArray(), *v.map { (a, b) -> box(0f, a, 100f, b) }.toTypedArray()) }
    "Herringbone" -> Weave(100f, 40f, listOf(-40f, -20f, 0f, 20f, 40f, 60f).fold(Path()) { a, y -> a + poly(2f, y + 2f, 48f, y + 40f, 48f, y + 51f, 2f, y + 13f) + poly(98f, y + 2f, 52f, y + 40f, 52f, y + 51f, 98f, y + 13f) }.cut(100f, 40f))
    "Basket" -> Weave(100f, 100f, listOf(0f, 1f, 2f).fold(Path()) { a, i -> val q = 3f + i * 16.4f; a + box(2f, q, 48f, q + 11.4f) + box(52f, 50 + q, 98f, 61.4f + q) + box(50 + q, 2f, 61.4f + q, 48f) + box(q, 52f, q + 11.4f, 98f) })
    "Snowflakes" -> drop(100f, 100f, snowflake(), .46f).let { Weave(it.w, it.h, it.path + ring(6) { dot(1.9f, 0f, -8f).turned(it) }.let { r -> r.turned(0f, 75f, 25f) + r.turned(0f, 25f, 75f) } + dot(2.4f, 75f, 25f) + dot(2.4f, 25f, 75f)) }
    else -> null
}?.also { woven[kind] = it } }

/** Designs that belong together: single [stamps] and repeating [weaves]. */
class Designs(val name: String, val stamps: List<String>, val weaves: List<String>) { val all get() = stamps + weaves }
val DESIGNS = listOf(
    Designs("Flowers", listOf("Rose", "Daisy", "Tulip", "Lotus"), listOf("Roses", "Daisies")),
    Designs("Arabic", listOf("Medallion", "Eight-point star", "Six-point star", "Twelve-point star", "Arch", "Horseshoe arch", "Dome", "Lantern", "Crescent and star"), listOf("Stars and crosses", "Six stars", "Twelve stars", "Zellige", "Interlace", "Mashrabiya", "Tiles", "Arches", "Arabesque")),
    Designs("Persian", listOf("Paisley", "Sun medallion", "Palmette", "Cypress", "Carnation", "Pomegranate"), listOf("Paisleys", "Palmettes", "Herati", "Ten stars", "Cypresses", "Pomegranates", "Kilim")),
    Designs("French", listOf("Fleur-de-lis", "Bee", "Laurel", "Acanthus", "Shell", "Rose window", "Bow"), listOf("Lilies", "Damask", "Royal stripes", "Versailles", "Fans", "Bees", "Laurels")),
    Designs("English", listOf("Tudor rose", "Quatrefoil", "Knot"), listOf("Trellis", "Gothic", "Diamonds")),
    Designs("Indian and Turkish", listOf("Mandala", "Peacock feather"), listOf("Mandalas", "Peacock feathers", "Jali", "Ottoman tulips")),
    Designs("Chinese and Japanese", listOf("Cloud", "Chrysanthemum", "Plum blossom"), listOf("Waves", "Hemp leaf", "Clouds", "Blossoms", "Lattice")),
    Designs("Celtic, Greek and northern", listOf("Triquetra", "Triskele", "Shamrock", "Snowflake"), listOf("Braid", "Greek key", "Tartan", "Herringbone", "Basket", "Snowflakes")),
    Designs("Signs", ORNAMENTS.keys.filter { it != "Frame" } + listOf("Quill", "Anchor"), emptyList()),
)
val WEAVES = DESIGNS.flatMap { it.weaves }

/**
 * The shape of a design that fills [box]: a pattern fills it from side to side, with a line above and below; a single stamp
 * stands in the middle. [size] makes the pattern's cells, or the stamp, larger.
 */
fun design(kind: String, box: RectF, size: Float, edges: Boolean): Path? {
    weave(kind)?.let { v ->
        // whole cells from side to side, so that the pattern meets both edges alike
        val across = (box.width() / (box.height().coerceAtMost(box.width() * 1.4f) * .62f * size)).coerceIn(1f, 6f).let { kotlin.math.round(it).coerceAtLeast(if (edges) kotlin.math.ceil(v.h * box.width() / (v.w * box.height() * 1.3f)) else 1f) }; val k = box.width() / across / v.w; val h = v.h * k
        val rows = if (edges) kotlin.math.round(box.height() / h).coerceAtLeast(1f) else kotlin.math.ceil(box.height() / h); val ky = if (edges) box.height() / rows / v.h else k
        val out = Path().apply { fillType = v.path.fillType }; val n = rows.toInt(); for (y in 0 until n) for (x in 0 until across.toInt()) out.addPath(v.path, Matrix().apply { setScale(k, ky); postTranslate(box.left + x * v.w * k, box.top + y * v.h * ky) })
        val t = minOf(box.width() * .022f, box.height() * .045f)
        if (edges) for (y in listOf(box.top - t * 2.4f, box.bottom + t * 1.4f)) out.addRect(box.left, y, box.right, y + t, Path.Direction.CW)
        return out
    }
    val s = stamp(kind) ?: return null
    // along a wide band a single design stands in a row
    if (edges && box.width() > box.height() * 1.6f) { val n = (box.width() / (box.height() * 1.2f)).toInt().coerceAtLeast(1); val k = box.height() * .92f / 100; return Path().apply { for (i in 0 until n) addPath(s, Matrix().apply { setTranslate(-50f, -50f); postScale(k, k); postTranslate(box.left + box.width() * (i + .5f) / n, box.centerY()) }) } }
    val k = minOf(box.width() * .86f, box.height()) / 100 * size.coerceAtMost(1.15f)
    return Path(s).apply { transform(Matrix().apply { setTranslate(-50f, -50f); postScale(k, k); postTranslate(box.centerX(), box.centerY()) }) }
}
