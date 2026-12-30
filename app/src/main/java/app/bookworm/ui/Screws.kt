package app.bookworm.ui

import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Two steel screws holding a sheet of glass: each as far from the end as from the top and the bottom. */
fun Modifier.screws(head: Dp = 20.dp) = composed {
    val look = LocalLook.current; val light = LocalLight.current; val left = remember { Screw(18f) }; val right = remember { Screw(-31f) }
    drawWithContent { drawContent(); val r = head.toPx() / 2; val y = size.height / 2; val x = y.coerceAtMost(size.width * .13f); left.draw(this, Offset(x, y), r, look, light); right.draw(this, Offset(size.width - x, y), r, look, light) }
}

/** A brushed steel screw, turned by [angle]. Light lies on brushed metal in bright wedges, which swing round as the lamp moves. */
class Screw(private val angle: Float) {
    private var made = Offset.Unspecified; private var night = -1f; private var radius = 0f; private var face: SweepGradient? = null; private var rim: SweepGradient? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val m = Matrix(); private var soft: BlurMaskFilter? = null; private var close: BlurMaskFilter? = null

    fun draw(s: DrawScope, c: Offset, r: Float, look: Look, light: Light) = with(s) {
        if (made != c || night != look.night || radius != r) {
            made = c; night = look.night; radius = r; val warm = Color(0xFFFFD9A8)
            fun g(v: Int) = lerp(Color(v, v + (255 - v) / 40, (v + 8).coerceAtMost(255)), Color(v, v, v).let { lerp(it, warm, .30f) }.let { Color(it.red * .86f, it.green * .82f, it.blue * .80f) }, look.night).toArgb()
            // wedges as in turned steel: a sharp bright pair, a softer pair across it, dark between
            face = SweepGradient(c.x, c.y, intArrayOf(g(150), g(214), g(255), g(196), g(118), g(150), g(196), g(142), g(108), g(190), g(248), g(186), g(112), g(150), g(204), g(150)), floatArrayOf(0f, .07f, .11f, .16f, .25f, .32f, .37f, .43f, .5f, .57f, .61f, .67f, .76f, .83f, .88f, 1f))
            rim = SweepGradient(c.x, c.y, intArrayOf(g(96), g(74), g(92), g(170), g(250), g(255), g(190), g(96)), floatArrayOf(0f, .12f, .3f, .5f, .6f, .66f, .8f, 1f))
            soft = BlurMaskFilter(r * .45f, BlurMaskFilter.Blur.NORMAL); close = BlurMaskFilter(r * .13f, BlurMaskFilter.Blur.NORMAL)
        }
        val turn = light.x * 70f + light.y * 25f; val lamp = light.lamp(); val n = drawContext.canvas.nativeCanvas; fun disc(at: Offset, radius: Float) = n.drawCircle(at.x, at.y, radius, p)
        p.shader = null; p.style = Paint.Style.FILL
        // the back of the glass mirrors the head: a dim copy, further along the light, under the shadow
        p.maskFilter = close; p.color = Color.White.copy(alpha = if (look.isNight) .16f else .34f).toArgb(); disc(c - lamp * (r * .95f) + Offset(0f, r * .12f), r * .86f)
        // the shadow it throws through the glass, and the dark line where it touches
        p.maskFilter = soft; p.color = lerp(Color(12, 26, 62), Color(8, 3, 0), look.night).copy(alpha = .62f).toArgb(); disc(c - lamp * (r * .5f), r * 1.02f)
        p.maskFilter = close; p.color = Color.Black.copy(alpha = .55f).toArgb(); disc(c - lamp * (r * .13f), r * 1.03f); p.maskFilter = null
        // the drilled edge of the glass catches light on the side away from the lamp
        val hole = r * 1.26f; drawCircle(Brush.linearGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent, Color.White.copy(alpha = .95f)), c + lamp * hole, c - lamp * hole), hole, c, style = Stroke((r * .11f).coerceAtLeast(1f)))
        // bevelled rim, then the brushed face
        m.setRotate(turn, c.x, c.y); rim!!.setLocalMatrix(m); p.shader = rim; p.alpha = 255; disc(c, r); face!!.setLocalMatrix(m); p.shader = face; disc(c, r * .87f); p.shader = null
        for (i in 1..6) drawCircle(if (i % 2 == 0) Color.White.copy(alpha = .16f) else Color.Black.copy(alpha = .10f), r * (.87f * i / 6.6f), c, style = Stroke(.6.dp.toPx()))
        // the cross cut into it: dark at the side by the lamp, lit at the far side
        rotate(angle, c) {
            val a = r * .56f; val w = r * .17f; val cut = Path().apply { val k = CornerRadius(w * .5f); addRoundRect(RoundRect(Rect(c.x - a, c.y - w, c.x + a, c.y + w), k)) }.let { bar -> Path().apply { op(bar, Path().apply { addRoundRect(RoundRect(Rect(c.x - w, c.y - a, c.x + w, c.y + a), CornerRadius(w * .5f))) }, PathOperation.Union) } }
            val rad = Math.toRadians(-angle.toDouble()); val l = Offset((lamp.x * Math.cos(rad) - lamp.y * Math.sin(rad)).toFloat(), (lamp.x * Math.sin(rad) + lamp.y * Math.cos(rad)).toFloat())
            drawPath(cut, Color.White.copy(alpha = .75f), style = Stroke(r * .09f)); drawPath(cut, Brush.linearGradient(listOf(Color(0xFF14161B), Color(0xFF3C4048), Color(0xFF8D939E)), c + l * a, c - l * a))
            clipPath(cut) { drawPath(cut, Brush.linearGradient(listOf(Color.Black.copy(alpha = .75f), Color.Transparent), c + l * a, c), style = Stroke(r * .14f)) }
        }
        // one small hard glint
        val g = c + lamp * (r * .62f) + Offset(light.x * r * .3f, 0f); drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .95f), Color.Transparent), g, r * .3f), r * .3f, g)
    }
}
