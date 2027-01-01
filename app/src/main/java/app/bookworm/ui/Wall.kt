package app.bookworm.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
import kotlin.math.roundToInt

/** The wall: a white just grey enough not to glare by day, black at night, and nothing on it. */
@Composable
fun Wall(look: Look) = Canvas(Modifier.fillMaxSize()) { drawRect(look.wall) }

/**
 * One glass shelf seen from a little below: its polished front edge, the underside, and the strip of light beneath, which
 * washes down the wall. [u] is the size of one shelf unit; it is [W] units
 * long, with its front edge at height [y]. Below nought, [ends] carries its light past both of its ends.
 */
fun DrawScope.shelf(y: Float, u: Float, look: Look, shine: Float, p: Paint, blurs: HashMap<Int, BlurMaskFilter>, W: Float = 380f, ends: Float = 0f, reach: Float = 150f) {
    val n = look.night; val c = drawContext.canvas.nativeCanvas; val top = y * u; val dusk = (1 - look.lamps).coerceIn(0f, 1f)
    fun glow(l: Float, t: Float, r: Float, b: Float, blur: Float, color: Color) { p.shader = null; p.color = color.copy(alpha = (color.alpha * look.lamps).coerceAtMost(1f)).toArgb(); p.maskFilter = blurs.getOrPut((blur * 4).toInt()) { BlurMaskFilter(blur * u, BlurMaskFilter.Blur.NORMAL) }; c.drawRoundRect(l * u, top + t * u, r * u, top + b * u, 8 * u, 8 * u, p); p.maskFilter = null }
    val lit = look.beam; val wide = look.wash; val day = 1 - n
    // by day: a wide soft wash, a nearer one, and the bright band right under the strip
    if (day > 0) { glow(20f + ends, -34f, W - 20f - ends, 0f, 26f, wide.copy(alpha = .08f * day)); glow(16f + ends, 20f, W - 16f - ends, 100f, 34f, wide.copy(alpha = .20f * day)); glow(34f + ends, 18f, W - 34f - ends, 60f, 20f, wide.copy(alpha = .20f * day)); glow(40f, 18f, W - 40f, 34f, 9f, lit.copy(alpha = .80f * day)) }
    if (n > 0) nightLight(top, u, look, p, W, ends, reach)
    // the underside, with the room mirrored in it as pale slanting patches
    fun quad(a: Float, b: Float, d: Float, e: Float) = Path().apply { moveTo(a * u, top + 4.5f * u); lineTo(b * u, top + 4.5f * u); lineTo(d * u, top + 17f * u); lineTo(e * u, top + 17f * u); close() }
    val under = quad(8.5f, W - 8.5f, W - 27.5f, 27.5f); drawPath(under, Brush.verticalGradient(listOf(lerp(Color(0x5C8FE3DC), Color(0x4D6E8A62), n), look.mix(Color(0x2EE4EAF0), look.light(.10f))), top, top + 17 * u))
    val s = shine * 40; for (k in 0 until (W / 380).roundToInt().coerceAtLeast(1)) { val o = s + k * 380; drawPath(quad(120 + o, 196 + o, 190 + o - s * .1f, 134 + o - s * .1f), Color.White.copy(alpha = .20f - .15f * n - .04f * dusk)); drawPath(quad(236 + o, 252 + o, 249 + o - s * .1f, 236 + o - s * .1f), Color.White.copy(alpha = .16f - .12f * n - .03f * dusk)) }
    drawPath(under, Color.White.copy(alpha = .55f - .40f * n - .1f * dusk), style = androidx.compose.ui.graphics.drawscope.Stroke(.8f * u))
    if (day > 0) glow(39f, 15.4f, W - 39f, 17.6f, 2.4f, wide.copy(alpha = .9f * day))
    // the strip itself; switched off, it is only a dark line
    if (n > 0) drawRoundRect(Color(0xFF3A3B40).copy(alpha = .8f * n), Offset(39 * u, top + 15.6f * u), Size((W - 78) * u, 1.9f * u), androidx.compose.ui.geometry.CornerRadius(u))
    drawRoundRect(lerp(lit, lerp(look.light(14f), Color.White, .35f), n).let { it.copy(alpha = if (n > 0) (it.alpha * (.2f + look.lamps * 1.6f)).coerceAtMost(1f) else it.alpha) }, Offset(39 * u, top + 15.6f * u), Size((W - 78) * u, 1.9f * u), androidx.compose.ui.geometry.CornerRadius(u))
    shelfEdge(y, u, look, shine, W)
}

/**
 * The light of the strip on the wall at night. A strip a hand's breadth from the wall lights it most just below itself, and with the square of the distance
 * less and less further down, as far as the next shelf; a little goes up through the glass.
 */
private fun DrawScope.nightLight(top: Float, u: Float, look: Look, p: Paint, W: Float, ends: Float, reach: Float) {
    fun much(d: Float) = .85f * 81f / (81f + d * d) + .10f * 1225f / (1225f + d * d)
    val c = drawContext.canvas.nativeCanvas; val left = (10f + ends) * u; val right = (W - 10f - ends) * u
    fun wide(d: Float) = .035f + .05f * 4900f / (4900f + d * d)
    fun fall(from: Float, to: Float, k: Float) {
        val n = 28; val at = FloatArray(n + 1) { val t = it / n.toFloat(); t * t }  // closer together where it changes most
        val hues = IntArray(n + 1); for (i in 0..n) { val f = at[i]; val d = abs(to - from) * f; val end = (1 - f * f).let { it * it * it }; hues[i] = look.light(k * much(d) * end, wide(d) * (if (look.melts) 1f else end)).toArgb() }
        var s: android.graphics.Shader = android.graphics.LinearGradient(0f, top + from * u, 0f, top + to * u, hues, at, android.graphics.Shader.TileMode.CLAMP)
        // a strip that ends inside the picture fades out sideways
        if (ends >= 0) s = android.graphics.ComposeShader(s, android.graphics.LinearGradient(left, 0f, right, 0f, intArrayOf(0, 0x59000000, -0x1000000, -0x1000000, 0x59000000, 0), floatArrayOf(0f, .06f, .2f, .8f, .94f, 1f), android.graphics.Shader.TileMode.CLAMP), android.graphics.PorterDuff.Mode.DST_IN)
        p.maskFilter = null; p.isDither = true; p.color = -0x1000000; p.shader = s; c.drawRect(left, top + minOf(from, to) * u, right, top + maxOf(from, to) * u, p); p.shader = null
    }
    fall(16.5f, 16.5f + reach, 1f); if (!look.melts) fall(1f, -85f, .12f)
}

/** Above the highest shelf: the second colour, which hangs in the whole room, thins out towards the title. */
fun DrawScope.roomLight(look: Look) { if (look.melts) drawRect(Brush.verticalGradient(*Array(9) { val f = it / 8f; f to look.light(.012f * f * f * f, .085f * f * f * f) })) }

/** The light of the shelf above on something that stands below it: on its top, and less and less down to its foot. */
fun DrawScope.fromAbove(look: Look, mode: BlendMode, k: Float = 1f) {
    val n = look.night * k; if (n <= 0f) return
    drawRect(Brush.verticalGradient(0f to Color.Transparent, .3f to Color.Black.copy(alpha = .10f * n), 1f to Color.Black.copy(alpha = .46f * n)), blendMode = mode)
    val a = look.light(.085f, .06f, true); val b = look.light(.03f, .06f, true); drawRect(Brush.verticalGradient(0f to a.copy(alpha = a.alpha * .62f * k), .18f to b.copy(alpha = b.alpha * .55f * k), .62f to b.copy(alpha = 0f)), blendMode = mode)
}

/** The front edge of a glass shelf: green with thickness, dark and light where the room shows in it; the pattern slides as the lamp moves. Things on the shelf stand behind it. */
fun DrawScope.shelfEdge(y: Float, u: Float, look: Look, shine: Float, W: Float) {
    val n = look.night; val top = y * u; val dusk = (1 - look.lamps).coerceIn(0f, 1f)
    val e = shine * .07f; fun g(a: Long, b: Long) = look.washed(lerp(lerp(Color(a), Color(b), n), Color.Black, dusk * .75f), .55f)
    drawRect(Brush.horizontalGradient(0f to g(0xFF8FE3CC, 0xFF9FC79F), .19f + e to g(0xFF2F9C93, 0xFF4E7A58), .40f + e to g(0xFFB4F2E4, 0xFFD9D79A), .62f + e to g(0xFF4F5F45, 0xFF54704A), .84f + e to g(0xFFE4E3A6, 0xFFE8D79A), 1f to g(0xFFA9D9B8, 0xFF9DBB8C), startX = 8.5f * u, endX = 371.5f * u, tileMode = TileMode.Mirror), Offset(8.5f * u, top), Size((W - 17) * u, 4.5f * u))
    if (n > 0) drawRect(look.light(.022f), Offset(8.5f * u, top), Size((W - 17) * u, 4.5f * u), blendMode = BlendMode.Plus)  // glass carries light to its edge
    drawRect(Color.White.copy(alpha = .85f - .5f * n - .1f * dusk), Offset(8.5f * u, top), Size((W - 17) * u, .8f * u)); drawRect(Color.White.copy(alpha = .35f - .2f * n), Offset(8.5f * u, top + 4 * u), Size((W - 17) * u, .6f * u))
    for (x in listOf(8.5f, W - 9.7f)) drawRect(Color.White.copy(alpha = .9f - .5f * n), Offset(x * u, top), Size(1.2f * u, 4.8f * u))
}

/** A thin shelf of glass [W] units long: a pale shine falls on the wall under it by day, and its light at night. */
fun DrawScope.thinShelf(top: Float, u: Float, look: Look, p: Paint, W: Float, ends: Float, reach: Float) {
    val n = look.night; val inset = if (ends < 0) 0f else 6.dp.toPx(); val day = 1 - n
    if (day > 0) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .9f * day), Color.Transparent), top + 4.dp.toPx(), top + 26.dp.toPx()), Offset(inset, top + 4.dp.toPx()), Size(size.width - inset * 2, 22.dp.toPx()))
    if (n > 0) { drawContext.canvas.save(); drawContext.canvas.translate(0f, -12 * u); nightLight(top, u, look, p, W, ends, reach); drawContext.canvas.restore() }
    thinEdge(top, look)
}
/** Its front edge. */
fun DrawScope.thinEdge(top: Float, look: Look) {
    val h = 4.dp.toPx(); val c = look.washed(look.rail, .35f); val r = androidx.compose.ui.geometry.CornerRadius(h / 2); fun m(k: Float) = lerp(c, if (k > 0) Color.White else Color.Black, kotlin.math.abs(k) * (1 - .45f * look.night))
    drawRoundRect(if (look.plain) Brush.horizontalGradient(listOf(c, c)) else Brush.horizontalGradient(0f to m(.10f), .18f to m(-.14f), .40f to m(.34f), .63f to m(-.10f), .84f to m(.28f), 1f to m(0f)), Offset(0f, top), Size(size.width, h), r)
    drawRect(Color.White.copy(alpha = .55f - .37f * look.night), Offset(h / 2, top), Size(size.width - h, .9.dp.toPx()))
}
