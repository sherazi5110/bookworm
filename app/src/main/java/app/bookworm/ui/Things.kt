package app.bookworm.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.bookworm.R
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.sin

/**
 * Something that can stand on a shelf. [w] and [h] are in shelf units; places on it are parts of its width and height.
 * [bulb] is where a lamp shines from. [flames] are the tips of its wicks, [flame] how tall a flame is. [face] is the middle of a
 * clock's face and its radius as a part of the width.
 */
class Ornament(val name: String, val group: String, val picture: Int, val w: Float, val h: Float, val bulb: Offset? = null, val flames: List<Offset> = emptyList(), val flame: Float = 0f, val face: Triple<Float, Float, Float>? = null, val file: String? = null) {
    /** What its picture is called among the pictures. */
    val art get() = file ?: "res$picture"
    val lights get() = bulb != null || flames.isNotEmpty()
    val source get() = bulb ?: flames.firstOrNull()?.let { f -> Offset(flames.map { it.x }.average().toFloat(), f.y - flame * .4f) } ?: Offset(.5f, .5f)
}

private fun of(name: String, group: String, picture: Int, h: Float, ratio: Float, bulb: Offset? = null, flames: List<Offset> = emptyList(), flame: Float = 0f, face: Triple<Float, Float, Float>? = null) = Ornament(name, group, picture, h * ratio, h, bulb, flames, flame, face)
val ORNAMENTS_GROUPS = listOf("Lights", "Figurines", "Plants", "Pots", "Clocks", "Other")

/** All ornaments there are, with the ones the reader has made. */
val THINGS: Map<String, Ornament> get() = Own.whole ?: SHIPPED
internal val SHIPPED: Map<String, Ornament> = linkedMapOf(
    "lamp" to Ornament("Mushroom lamp", "Lights", R.drawable.lamp, 109f, 117.33f, Offset(.5f, 0.282f)),
    "globe" to Ornament("Ball lamp", "Lights", R.drawable.globe, 83f, 74.33f, Offset(.5f, 0.429f)),
    "diya" to of("Diya", "Lights", R.drawable.o_diya, 38f, 2.421f, flames = listOf(Offset(.948f, .058f)), flame = .68f),
    "candle" to of("Candle", "Lights", R.drawable.o_candle, 74f, 1.212f, flames = listOf(Offset(.431f, .014f)), flame = .34f),
    "candles" to of("Three candles", "Lights", R.drawable.o_candles, 88f, 1.236f, flames = listOf(Offset(.271f, .313f), Offset(.531f, .017f), Offset(.770f, .527f)), flame = .23f),
    "lantern" to of("Lantern", "Lights", R.drawable.o_lantern, 132f, .631f, flames = listOf(Offset(.5f, .691f)), flame = .15f),
    "tulips" to Ornament("Tulips", "Plants", R.drawable.tulips, 70f, 124.33f), "peony" to Ornament("Peonies", "Plants", R.drawable.peony, 80f, 110.67f),
    "pot" to Ornament("Aloe", "Plants", R.drawable.pot, 111f, 101.33f), "urn" to Ornament("Jade branches", "Plants", R.drawable.urn, 116f, 108.15f),
    "cactus" to of("Cactus", "Plants", R.drawable.o_cactus, 112f, .623f), "snake" to of("Snake plant", "Plants", R.drawable.o_snake, 136f, .510f),
    "rubber" to of("Rubber plant", "Plants", R.drawable.o_rubber, 152f, .622f), "fern" to of("Fern", "Plants", R.drawable.o_fern, 108f, 1.025f),
    "bonsai" to of("Bonsai", "Plants", R.drawable.o_bonsai, 112f, 1.157f), "succulent" to of("Succulent", "Plants", R.drawable.o_succulent, 74f, 1.319f),
    "vase" to Ornament("Blue vase", "Pots", R.drawable.vase, 73f, 90.67f), "brass" to Ornament("Brass vase", "Pots", R.drawable.brass, 43f, 107.67f), "bowl" to Ornament("Wooden bowl", "Pots", R.drawable.bowl, 94f, 35.80f),
    "amphora" to of("Clay jug", "Pots", R.drawable.o_amphora, 128f, .668f), "ginger" to of("Porcelain jar", "Pots", R.drawable.o_ginger, 112f, .673f),
    "alarm" to of("Alarm clock", "Clocks", R.drawable.o_alarm, 92f, .750f, face = Triple(.5f, .563f, .411f)), "mantel" to of("Mantel clock", "Clocks", R.drawable.o_mantel, 104f, .963f, face = Triple(.5f, .534f, .289f)),
    "hourglass" to of("Hourglass", "Clocks", R.drawable.o_hourglass, 98f, .605f),
    "mug" to of("Mug", "Other", R.drawable.o_mug, 48f, 1.399f), "stones" to of("Stones", "Other", R.drawable.o_stones, 68f, 1.160f),
)

/** The picture of an ornament with what is alive in it: a bulb that lights up, flames, and the hands of a clock. [on] runs from 0 to 1. */
@Composable
fun Figure(o: Ornament, on: Float, modifier: Modifier = Modifier) = key(o.art) {
    val look = LocalLook.current; val img = picture(o.art) { ornament(o, 640) }
    if (img != null) Box(modifier) {
        val night = if (look.isNight) look.washed(look.lit(Color(0xFFD6D6DA)), .26f) else Color.White; val off = if (o.lights) lerp(night, Color(.80f, .80f, .86f), .4f) else night
        val tone = lerp(off, Color.White, on.coerceIn(0f, 1f))
        Image(img, null, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = if (o.lights || look.night > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
            drawContent(); fromAbove(look, BlendMode.SrcAtop, 1 - on)
            if (o.lights && on > 0f) { // the light inside shows through the shade, the wax or the panes
                val c = Offset(size.width * o.source.x, size.height * (if (o.bulb != null) o.source.y else o.flames.minOf { it.y } + .05f)); val r = if (o.bulb != null) size.minDimension * .62f else size.height * .55f
                drawRect(Brush.radialGradient(0f to Color(0xFFFFF6D8).copy(alpha = .95f * on), .35f to Color(0xFFFFDC96).copy(alpha = .62f * on), 1f to Color(0xFFFFB45A).copy(alpha = 0f), center = c, radius = r), blendMode = BlendMode.SrcAtop)
            }
        }, contentScale = ContentScale.Fit, colorFilter = if (tone == Color.White) null else ColorFilter.tint(tone, BlendMode.Modulate))
        if (o.flames.isNotEmpty() && on > 0f) {
            val t by rememberInfiniteTransition(label = "flame").animateFloat(0f, 62.832f, infiniteRepeatable(tween(12_000, easing = LinearEasing)), label = "flicker")
            Canvas(Modifier.fillMaxSize()) { o.flames.forEachIndexed { i, f -> flame(Offset(size.width * f.x, size.height * f.y), size.height * o.flame * on, t, i * 2.1f) } }
        }
        o.face?.let { f -> Hands(f, Modifier.fillMaxSize()) }
    }
}

private fun DrawScope.flame(tip: Offset, h: Float, t: Float, shift: Float) {
    // two waves that each fit a whole number of times into the loop, so that it has no seam
    val sway = (sin(t * 1.3f + shift) + .6f * sin(t * 2.9f + shift * 2)) * h * .045f; val tall = h * (1 + .06f * sin(t * 2.3f + shift) + .04f * sin(t * 5.1f + shift))
    fun drop(k: Float, up: Float): Path { val w = h * .235f * k; val top = tall * k; val x = tip.x; val y = tip.y + h * .06f - up; return Path().apply { moveTo(x + sway * 1.6f * k, y - top); cubicTo(x + sway + w * .35f, y - top * .66f, x + w, y - top * .42f, x + w * .82f, y - top * .17f); cubicTo(x + w * .6f, y + h * .01f, x - w * .6f, y + h * .01f, x - w * .82f, y - top * .17f); cubicTo(x - w, y - top * .42f, x + sway - w * .35f, y - top * .66f, x + sway * 1.6f * k, y - top); close() } }
    val mid = Offset(tip.x, tip.y - h * .42f); drawCircle(Brush.radialGradient(listOf(Color(0x99FFC46A), Color(0x33FFA040), Color.Transparent), mid, h * 1.15f), h * 1.15f, mid)
    drawPath(drop(1f, 0f), Brush.verticalGradient(listOf(Color(0xFFFF8A1E).copy(alpha = .75f), Color(0xFFFFB02E), Color(0xFFFFC95A), Color(0xFF5E8BFF).copy(alpha = .75f)), tip.y - tall, tip.y + h * .05f))
    drawPath(drop(.68f, h * .02f), Brush.verticalGradient(listOf(Color(0xFFFFD35A), Color(0xFFFFF3C4), Color(0xFFFFF9E6), Color(0xFFFFE9A8).copy(alpha = .4f)), tip.y - tall * .7f, tip.y))
}

/** The real time, with a second hand that ticks. */
@Composable
private fun Hands(f: Triple<Float, Float, Float>, modifier: Modifier) {
    var now by remember { mutableStateOf(LocalTime.now()) }; val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { now = LocalTime.now(); delay(1000L - now.nano / 1_000_000) } } }
    Canvas(modifier) {
        val c = Offset(size.width * f.first, size.height * f.second); val r = size.width * f.third; val ink = Color(0xFF2B2230); val s = now.second; val m = now.minute + s / 60f; val h = now.hour % 12 + m / 60f
        fun hand(turn: Float, long: Float, wide: Float, color: Color) { rotate(turn, c + Offset(r * .02f, r * .035f)) { drawLine(Color.Black.copy(alpha = .20f), c + Offset(r * .02f, r * .035f + r * .12f), c + Offset(r * .02f, r * .035f - r * long), r * wide, StrokeCap.Round) }; rotate(turn, c) { drawLine(color, c + Offset(0f, r * .12f), c - Offset(0f, r * long), r * wide, StrokeCap.Round) } }
        hand(h * 30, .48f, .085f, ink); hand(m * 6, .74f, .06f, ink); hand(s * 6f, .80f, .025f, Color(0xFFE5482F)); drawCircle(Color(0xFFE5482F), r * .06f, c); drawCircle(Color.White.copy(alpha = .6f), r * .02f, c - Offset(r * .015f, r * .015f))
    }
}

/** The light a lit lamp throws. [over] is the part that falls on the books beside it; the rest lies on the wall behind. */
fun DrawScope.lampLight(at: Offset, reach: Float, on: Float, look: Look, over: Boolean) {
    val warm = Color(0xFFFFB061); val k = on * lerpf(.58f, if (look.dim) .62f else 1f, look.night)
    if (over) drawCircle(Brush.radialGradient(0f to warm.copy(alpha = .34f * k), .45f to warm.copy(alpha = .13f * k), 1f to Color.Transparent, center = at, radius = reach * .8f), reach * .8f, at, blendMode = BlendMode.Plus)
    else drawCircle(Brush.radialGradient(0f to Color(0xFFFFE0A6).copy(alpha = .95f * k), .22f to Color(0xFFFFC679).copy(alpha = .66f * k), .55f to warm.copy(alpha = .26f * k), 1f to Color.Transparent, center = at, radius = reach), reach, at)
}
private fun lerpf(a: Float, b: Float, t: Float) = a + (b - a) * t
