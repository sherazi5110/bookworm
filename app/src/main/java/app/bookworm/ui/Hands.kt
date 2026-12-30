package app.bookworm.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import app.bookworm.R
import app.bookworm.data.Script

/** Book faces for writing the Latin fonts do not hold: Amiri for Arabic and Persian, Noto Nastaliq for Urdu. */
object Hands {
    val NAMES = listOf("Automatic", "Naskh", "Nastaliq", "Alvi")
    private val made = HashMap<Pair<Int, Int>, Typeface>()

    /** [latin] first, then the right Arabic hand for [text], then whatever the device has. */
    @Synchronized fun face(context: Context, latin: Int, text: CharSequence, bold: Boolean, hand: Int = 0): Typeface {
        if (hand == 3) alvi(context, latin)?.let { return it }
        val hand = if (hangs(text, hand)) (if (bold) R.font.nastaliq_bold else R.font.nastaliq) else if (bold) R.font.amiri_bold else R.font.amiri
        fun family(id: Int) = FontFamily.Builder(Font.Builder(context.resources, id).build()).build()
        return made.getOrPut(latin to hand) { Typeface.CustomFallbackBuilder(family(latin)).addCustomFallback(family(hand)).setSystemFallback("serif").build() }
    }

    /** Whether [text] is set in Nastaliq: by itself for Urdu, or as the reader has chosen. */
    fun hangs(text: CharSequence, hand: Int) = if (hand == 0) Script.urdu(text) else hand > 1

    private fun alvi(context: Context, latin: Int): Typeface? = made[latin to 0] ?: try {
        Typeface.CustomFallbackBuilder(FontFamily.Builder(Font.Builder(context.resources, latin).build()).build()).addCustomFallback(FontFamily.Builder(Font.Builder(context.assets, "personal-fonts/Alvi Nastaleeq.ttf").build()).build()).setSystemFallback("serif").build().also { made[latin to 0] = it }
    } catch (_: java.io.IOException) { null }

    /** How much room a line needs, as a part of the letters' size. Nastaliq hangs from upper right to lower left. */
    fun leading(text: CharSequence) = if (!Script.arabic(text)) 1.04f else if (Script.urdu(text)) 1.9f else 1.35f
}
