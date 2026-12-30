package app.bookworm.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.res.ResourcesCompat
import app.bookworm.R
import java.io.File

class CoverFont(val id: String, val name: String)

/**
 * Fonts for covers: those that come with the app, those in assets/personal-fonts (licensed for personal use only, so take
 * that folder out before the app is given to anyone else), and any the reader adds.
 */
class Fonts(private val context: Context) {
    private val dir = File(context.filesDir, "fonts").apply { mkdirs() }
    private val faces = HashMap<String, Typeface?>(); private val gaps = HashMap<String, Set<Char>>()
    private val shipped = listOf("abril" to "Abril Fatface", "oswald" to "Oswald", "crimson" to "Crimson Pro", "schibsted" to "Schibsted Grotesk", "figtree" to "Figtree")
    private val nice = mapOf("PlazapersonaluseBold-d91XR" to "Plaza", "TexasCrustPersonalUseReg-w1nrw" to "Texas Crust")

    fun all(): List<CoverFont> = shipped.map { CoverFont(it.first, it.second) } +
        (context.assets.list("personal-fonts") ?: emptyArray()).filter(::isFont).map { CoverFont("personal/$it", it.substringBeforeLast('.').let { n -> nice[n] ?: n }) }.sortedBy { it.name } +
        (dir.list() ?: emptyArray()).filter(::isFont).map { CoverFont("own/$it", it.substringBeforeLast('.').replace('_', ' ')) }.sortedBy { it.name }

    /** After a backup is put back there may be new files under old names. */
    @Synchronized fun refresh() { faces.clear(); gaps.clear(); inside.clear() }

    private fun isFont(n: String) = n.endsWith(".ttf", true) || n.endsWith(".otf", true)

    private val inside = HashMap<String, Set<Int>>()

    /** Whether the font itself holds every letter of [s]. Android quietly borrows letters from other fonts, so its own answer is no help. */
    @Synchronized fun writes(id: String, s: String): Boolean {
        val has = inside.getOrPut(id) {
            try { when { id.startsWith("personal/") -> context.assets.open("personal-fonts/" + id.substringAfter('/')).use { it.readBytes() }; id.startsWith("own/") -> File(dir, id.substringAfter('/')).readBytes(); else -> null }?.let(::letters) ?: emptySet() } catch (_: java.io.IOException) { emptySet() } catch (_: RuntimeException) { emptySet() }
        }
        return s.all { !it.isLetter() || it.code in has }
    }

    /** Reads a font file's table of characters (cmap, formats 4 and 12). */
    private fun letters(f: ByteArray): Set<Int> {
        val b = java.nio.ByteBuffer.wrap(f); val out = HashSet<Int>()
        fun u(i: Int) = b.getShort(i).toInt() and 0xFFFF
        val cmap = (0 until u(4)).map { 12 + it * 16 }.firstOrNull { String(f, it, 4, Charsets.ISO_8859_1) == "cmap" }?.let { b.getInt(it + 8) } ?: return out
        for (n in 0 until u(cmap + 2)) {
            if (u(cmap + 4 + n * 8) !in listOf(0, 3)) continue; val t = cmap + b.getInt(cmap + 8 + n * 8)
            when (u(t)) {
                4 -> { val c = u(t + 6); for (i in 0 until c step 2) { val end = u(t + 14 + i); val start = u(t + 16 + c + i); if (start != 0xFFFF) out += start..end } }
                12 -> for (g in 0 until b.getInt(t + 12).coerceAtMost(5000)) { val a = b.getInt(t + 16 + g * 12); if (a < 0x10000) out += a..b.getInt(t + 20 + g * 12).coerceAtMost(0xFFFF) }
            }
        }
        return out
    }

    @Synchronized fun face(id: String): Typeface = faces.getOrPut(id) {
        try {
            when {
                id.startsWith("personal/") -> Typeface.createFromAsset(context.assets, "personal-fonts/" + id.substringAfter('/'))
                id.startsWith("own/") -> File(dir, id.substringAfter('/')).takeIf { it.exists() }?.let(Typeface::createFromFile)
                else -> ResourcesCompat.getFont(context, when (id) { "oswald" -> R.font.oswald; "crimson" -> R.font.crimson_bold; "schibsted" -> R.font.schibsted_bold; "figtree" -> R.font.figtree_bold; else -> R.font.abril })
            }
        } catch (_: RuntimeException) { null }
    } ?: ResourcesCompat.getFont(context, R.font.abril)!!

    /**
     * Characters this font cannot write. Trial fonts often leave some out, or print the maker's advert in their place:
     * the very same drawing for several different characters gives those away.
     */
    @Synchronized fun missing(id: String): Set<Char> = gaps.getOrPut(id) {
        val p = Paint().apply { typeface = face(id); textSize = 200f }; val chars = ('!'..'~') + "éèàçöüñ’‘“”–—".toList(); val r = Rect()
        val seen = chars.filter { p.hasGlyph(it.toString()) }.groupBy { p.getTextBounds(it.toString(), 0, 1, r); listOf(p.measureText(it.toString()).toInt(), r.left, r.top, r.right, r.bottom) }
        val adverts = seen.filter { (k, v) -> v.size >= 4 && k[4] - k[2] > 60 }.values.flatten()
        val blank = seen.filter { (k, _) -> k[3] == k[1] }.values.flatten()
        val gone = chars.filter { !p.hasGlyph(it.toString()) || '/' in id && !writes(id, it.toString()) }.toSet() + adverts + blank
        // a font that hides most figures is not to be trusted with the rest
        if (gone.count { it in '0'..'9' } >= 4) gone + ('0'..'9') else gone
    }

    fun add(uri: Uri): CoverFont {
        val name = (context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "Font").replace('/', ' ')
        val out = File(dir, if (isFont(name)) name else "$name.ttf"); val tmp = File(context.cacheDir, "font")
        try {
            (context.contentResolver.openInputStream(uri) ?: throw IllegalArgumentException()).use { i -> tmp.outputStream().use { i.copyTo(it) } }
            val head = tmp.inputStream().use { s -> ByteArray(4).also { s.read(it) } }; val tag = String(head, Charsets.ISO_8859_1)
            if (tag != "OTTO" && tag != "true" && !head.contentEquals(byteArrayOf(0, 1, 0, 0))) throw IllegalArgumentException()
            Typeface.Builder(tmp).build() ?: throw IllegalArgumentException(); tmp.copyTo(out, true)
        } catch (e: Exception) { throw IllegalArgumentException("That is not a font Bookworm can use. Pick a TTF or OTF file.") } finally { tmp.delete() }
        synchronized(this) { faces.remove("own/${out.name}"); gaps.remove("own/${out.name}") }
        return CoverFont("own/${out.name}", out.nameWithoutExtension)
    }
}
