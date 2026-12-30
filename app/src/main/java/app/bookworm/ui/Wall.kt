package app.bookworm.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.roundToInt

/** The wall: a white just grey enough not to glare by day, black at night, and nothing on it. */
@Composable
fun Wall(look: Look) = Canvas(Modifier.fillMaxSize()) { drawRect(look.wall) }

/**
 * One glass shelf seen from a little below: its polished front edge, the underside, and the strip of light beneath, which
 * washes down the wall. [u] is the size of one shelf unit; it is [W] units
 * long, with its front edge at height [y]. Below nought, [ends] carries its light past both of its ends.
 */
fun DrawScope.shelf(y: Float, u: Float, look: Look, shine: Float, p: Paint, blurs: HashMap<Int, BlurMaskFilter>, W: Float = 380f, ends: Float = 0f) {
    val n = look.night; val c = drawContext.canvas.nativeCanvas; val top = y * u; val dusk = (1 - look.lamps).coerceIn(0f, 1f)
    fun glow(l: Float, t: Float, r: Float, b: Float, blur: Float, color: Color) { p.shader = null; p.color = color.copy(alpha = (color.alpha * look.lamps).coerceAtMost(1f)).toArgb(); p.maskFilter = blurs.getOrPut((blur * 4).toInt()) { BlurMaskFilter(blur * u, BlurMaskFilter.Blur.NORMAL) }; c.drawRoundRect(l * u, top + t * u, r * u, top + b * u, 8 * u, 8 * u, p); p.maskFilter = null }
    val lit = look.beam; val wide = look.wash
    // light on the wall: a wide soft wash, a nearer one, and the bright band right under the strip
    glow(20f + ends, -34f, W - 20f - ends, 0f, 26f, wide.copy(alpha = .08f + .14f * n)); glow(16f + ends, 20f, W - 16f - ends, 100f, 34f, wide.copy(alpha = .20f + .16f * n)); glow(34f + ends, 18f, W - 34f - ends, 60f, 20f, lerp(wide, lit, .45f * n).copy(alpha = .20f + .22f * n)); glow(40f, 18f, W - 40f, 34f, 9f, lit.copy(alpha = .80f))
    // the underside, with the room mirrored in it as pale slanting patches
    fun quad(a: Float, b: Float, d: Float, e: Float) = Path().apply { moveTo(a * u, top + 4.5f * u); lineTo(b * u, top + 4.5f * u); lineTo(d * u, top + 17f * u); lineTo(e * u, top + 17f * u); close() }
    val under = quad(8.5f, W - 8.5f, W - 27.5f, 27.5f); drawPath(under, Brush.verticalGradient(listOf(lerp(Color(0x5C8FE3DC), Color(0x4D6E8A62), n), look.mix(Color(0x2EE4EAF0), look.beam.copy(alpha = .25f)).let { it.copy(alpha = (it.alpha * look.lamps).coerceAtMost(1f)) }), top, top + 17 * u))
    val s = shine * 40; for (k in 0 until (W / 380).roundToInt().coerceAtLeast(1)) { val o = s + k * 380; drawPath(quad(120 + o, 196 + o, 190 + o - s * .1f, 134 + o - s * .1f), Color.White.copy(alpha = .20f - .06f * n - .1f * dusk)); drawPath(quad(236 + o, 252 + o, 249 + o - s * .1f, 236 + o - s * .1f), Color.White.copy(alpha = .16f - .05f * n - .09f * dusk)) }
    drawPath(under, Color.White.copy(alpha = .55f - .15f * n - .25f * dusk), style = androidx.compose.ui.graphics.drawscope.Stroke(.8f * u))
    glow(39f, 15.4f, W - 39f, 17.6f, 2.4f, wide.copy(alpha = .9f)); drawRoundRect(lit.copy(alpha = (.35f + .65f * look.lamps).coerceAtMost(1f)), Offset(39 * u, top + 15.6f * u), Size((W - 78) * u, 1.9f * u), androidx.compose.ui.geometry.CornerRadius(u))
    shelfEdge(y, u, look, shine, W)
}

/** The front edge of a glass shelf: green with thickness, dark and light where the room shows in it; the pattern slides as the lamp moves. Things on the shelf stand behind it. */
fun DrawScope.shelfEdge(y: Float, u: Float, look: Look, shine: Float, W: Float) {
    val n = look.night; val top = y * u; val dusk = (1 - look.lamps).coerceIn(0f, 1f)
    val e = shine * .07f; fun g(a: Long, b: Long) = look.washed(lerp(lerp(Color(a), Color(b), n), Color.Black, dusk * .75f), .55f)
    drawRect(Brush.horizontalGradient(0f to g(0xFF8FE3CC, 0xFF9FC79F), .19f + e to g(0xFF2F9C93, 0xFF4E7A58), .40f + e to g(0xFFB4F2E4, 0xFFD9D79A), .62f + e to g(0xFF4F5F45, 0xFF54704A), .84f + e to g(0xFFE4E3A6, 0xFFE8D79A), 1f to g(0xFFA9D9B8, 0xFF9DBB8C), startX = 8.5f * u, endX = 371.5f * u, tileMode = TileMode.Mirror), Offset(8.5f * u, top), Size((W - 17) * u, 4.5f * u))
    drawRect(Color.White.copy(alpha = .85f - .2f * n - .3f * dusk), Offset(8.5f * u, top), Size((W - 17) * u, .8f * u)); drawRect(Color.White.copy(alpha = .35f), Offset(8.5f * u, top + 4 * u), Size((W - 17) * u, .6f * u))
    for (x in listOf(8.5f, W - 9.7f)) drawRect(Color.White.copy(alpha = .9f), Offset(x * u, top), Size(1.2f * u, 4.8f * u))
}
