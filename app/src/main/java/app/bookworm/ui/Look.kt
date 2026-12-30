package app.bookworm.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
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

/** A colour for buttons and titles: each of them is turned [turn] degrees round the colour circle, keeping how light it is. */
@Immutable
class Tint(val name: String, private val turn: Float, private val strength: Float = 1f) {
    val matrix: ColorMatrix? = if (turn == 0f && strength == 1f) null else {
        val a = Math.toRadians(turn.toDouble()); val c = kotlin.math.cos(a).toFloat(); val s = kotlin.math.sin(a).toFloat()
        ColorMatrix(floatArrayOf(
            .213f + c * .787f - s * .213f, .715f - c * .715f - s * .715f, .072f - c * .072f + s * .928f, 0f, 0f,
            .213f - c * .213f + s * .143f, .715f + c * .285f + s * .140f, .072f - c * .072f - s * .283f, 0f, 0f,
            .213f - c * .213f - s * .787f, .715f - c * .715f + s * .715f, .072f + c * .928f + s * .072f, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
        )).apply { val m = ColorMatrix().apply { setToSaturation(strength) }; timesAssign(m) }
    }
    fun of(c: Color): Color { val m = matrix ?: return c
        fun row(i: Int) = (m[i, 0] * c.red + m[i, 1] * c.green + m[i, 2] * c.blue).coerceIn(0f, 1f)
        return Color(row(0), row(1), row(2), c.alpha) }
}

/** Buttons and titles start as blue by day and as amber at night. The room itself is a pale grey by day and black at night. */
val DAYS = listOf(Tint("Sky blue", 0f), Tint("Lilac", 48f, 1.05f), Tint("Rose", 118f, 1.05f), Tint("Peach", 168f, 1.05f), Tint("Sand", 195f, .8f), Tint("Mint", 300f, 1.05f), Tint("Pearl", 0f, .12f))
val NIGHTS = listOf(Tint("Amber", 0f), Tint("Purple", 248f, 1.15f), Tint("Midnight blue", 192f, 1.1f), Tint("Forest", 118f, .9f), Tint("Wine", 322f, 1.15f), Tint("Teal", 155f, .95f), Tint("Graphite", 0f, .1f))

/** The app's colours: greys for the room and its glass, and one colour for buttons and titles. [dim] turns the lights right down, for screens whose black pixels are switched off. [strip] is the colour of the light under the shelves at night, white if there is none, and [power] how bright it is. */
@Immutable
class Look(val night: Float, val day: Tint = DAYS[0], val dark: Tint = NIGHTS[0], val dim: Boolean = false, val strip: Color? = null, val power: Float = 1f) {
    /** The same room at another time of day. */
    fun at(night: Float) = Look(night, day, dark, dim, strip, power)
    /** Something that keeps its own colour whatever has been chosen for the buttons. */
    fun mix(a: Color, b: Color) = lerp(a, b, night)
    /** How brightly the lamps and the strips under the shelves burn. */
    val lamps = (if (dim) 1f - .75f * night else 1f) * (1 + (power - 1) * night)
    /** The light under the shelves: the strip itself, which is nearly white, and what it throws on the wall. */
    val beam = lerp(Color.White, strip?.let { lerp(it, Color.White, .48f) } ?: Color(0xFFFFFAF2), night)
    val wash = lerp(Color(0xFFAEB4C0), strip ?: Color(0xFFB9BCC4), night)  // a pale wall can hardly be lit any brighter, so by day the wash is a soft shade with the bright strip in it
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
