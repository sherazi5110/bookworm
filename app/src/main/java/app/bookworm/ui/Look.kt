package app.bookworm.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.bookworm.R

/**
 * The colour of buttons, titles and everything chosen. [button] has white words on it; [text] is for words on the wall; [soft] lies behind something chosen.
 * The last three are the same for the night, where words are pale and what is chosen is dark.
 */
@Immutable
class Accent(val name: String, val button: Color, val text: Color, val soft: Color, val buttonDark: Color, val textDark: Color, val softDark: Color)
private fun accent(name: String, button: Long, text: Long, soft: Long) = Accent(name, Color(button), Color(text), Color(soft), lerp(Color(button), Color.White, .03f), lerp(Color(soft), Color(button), .14f), lerp(Color(text), Color(0xFF141116), .48f))

/** The colours there are to choose from. The room itself is a pale grey by day and nearly black at night. */
val ACCENTS = listOf(Accent("Rose", Color(0xFFCF2547), Color(0xFFB81E3D), Color(0xFFF7CDD7), Color(0xFFC4304E), Color(0xFFFFB3B8), Color(0xFF6A2838)),
    accent("Orange", 0xFFB9480E, 0xFFA03C08, 0xFFFAD9C6), accent("Gold", 0xFF8A6200, 0xFF765300, 0xFFF3E2B5), accent("Green", 0xFF1F7A43, 0xFF196537, 0xFFCDEBD7), accent("Teal", 0xFF0F7278, 0xFF0B5F64, 0xFFC6E9EA),
    accent("Blue", 0xFF2460C8, 0xFF1D4FA8, 0xFFD2E0FA), accent("Violet", 0xFF7443C4, 0xFF6236A9, 0xFFE3D7F8), accent("Grey", 0xFF565B69, 0xFF474B57, 0xFFDCDEE5))
/** A colour of the reader's own, made as light or dark as each use needs to stay easy to read. */
fun ownAccent(day: Color, night: Color = day): Accent {
    fun shade(c: Color, want: Float, over: Boolean): Color { val h = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), h); val l = c.luminance(); if (if (over) l <= want else l >= want) return c
        var lo = 0f; var hi = 1f; repeat(16) { val m = (lo + hi) / 2; if (Color.hsl(h[0], h[1], m).luminance() < want) lo = m else hi = m }; return Color.hsl(h[0], h[1], (lo + hi) / 2) }
    return Accent("Your own", shade(day, .17f, true), shade(day, .125f, true), lerp(day, Color.White, .78f), shade(night, .16f, true), shade(lerp(night, Color.White, .45f), .5f, false), lerp(shade(night, .12f, true), Color(0xFF141116), .48f))
}

/** The app's colours: greys for the room and its glass, and one [accent]. [dim] turns the lights right down, for screens whose black pixels are switched off. [strip] is the colour of the light under the shelves at night, white if there is none, and [power] how bright it is. [edges] is how brightly the rims of the glass shine; [plain]: there is no glass, only flat shapes. The light can have a [second] colour, which the first one melts into, or which it takes [turns] with from shelf to shelf. */
@Immutable
class Look(val night: Float, val accent: Accent = ACCENTS[0], val dim: Boolean = false, val strip: Color? = null, val power: Float = 1f, val edges: Float = 1f, val second: Color? = null, val turns: Boolean = false, val plain: Boolean = false, private val firm: Boolean = false) {
    /** The same room at another time of day. */
    fun at(night: Float) = Look(night, accent, dim, strip, power, edges, second, turns, plain, firm)
    /** Something that keeps its own colour whatever has been chosen for the buttons. */
    fun mix(a: Color, b: Color) = lerp(a, b, night)
    /** How brightly the lamps and the strips under the shelves burn. */
    val lamps = (if (dim) 1f - .75f * night else 1f) * (1 + (power - 1) * night)
    /** The light under the shelves: the strip itself, which is nearly white, and what it throws on the wall. */
    val beam = lerp(Color.White, strip?.let { lerp(it, Color.White, .48f) } ?: Color(0xFFFFFAF2), night)
    val wash = lerp(Color(0xFFAEB4C0), strip ?: Color(0xFFB9BCC4), night)  // a pale wall can hardly be lit any brighter, so by day the wash is a soft shade with the bright strip in it
    private fun pure(c: Color) = floatArrayOf(c.red, c.green, c.blue).also { for (i in 0..2) it[i] = Math.pow(it[i].toDouble(), 2.2).toFloat() }
    private val near = pure(strip ?: Color(0xFFFFF4E4)); private val far = second?.let { pure(it) }
    private val burn = Math.pow((lamps * (if (strip == null) .82f else 1f)).toDouble().coerceAtLeast(.0), 1.6).toFloat() * 1.7f
    /** The first colour melts into the second one further from the strip. */
    val melts = far != null && !turns
    /**
     * What an eye sees where [much] of the night light under the shelves falls: next to the strip it is so bright that it turns pale, further off it keeps
     * its full colour and only gets darker, the way real light does. The colour is as see-through as it is dark, so it can be laid over anything.
     * [wide] is how much of the second colour falls there too, if the first one melts into it. [above]: it comes from the shelf above, which may have the other colour.
     */
    fun light(much: Float, wide: Float = 0f, above: Boolean = false): Color {
        val a = if (above && turns && far != null) far else near; val b = if (melts) far else null
        val c = burn
        fun see(i: Int): Float { return Math.pow(1.0 - kotlin.math.exp(-((a[i] * much + (b?.get(i) ?: 0f) * wide) * c).toDouble()), 1 / 2.2).toFloat() }
        val r = see(0); val g = see(1); val bl = see(2); val k = maxOf(r, g, bl); return if (k < .002f) Color.Transparent else Color(r / k, g / k, bl / k, k * night)
    }
    /** The same room as the [n]th shelf from the top is lit. */
    fun shelf(n: Int): Look = if (turns && second != null && n % 2 == 1) Look(night, accent, dim, second, power, edges, strip ?: Color(0xFFFFF4E4), true, plain, firm) else this
    /** [c] with some of that light on it. */
    fun washed(c: Color, k: Float): Color { val s = strip ?: return c; val m = lerp(Color.White, lerp(s, Color.White, .12f), k * night * lamps.coerceIn(0f, 1f)); return Color(c.red * m.red, c.green * m.green, c.blue * m.blue, c.alpha) }
    private fun c(a: Long, b: Long) = lerp(Color(a), Color(b), night)
    private fun low(c: Color) = if (dim) lerp(c, lerp(c, Color.Black, .34f), night) else c
    val wall = lerp(Color(0xFFE8E9EC), if (dim) Color.Black else Color(0xFF0C0A0E), night)
    val text = c(0xFF1B1C22, 0xFFF6F2F4)
    val soft = if (firm) c(0xFF2E313B, 0xFFE6DFE4) else c(0xFF565A67, 0xFFB9B1B8)
    val title = lerp(accent.text, accent.textDark, night)
    /** Solid panels, and what lies on them to be pressed. */
    val panel = low(c(0xFFFCFCFD, 0xFF1B181E))
    val glass get() = panel
    val chip = low(c(0xFFDEDFE5, 0xFF2D2931))
    val chipOn = lerp(accent.soft, accent.softDark, night)
    val button = lerp(accent.button, accent.buttonDark, night)
    val onButton = Color.White
    val side get() = button
    val line = if (firm) c(0xFF9599A6, 0xFF7A7380) else c(0xFFD3D5DC, 0xFF37323B)
    val track get() = line
    val off = Color(0xFF8A8E9B)
    val bar1 get() = button
    val bar2 get() = button
    val glow = lerp(lerp(accent.button, Color.White, .45f), accent.buttonDark, night)
    /** The colour that gathers where the light of the shelves falls into other glass. */
    val pool = strip?.let { lerp(glow, it, night) } ?: glow
    val shadow = c(0xFF4C525E, 0xFF000000)
    /** What panels throw on the wall. */
    val fall = lerp(Color(0x29282E42), Color(0x8C000000), night)
    val scrim = Color(0x750E0C14)
    val solid get() = wall
    /** The edge of a thin glass shelf. */
    val rail = c(0xFF8FCFC6, 0xFF6B5560)
    /** What the night does to the things in the room: they lose a little light, and keep their own colour. */
    fun lit(c: Color): Color { val g = c.red * .213f + c.green * .715f + c.blue * .072f; return lerp(c, Color(g, g, g), .8f).let { if (dim) lerp(it, Color.Black, .28f) else it } }
    /** How much of the lamp the curved rim of a pane catches. On a black wall a little is plenty. */
    val gleam = (1 - .70f * night) * edges
    val isNight get() = night > .5f
}
val LocalLook = staticCompositionLocalOf { Look(0f) }

object Type {
    val figtree = FontFamily(Font(R.font.figtree_regular), Font(R.font.figtree_medium, FontWeight.Medium), Font(R.font.figtree_semibold, FontWeight.SemiBold), Font(R.font.figtree_bold, FontWeight.Bold))
    val head = FontFamily(Font(R.font.schibsted_bold, FontWeight.Bold))
    val serif = FontFamily(Font(R.font.crimson_regular), Font(R.font.crimson_bold, FontWeight.Bold))
}

@Composable
fun Words(
    text: String, size: TextUnit = 16.sp, modifier: Modifier = Modifier, color: Color = LocalLook.current.text,
    weight: FontWeight = FontWeight.Normal, font: FontFamily = Type.figtree, align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE, height: TextUnit = 1.35.em,
) = BasicText(text, modifier, TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = font, textAlign = align, textDirection = androidx.compose.ui.text.style.TextDirection.Content, lineHeight = height), overflow = TextOverflow.Ellipsis, maxLines = lines)

@Composable
fun Heading(text: String, size: TextUnit, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE, color: Color = LocalLook.current.title) =
    BasicText(text, modifier, TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Bold, fontFamily = Type.head, textAlign = align, textDirection = androidx.compose.ui.text.style.TextDirection.Content, lineHeight = 1.08.em, letterSpacing = (-.025).em), overflow = TextOverflow.Ellipsis, maxLines = lines)

/** The name of a part of a page. */
@Composable
fun Part(text: String, modifier: Modifier = Modifier) = Heading(text, 21.sp, modifier, lines = 1, color = LocalLook.current.text)
