package app.bookworm.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
 * A colour for buttons and titles: each of them is turned [turn] degrees round the colour circle, keeping how light it is.
 * With a colour of its [own], they take its shade instead, as light or dark as it is itself, but never so much that words on them or in them are hard to read.
 */
@Immutable
class Tint(val name: String, private val turn: Float, private val strength: Float = 1f, private val own: Color? = null, private val night: Boolean = false) {
    private val hsl = own?.let { c -> val hi = maxOf(c.red, c.green, c.blue); val lo = minOf(c.red, c.green, c.blue); val d = hi - lo; val l = (hi + lo) / 2
        val h = if (d == 0f) 0f else when (hi) { c.red -> 60 * ((c.green - c.blue) / d); c.green -> 60 * ((c.blue - c.red) / d) + 120; else -> 60 * ((c.red - c.green) / d) + 240 }
        floatArrayOf((h + 360) % 360, if (d == 0f) 0f else (d / (1 - kotlin.math.abs(2 * l - 1)).coerceAtLeast(.01f)).coerceIn(0f, 1f)) }
    private val weight = own?.let { if (night) (it.luminance() / .62f).coerceIn(.42f, 1.15f) else (it.luminance() / .165f).coerceIn(.35f, 1.05f) } ?: 1f
    val matrix: ColorMatrix? = if (turn == 0f && strength == 1f) null else {
        val a = Math.toRadians(turn.toDouble()); val c = kotlin.math.cos(a).toFloat(); val s = kotlin.math.sin(a).toFloat()
        ColorMatrix(floatArrayOf(
            .213f + c * .787f - s * .213f, .715f - c * .715f - s * .715f, .072f - c * .072f + s * .928f, 0f, 0f,
            .213f - c * .213f + s * .143f, .715f + c * .285f + s * .140f, .072f - c * .072f - s * .283f, 0f, 0f,
            .213f - c * .213f - s * .787f, .715f - c * .715f + s * .715f, .072f + c * .928f + s * .072f, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
        )).apply { val m = ColorMatrix().apply { setToSaturation(strength) }; timesAssign(m) }
    }
    fun of(c: Color): Color {
        if (hsl != null) { val want = (c.luminance() * weight).coerceAtMost(.97f); var lo = 0f; var hi = 1f
            repeat(16) { val mid = (lo + hi) / 2; if (Color.hsl(hsl[0], hsl[1], mid).luminance() < want) lo = mid else hi = mid }
            return Color.hsl(hsl[0], hsl[1], (lo + hi) / 2, c.alpha) }
        val m = matrix ?: return c
        fun row(i: Int) = (m[i, 0] * c.red + m[i, 1] * c.green + m[i, 2] * c.blue).coerceIn(0f, 1f)
        return Color(row(0), row(1), row(2), c.alpha) }
}

/** Buttons and titles start as blue by day and as amber at night. The room itself is a pale grey by day and black at night. */
val DAYS = listOf(Tint("Sky blue", 0f), Tint("Lilac", 48f, 1.05f), Tint("Rose", 118f, 1.05f), Tint("Peach", 168f, 1.05f), Tint("Sand", 195f, .8f), Tint("Mint", 300f, 1.05f), Tint("Pearl", 0f, .12f)) + listOf("Cherry" to 0xFFD62839, "Burgundy" to 0xFF8C1C3A, "Coral" to 0xFFF0604D, "Orange" to 0xFFF26A1B, "Gold" to 0xFFC98A00, "Olive" to 0xFF7A8B1E, "Leaf" to 0xFF2E9E44, "Emerald" to 0xFF0B8F6A, "Lagoon" to 0xFF0E8C99, "Ocean" to 0xFF0077B6, "Navy" to 0xFF1F3A8A, "Indigo" to 0xFF4B3FD1,
    "Violet" to 0xFF8A2BE2, "Magenta" to 0xFFC81FA8, "Hot pink" to 0xFFF02E7E, "Chocolate" to 0xFF7B4A2D, "Ink" to 0xFF2B2F38).map { (n, c) -> ownTint(Color(c), false, n) }
val NIGHTS = listOf(Tint("Amber", 0f), Tint("Purple", 248f, 1.15f), Tint("Midnight blue", 192f, 1.1f), Tint("Forest", 118f, .9f), Tint("Wine", 322f, 1.15f), Tint("Teal", 155f, .95f), Tint("Graphite", 0f, .1f)) + listOf("Red" to 0xFFFF4438, "Coral" to 0xFFFF7F66, "Orange" to 0xFFFF8A1F, "Gold" to 0xFFFFC83D, "Lemon" to 0xFFFFE94A, "Lime" to 0xFFB6F23C, "Green" to 0xFF4BE06A, "Mint" to 0xFF7DF2C0, "Turquoise" to 0xFF2FE3D3, "Ice" to 0xFF8FE6FF, "Sky" to 0xFF4FB4FF, "Electric blue" to 0xFF5B86FF,
    "Lavender" to 0xFFB9A6FF, "Violet" to 0xFFA35BFF, "Magenta" to 0xFFFF5BE0, "Hot pink" to 0xFFFF5C9E, "Copper" to 0xFFD98A5B, "White" to 0xFFF4F5F8).map { (n, c) -> ownTint(Color(c), true, n) }
/** Buttons and titles in any colour at all. */
fun ownTint(c: Color, night: Boolean, name: String = "Your own") = Tint(name, 0f, 1f, c, night)

/** The app's colours: greys for the room and its glass, and one colour for buttons and titles. [dim] turns the lights right down, for screens whose black pixels are switched off. [strip] is the colour of the light under the shelves at night, white if there is none, and [power] how bright it is. [edges] is how brightly the rims of the glass shine. The light can have a [second] colour, which the first one melts into, or which it takes [turns] with from shelf to shelf. */
@Immutable
class Look(val night: Float, val day: Tint = DAYS[0], val dark: Tint = NIGHTS[0], val dim: Boolean = false, val strip: Color? = null, val power: Float = 1f, val edges: Float = 1f, val second: Color? = null, val turns: Boolean = false) {
    /** The same room at another time of day. */
    fun at(night: Float) = Look(night, day, dark, dim, strip, power, edges, second, turns)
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
    fun shelf(n: Int): Look = if (turns && second != null && n % 2 == 1) Look(night, day, dark, dim, second, power, edges, strip ?: Color(0xFFFFF4E4), true) else this
    /** [c] with some of that light on it. */
    fun washed(c: Color, k: Float): Color { val s = strip ?: return c; val m = lerp(Color.White, lerp(s, Color.White, .12f), k * night * lamps.coerceIn(0f, 1f)); return Color(c.red * m.red, c.green * m.green, c.blue * m.blue, c.alpha) }
    /** A strong blue, such as a switch that is on, in the chosen colour. */
    fun accent(blue: Color): Color = lerp(day.of(blue), if (dark === NIGHTS[0]) blue else dark.of(AMBER.of(blue)), night)
    private fun c(a: Long, b: Long) = lerp(Color(a), Color(b), night)
    /** For buttons and titles. */
    private fun own(a: Long, b: Long) = lerp(day.of(Color(a)), dark.of(Color(b)), night)
    val wall = c(0xFFE8E9EB, 0xFF000000)
    val text = c(0xFF1C1E23, 0xFFFFFFFF)
    val soft = c(0xFF595E68, 0xFFC9CBD1)
    val title = own(0xFF1E4FB4, 0xFFFFC98C)
    val glass = c(0x47FFFFFF, 0x3D25272C)
    val panel = c(0x8CFFFFFF, 0xB3131417)
    val chip = c(0x1F5B6578, 0x2EFFFFFF)
    val chipOn = own(0xAD7EB2FA, 0xE08A4E1C)
    val button = own(0xFF2F6BDC, 0xFFFFC078)
    val onButton = c(0xFFFFFFFF, 0xFF17120C)
    val side = own(0xFF5A93EA, 0xFFC8752E)
    val track = c(0x2B4A5262, 0x33FFFFFF)
    val bar1 = own(0xFF2F6BDC, 0xFFFF9D4D)
    val bar2 = own(0xFF8FC0FF, 0xFFFFDCA6)
    val glow = own(0xFF7AB2FF, 0xFFFFA654)
    /** The colour that gathers where the light of the shelves falls into other glass. */
    val pool = strip?.let { lerp(glow, it, night) } ?: glow
    val shadow = c(0xFF4C525E, 0xFF000000)
    val scrim = c(0x73656B76, 0x99050506)
    val solid = c(0xFFF3F4F6, 0xFF17181B)
    /** What the night does to the things in the room: they lose a little light, and keep their own colour. */
    fun lit(c: Color): Color { val g = c.red * .213f + c.green * .715f + c.blue * .072f; return lerp(c, Color(g, g, g), .8f).let { if (dim) lerp(it, Color.Black, .28f) else it } }
    /** How much of the lamp the curved rim of a pane catches. On a black wall a little is plenty. */
    val gleam = (1 - .70f * night) * edges
    val isNight get() = night > .5f
}
/** Turns blue into the amber that every night colour starts from. */
private val AMBER = Tint("", 173f)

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
