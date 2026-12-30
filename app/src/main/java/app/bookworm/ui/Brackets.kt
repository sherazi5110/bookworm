package app.bookworm.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath

/** Polished silver as seen from the front: dark edges, a hot line where the lamp is mirrored, the room in between. */
private fun silver(look: Look, shine: Float, from: Float, to: Float, down: Boolean = false): Brush {
    val warm = look.washed(look.lit(Color(0xFFDCDCE0)), .55f)
    fun g(v: Float) = lerp(Color(v * .97f, v * .985f, (v * 1.03f).coerceAtMost(1f)), Color(v * warm.red * .92f, v * warm.green * .92f, v * warm.blue * .95f), look.night)
    val m = (.38f + shine * .26f).coerceIn(.16f, .84f)
    val stops = arrayOf(0f to g(.36f), .06f to g(.80f), (m - .10f) to g(.62f), m to g(1f), (m + .06f) to g(.93f), (m + .13f) to g(.46f), .94f to g(.70f), 1f to g(.28f))
    return if (down) Brush.verticalGradient(*stops, startY = from, endY = to) else Brush.horizontalGradient(*stops, startX = from, endX = to)
}

/**
 * The silver brackets that carry a glass shelf at height [y], one at each of [at]. [front] draws the clips that grip the front edge, over the books;
 * otherwise the plates on the wall and the arms under the glass, which belong behind them. Lengths are in shelf units.
 */
@Composable
fun Brackets(y: Float, at: List<Float>, S: Float, front: Boolean, place: (Float) -> Float, modifier: Modifier, turn: Int = 0) {
    val look = LocalLook.current; val light = LocalLight.current; val screws = remember(at.size, turn) { List(at.size) { Screw(24f + (it + turn) * 37f % 180f) } }; val p = remember { Paint(Paint.ANTI_ALIAS_FLAG) }; val blurs = remember(S) { HashMap<Int, BlurMaskFilter>() }
    Canvas(modifier) {
        val u = S * density
        at.forEachIndexed { i, x ->
            val shine = (light.x * 1.3f - place(x * u) * 1.2f).coerceIn(-1f, 1f)
            // the wall is further away than the glass, so the plates stand a little nearer the middle than the clips
            val back = x + ((size.width / u / 2 - x) * .065f).coerceIn(-9f, 9f)
            if (front) clip(x * u, y * u, u, look, shine, p, blurs) else { plate(back * u, x * u, y * u, u, look, light, shine, p, blurs); screws[i].draw(this, Offset(back * u, (y + 39f) * u), 4.6f * u, look, light) }
        }
    }
}

private fun DrawScope.shadow(path: Path, by: Offset, color: Color, blur: Float, p: Paint, blurs: HashMap<Int, BlurMaskFilter>) {
    p.color = color.toArgb(); p.maskFilter = blurs.getOrPut((blur * 4).toInt()) { BlurMaskFilter(blur.coerceAtLeast(.5f), BlurMaskFilter.Blur.NORMAL) }
    val c = drawContext.canvas.nativeCanvas; c.save(); c.translate(by.x, by.y); c.drawPath(path.asAndroidPath(), p); c.restore(); p.maskFilter = null
}

/** The wall plate with its screw, and the arm that comes forward from it under the glass. */
private fun DrawScope.plate(x: Float, fx: Float, y: Float, u: Float, look: Look, light: Light, shine: Float, p: Paint, blurs: HashMap<Int, BlurMaskFilter>) {
    val n = look.night; val w = 7.5f * u; val top = y + 14f * u; val low = y + 52f * u
    val body = Path().apply { addRoundRect(RoundRect(Rect(x - w, top, x + w, low), CornerRadius(2f * u), CornerRadius(2f * u), CornerRadius(w), CornerRadius(w))) }
    val arm = Path().apply { moveTo(x - 4.2f * u, y + 17f * u); lineTo(x + 4.2f * u, y + 17f * u); lineTo(fx + 5.4f * u, y + 4f * u); lineTo(fx - 5.4f * u, y + 4f * u); close() }
    // By day the lamp is high on the left, so a soft blue shadow falls right and down. At night the strip of light under the
    // shelf is close above, so the shadow is dark, long and straight down, and spreads outwards.
    val day = Offset((5f - light.x * 7f) * u, 7f * u); val eve = Offset((if (x < size.width / 2) -3f else 3f) * u - light.x * 3f * u, 15f * u); val by = Offset(day.x + (eve.x - day.x) * n, day.y + (eve.y - day.y) * n)
    shadow(body, by, look.mix(Color(62, 67, 78), Color.Black).copy(alpha = .34f + .26f * n), (4.5f + 2f * n) * u, p, blurs)
    shadow(body, Offset(by.x * .25f, by.y * .25f), lerp(Color(44, 48, 58), Color.Black, n).copy(alpha = .42f + .2f * n), 1.5f * u, p, blurs)
    drawPath(body, silver(look, shine, x - w, x + w))
    clipPath(body) {
        // light from under the shelf runs down the metal and fades; brushing keeps it from looking like plastic
        drawRect(Brush.verticalGradient(listOf(look.beam.copy(alpha = (.85f * look.lamps).coerceAtMost(1f)), Color.Transparent), top, top + 20f * u), Offset(x - w, top), Size(w * 2, 20f * u))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .20f + .34f * n)), top + 14f * u, low), Offset(x - w, top + 14f * u), Size(w * 2, 24f * u))
        for (i in 0..12) drawLine(if (i % 2 == 0) Color.White.copy(alpha = .10f) else Color.Black.copy(alpha = .06f), Offset(x - w + i * w / 6, top), Offset(x - w + i * w / 6, low), .5f * u)
    }
    shadow(arm, Offset(1.5f * u, 3f * u), lerp(Color(50, 55, 66), Color.Black, n).copy(alpha = .35f), 2f * u, p, blurs)
    drawPath(arm, silver(look, shine, minOf(x, fx) - 5f * u, maxOf(x, fx) + 5f * u))
    // seen through the glass above it, the arm is a little green and hazy
    drawPath(arm, Brush.verticalGradient(listOf(Color(0xFFBFEDE0).copy(alpha = .42f), Color.Transparent), y + 3f * u, y + 16f * u))
}

/** The clip on the front edge, with the shelf held in its jaws. */
private fun DrawScope.clip(x: Float, y: Float, u: Float, look: Look, shine: Float, p: Paint, blurs: HashMap<Int, BlurMaskFilter>) {
    val n = look.night; val w = 8f * u; val box = Rect(x - w, y - 3f * u, x + w, y + 7.5f * u); val body = Path().apply { addRoundRect(RoundRect(box, CornerRadius(2.6f * u))) }
    shadow(body, Offset(1.5f * u, 4f * u), lerp(Color(56, 61, 72), Color.Black, n).copy(alpha = .45f + .15f * n), 2.4f * u, p, blurs)
    // the glass edge mirrors the clip on both sides of it
    drawRect(Brush.horizontalGradient(0f to Color.Transparent, .3f to Color.White.copy(alpha = .5f), .7f to Color.White.copy(alpha = .5f), 1f to Color.Transparent, startX = x - w * 2.4f, endX = x + w * 2.4f), Offset(x - w * 2.4f, y + .6f * u), Size(w * 4.8f, 1.6f * u))
    drawPath(body, silver(look, shine, box.left, box.right))
    clipPath(body) {
        drawRect(Color.White.copy(alpha = .75f - .25f * n), box.topLeft, Size(box.width, 1.1f * u)); drawRect(Color.Black.copy(alpha = .30f), Offset(box.left, box.bottom - 1.6f * u), Size(box.width, 1.6f * u))
        drawRect(Color.Black.copy(alpha = .22f), Offset(box.left, y + 1.6f * u), Size(box.width, .8f * u)); drawRect(Color.White.copy(alpha = .5f), Offset(box.left, y + 2.4f * u), Size(box.width, .6f * u))
        if (n > 0) drawRect(Brush.verticalGradient(listOf(Color.Transparent, look.washed(Color(0xFFE6E8EE), 1f).copy(alpha = (.55f * n * look.lamps).coerceAtMost(1f))), box.top + 5f * u, box.bottom), box.topLeft, box.size)
    }
}
