package app.bookworm.ui

import android.content.Context
import android.graphics.*
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.PathParser
import app.bookworm.R
import app.bookworm.data.Book
import app.bookworm.data.CoverStyle
import app.bookworm.data.Extra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

val LocalPictures = staticCompositionLocalOf<Pictures> { error("No pictures") }

/** What a book is bound in. [photo] is a real material with the cover printed on it, [surface] is only a texture that takes the book's colour. */
private class Binding(
    val photo: Int = 0, val surface: Int = 0, val strength: Float = 1f, val tint: Int = 0, val amount: Float = 0f,
    val gilt: Int = 0, val print: Int = 0, val label: Int = 0, val metal: Boolean = false, val worn: Boolean = false, val old: Boolean = false, val hue: Float = 0f,
)

private fun hex(s: String) = Color.parseColor(s)

private val BINDINGS = mapOf(
    "canvas" to Binding(surface = R.drawable.k_canvas, strength = .8f), "tweed" to Binding(surface = R.drawable.k_tweed, strength = .55f),
    "leather" to Binding(surface = R.drawable.k_hideg, tint = hex("#2c120a"), amount = .4f, gilt = hex("#e9c678"), worn = true),
    "aged" to Binding(surface = R.drawable.k_oldg, tint = hex("#7a5530"), amount = .4f, gilt = hex("#dfc08a"), worn = true, old = true),
    "board" to Binding(surface = R.drawable.t_card, tint = hex("#c19a66"), amount = .5f, worn = true),
    "hide" to Binding(R.drawable.k_hide, R.drawable.k_hideg, .35f, gilt = hex("#f0cf86")),
    "crack" to Binding(R.drawable.k_crack, R.drawable.k_canvas, .35f, gilt = hex("#e6cf9c"), worn = true),
    "parchment" to Binding(R.drawable.k_old, R.drawable.k_oldg, .35f, print = hex("#43210c"), worn = true, old = true),
    "kraft" to Binding(R.drawable.k_kraft, R.drawable.k_canvas, .35f, print = hex("#2e1c0e"), worn = true),
    "torn" to Binding(R.drawable.k_torn, R.drawable.k_canvas, .35f, print = hex("#2e1c0e")),
    "hard" to Binding(R.drawable.k_hard, R.drawable.k_canvas, .35f, print = hex("#38200f"), worn = true),
    "gold" to Binding(R.drawable.k_crinkle, print = hex("#3a2206"), metal = true), "foil" to Binding(R.drawable.k_weave, print = hex("#2c1a04"), metal = true),
    "silver" to Binding(R.drawable.k_silver, print = hex("#1b2130"), metal = true), "sparkle" to Binding(R.drawable.k_silver2, print = hex("#1b2130"), metal = true),
    "blue" to Binding(R.drawable.k_floral, R.drawable.k_canvas, .35f, label = hex("#1d3f66")),
    "rose" to Binding(R.drawable.k_floral, R.drawable.k_canvas, .35f, label = hex("#6b2140"), hue = 130f),
    "leaf" to Binding(R.drawable.k_floral, R.drawable.k_canvas, .35f, label = hex("#1f4a33"), hue = -62f),
)
/** Stamped on books that came without a cover picture. */
private val EMBLEMS = listOf("Compass", "Sun", "Leaf", "Crown", "Moon", "Diamond", "Key", "Star", "Scroll", "Ring")

/** The materials to choose from, with the names shown in the editor. */
val MATERIALS = listOf("canvas" to "Cloth", "tweed" to "Tweed", "leather" to "Leather", "hide" to "Rich leather", "crack" to "Cracked leather", "aged" to "Aged cloth", "board" to "Cardboard", "hard" to "Hardboard", "kraft" to "Brown paper", "parchment" to "Parchment", "torn" to "Torn paper", "gold" to "Gold leaf", "foil" to "Woven gold", "silver" to "Silver", "sparkle" to "Sparkle", "blue" to "Blue floral", "rose" to "Rose floral", "leaf" to "Green floral")

/** Ornaments stamped into a cover, drawn in a 100 by 100 box. */
val ORNAMENTS = mapOf(
    "Star" to "M50 4L62 37L97 38L69 59L79 93L50 73L21 93L31 59L3 38L38 37Z",
    "Sun" to "M50 30A20 20 0 1 1 49.900 30ZM47 22L50 3L53 22ZM47 78L50 97L53 78ZM22 47L3 50L22 53ZM78 47L97 50L78 53ZM28 24L18 14L32 20ZM24 28L14 18L20 32ZM72 24L82 14L68 20ZM76 28L86 18L80 32ZM28 76L18 86L32 80ZM24 72L14 82L20 68ZM72 76L82 86L68 80ZM76 72L86 82L80 68Z",
    "Moon" to "M66 8A44 44 0 1 0 92 66A36 36 0 1 1 66 8Z",
    "Heart" to "M50 90C10 62 4 40 10 25C18 8 40 8 50 26C60 8 82 8 90 25C96 40 90 62 50 90Z",
    "Crown" to "M10 78L4 28L28 50L50 14L72 50L96 28L90 78ZM10 84H90V92H10Z",
    "Diamond" to "M50 2L78 50L50 98L22 50ZM50 18L31 50L50 82L69 50ZM50 32L60 50L50 68L40 50Z",
    "Compass" to "M50 2L58 42L98 50L58 58L50 98L42 58L2 50L42 42ZM50 20A30 30 0 1 0 50.100 20ZM50 24A26 26 0 1 1 49.900 24Z",
    "Leaf" to "M50 98C48 80 48 72 49 62C26 62 14 46 12 22C34 24 48 36 50 54C52 30 64 14 88 6C92 34 78 54 52 60C51 72 51 82 53 98Z",
    "Key" to "M30 6A22 22 0 1 0 46 42L74 70L68 76L74 82L80 76L84 80L78 86L84 92L96 80L54 34A22 22 0 0 0 30 6ZM30 16A12 12 0 1 1 29.900 16Z",
    "Scroll" to "M2 50C10 30 30 30 36 44C40 54 28 62 22 54C28 56 32 50 28 46C20 40 10 46 12 56C16 72 40 68 50 50C60 32 84 28 88 44C90 54 80 60 72 54C68 50 72 44 78 46C72 38 60 46 64 56C70 70 90 70 98 50C94 78 66 82 54 62L50 70L46 62C34 82 6 78 2 50Z",
    "Frame" to "M4 0H96V1.500H4ZM4 98.500H96V100H4ZM2.500 0H4V100H2.500ZM96 0H97.500V100H96ZM8 4H92V4.800H8ZM8 95.200H92V96H8ZM7.200 4H8V96H7.200ZM92 4H92.800V96H92Z",
    "Ring" to "M50 3A47 47 0 1 0 50.100 3ZM50 9A41 41 0 1 1 49.900 9ZM50 13A37 37 0 1 0 50.100 13ZM50 15A35 35 0 1 1 49.900 15Z",
)

private val OWN = listOf("canvas", "leather", "tweed", "aged", "board")

/** Draws covers and spines once, off the main thread, and keeps them. */
class Pictures(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 5).coerceAtMost(160_000_000).toInt()) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount }
    private val sources = object : LruCache<Int, Bitmap>(24_000_000) { override fun sizeOf(k: Int, b: Bitmap) = b.byteCount }
    private val gate = Semaphore(3)
    val fonts = Fonts(context)

    /** Leather, foil and silver were photographed with the light on them. The glints are taken down, so that the relief stays and the shine goes. */
    private fun calm(id: Int, b: Bitmap): Bitmap {
        val metal = id == R.drawable.k_crinkle || id == R.drawable.k_weave || id == R.drawable.k_silver || id == R.drawable.k_silver2
        if (!metal && id != R.drawable.k_hideg && id != R.drawable.k_hide && id != R.drawable.k_oldg && id != R.drawable.k_tweed && id != R.drawable.k_canvas) return b
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); val top = if (metal) mean(b).first + 6 else if (id == R.drawable.k_hide) 120f else 142f; val keep = if (metal) .30f else .34f
        for (i in px.indices) { val q = px[i]; val l = Color.red(q) * .3f + Color.green(q) * .59f + Color.blue(q) * .11f; if (l > top) { val k = (top + (l - top) * keep) / l; px[i] = Color.argb(Color.alpha(q), (Color.red(q) * k).toInt(), (Color.green(q) * k).toInt(), (Color.blue(q) * k).toInt()) } }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
    private fun source(id: Int): Bitmap = synchronized(sources) { sources.get(id) } ?: calm(id, BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })).also { synchronized(sources) { sources.put(id, it) } }

    fun cached(key: String): Bitmap? = cache.get(key)
    /** The largest ready picture of the same thing in another size, to show until the right one is drawn. [start] is all of its name but the size. */
    fun like(start: String): Bitmap? = cache.snapshot().entries.filter { it.key.startsWith(start) }.maxByOrNull { it.value.width }?.value
    suspend fun make(key: String, draw: () -> Bitmap?): Bitmap? = cache.get(key) ?: withContext(Dispatchers.Default) { gate.withPermit { cache.get(key) ?: draw()?.also { it.prepareToDraw(); cache.put(key, it) } } }

    fun ornament(o: Ornament, width: Int): Bitmap? = if (o.file != null) BitmapFactory.decodeFile(o.file) else resource(o.picture, width)
    fun resource(id: Int, width: Int): Bitmap = source(id).let { if (it.width <= width) it else Bitmap.createScaledBitmap(it, width, (width.toFloat() * it.height / it.width).roundToInt(), true) }
    private val art by lazy { AwardArt(fonts.face("schibsted")) }
    fun award(a: app.bookworm.data.Award, width: Int): Bitmap = art.draw(a.n, a.big, a.small, width)

    private fun fit(b: Bitmap, w: Float, h: Float, along: Float): Matrix {
        val s = maxOf(w / b.width, h / b.height)
        return Matrix().apply { setScale(s, s); postTranslate((w - b.width * s) * along, (h - b.height * s) / 2) }
    }

    /** Lays a material over the whole cover. [grain] is how big its pattern is; smaller patterns repeat, mirrored so no seam shows. */
    private fun lay(c: Canvas, b: Bitmap, w: Float, h: Float, along: Float, grain: Float, p: Paint) {
        val m = fit(b, w, h, along); if (grain != 1f) m.postScale(grain, grain, w / 2, h / 2)
        p.shader = BitmapShader(b, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply { setLocalMatrix(m) }; c.drawRect(0f, 0f, w, h, p); p.shader = null
    }

    fun corner(n: Int): Bitmap = asset("corners/$n.webp")
    fun sticker(name: String): Bitmap = asset("stickers/$name.webp")
    private val assets = object : LruCache<String, Bitmap>(16_000_000) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount }
    private fun asset(path: String): Bitmap = assets.get(path) ?: context.assets.open(path).use(BitmapFactory::decodeStream).also { assets.put(path, it) }

    /** [spine] of 0 draws the front cover, anything else a spine that wide. */
    fun cover(book: Book, w: Int, h: Int, spine: Int = 0, style: CoverStyle? = book.style): Bitmap {
        val out = Bitmap.createBitmap(if (spine > 0) spine else w, h, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val W = out.width.toFloat(); val H = h.toFloat(); val seed = book.id.hashCode() and 0x7fffffff; val back = spine > 0; val st = style ?: CoverStyle()
        // the hinge of a book that opens from the right is on the right: its board, wear and metal are laid on turned round
        val turned = book.rtl && !back; fun board(f: () -> Unit) { if (turned) { c.save(); c.scale(-1f, 1f, W / 2, 0f); f(); c.restore() } else f() }
        c.clipPath(Path().apply { val r = H * .012f; addRoundRect(0f, 0f, W, H, (if (turned) floatArrayOf(r, r, r * .6f, r * .6f, r * .6f, r * .6f, r, r) else floatArrayOf(r * .6f, r * .6f, r, r, r, r, r * .6f, r * .6f)), Path.Direction.CW) })
        // a book keeps its own cover: a material is only a texture laid over it. Without a picture the material is the cover
        val picture = if (st.drawing) (st.photo ?: book.coverPath)?.let { BitmapFactory.decodeFile(it) } else null
        val m = BINDINGS[st.binding] ?: BINDINGS.getValue(if (picture != null) "canvas" else OWN[seed % OWN.size]); val flat = picture != null
        val letters = if (light(book.color)) hex("#1b1b22") else hex("#f7ecd2")
        val ground = st.color ?: book.color; val base = if (m.amount > 0 && !flat) mix(ground, m.tint, m.amount * if (st.color != null) .5f else 1f) else ground
        val name = st.title?.ifBlank { null } ?: book.title; val lines0 = wrap(name).split('\n')
        val own = if (st.color != null && light(st.color) == light(letters)) (if (light(st.color)) hex("#1b1b22") else hex("#f7ecd2")) else letters
        val auto = when { !flat && m.print != 0 && (st.color == null || light(st.color)) -> m.print; !flat && m.label != 0 -> m.label; !flat && m.gilt != 0 && (light(own) || m.photo != 0) -> m.gilt; else -> own }
        val ink = (if (back) st.sideInk ?: st.ink else st.ink) ?: auto; val font = (if (back) st.sideFont ?: st.font else st.font) ?: listOf("abril", "oswald", "crimson")[seed % 3]
        c.drawColor(if (picture != null) st.color ?: book.color else base)
        val along = if (m.photo == R.drawable.k_torn) (if (back) 1f else .5f) else seed % 100 / 100f
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (m.photo != 0 && !flat) {
            if (m.hue != 0f) p.colorFilter = ColorMatrixColorFilter(hue(m.hue, .8f)); p.alpha = (255 * st.strength.coerceIn(0f, 1f)).toInt(); lay(c, source(m.photo), W, H, along, st.grain, p); p.colorFilter = null; p.alpha = 255
            // a chosen colour dyes the material: its light and dark stay
            if (st.color != null) c.drawRect(0f, 0f, W, H, Paint().apply { color = st.color; blendMode = BlendMode.COLOR })
        }
        if (picture != null && !back) { c.drawBitmap(picture, fit(picture, W, H, .5f), p); if (st.color != null && st.tint > 0f) c.drawRect(0f, 0f, W, H, Paint().apply { color = st.color; alpha = (255 * st.tint.coerceIn(0f, 1f)).toInt(); blendMode = BlendMode.COLOR }) }

        val type = lettering(ink, m, st.color != null || st.ink != null)
        // a book that came without a picture gets an emblem of its own
        val emblem = if (st.drawing && !flat && m.label == 0) EMBLEMS[seed / 7 % EMBLEMS.size] else null
        if (!back) {
            val gold = st.faceInk ?: ink; val inset = if (turned) RectF(0f, 0f, W * .945f, H) else RectF(W * .055f, 0f, W, H)
            st.faceArt?.let { k -> design(k, inset, st.faceSize * .5f, false)?.let { press(c, it, gold, W * .5f, H * .5f, (255 * st.faceDepth).toInt().coerceIn(20, 255)) } }
            st.faceBand?.let { k -> val t = H * .085f * (.6f + .4f * st.faceSize); for (y in listOf(H * .035f, H * .965f - t)) design(k, RectF(inset.left, y, inset.right, y + t), 1f, true)?.let { press(c, it, gold, W * .5f, H * .5f) } }
            if (emblem != null) extra(c, Extra(emblem, .5f, .68f, .44f), W, H, ink)
            if (st.titled(picture != null)) {
                type.textSize = W * .13f * st.titleSize * if (m.label != 0) .84f else 1f
                val room = if (st.corner >= 0) .82f else .88f; lines0.maxOf { width(it, font, type) }.let { if (it > W * room) type.textSize *= W * room / it }
                type.typeface = face(lines0[0], font); val lh = type.textSize * lines0.maxOf { Hands.leading(it) }; val f = type.fontMetrics; val top = ((if (m.label != 0) W * .3f else if (st.corner >= 0) maxOf(W * .07f, W * st.cornerSize * .62f) else W * .07f) + st.titleY * (H - lh * lines0.size)).coerceIn(W * .04f, (H - lh * lines0.size - W * .05f).coerceAtLeast(W * .04f))
                val wide = lines0.maxOf { width(it, font, type) }; val plate = m.label != 0 && !flat; val half = wide / 2 + if (plate) W * .05f else W * .02f; val cx = (W * st.titleX).coerceIn(minOf(half, W / 2), maxOf(W - half, W / 2)); val pl = if (st.titleX == .5f) W * .4f else half
                if (plate) c.drawRect(cx - pl, top, cx + pl, top + lh * lines0.size + type.textSize * .84f, Paint().apply { color = hex("#fbf5e6"); setShadowLayer(W * .015f, 0f, W * .006f, 0x59140a00) })
                val start = top + if (plate) type.textSize * .42f else 0f; val mid = (f.descent - f.ascent)
                lines0.forEachIndexed { i, s -> write(c, s, cx, start + lh * i + (lh - mid) / 2 - f.ascent, font, type) }
            }
        } else {
            val u = H / 165f; val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; alpha = 190 }; val b1 = H * .073f
            fun lines(y: Float) { c.drawRect(0f, y, W, y + 1.6f * u, band); c.drawRect(0f, y + 2.6f * u, W, y + 3.4f * u, band) }
            val clear = st.sideTop != null || st.sideLow != null
            if (!(clear && st.bands in listOf("line", "double"))) when (st.bands) {
                "line" -> lines(b1)
                "double" -> { lines(b1); lines(H - b1 - 3.4f * u) }
                "ribs" -> listOf(.09f, .31f, .69f, .91f).forEach { k -> val y = H * k; val t = 5f * u; c.drawRect(0f, y - t / 2, W, y + t / 2, Paint().apply { shader = LinearGradient(0f, y - t / 2, 0f, y + t / 2, intArrayOf(0x1FFFFFFF, 0x0DFFFFFF, 0x66000000), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP) }); c.drawRect(0f, y + t / 2, W, y + t / 2 + 2 * u, Paint().apply { color = 0x4D000000 }); c.drawRect(0f, y - t / 2 - 1.2f * u, W, y - t / 2 - .5f * u, band) }
                "caps" -> listOf(0f, H - H * .06f).forEach { y -> val t = H * .06f; c.drawRect(0f, y, W, y + t, Paint().apply { shader = LinearGradient(0f, 0f, W, 0f, intArrayOf(hex("#7a5f28"), hex("#b8954a"), hex("#bd9b50"), hex("#b08d44"), hex("#6d5422")), null, Shader.TileMode.CLAMP) }); c.drawRect(0f, if (y == 0f) t else y - 1.5f * u, W, if (y == 0f) t + 1.5f * u else y, Paint().apply { color = 0x59000000 }) }
            }
            // the spine can have words of its own, or none, and a second line such as the author's name
            val own2 = st.sideTitle ?: name; val words = own2.trim().split(' ').filter { it.isNotEmpty() }; val note = st.sideNote?.trim().orEmpty(); val across = st.sideWay == 3
            var lines = when { words.isEmpty() -> emptyList(); '\n' in own2 -> own2.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }.take(4); across -> words; spine > 44 * u * .9f && own2.length > 14 && words.size > 1 -> words.indices.drop(1).map { words.take(it).joinToString(" ") to words.drop(it).joinToString(" ") }.minBy { kotlin.math.abs(it.first.length - it.second.length) }.toList(); else -> listOf(own2.trim()) }
            // ---- designs: a pattern behind everything, and one above and one below the title ----
            val gold = st.sideArtInk ?: ink; val zone = minOf(H * .19f, W * 1.5f).coerceAtLeast(H * .10f) * (.7f + .3f * st.sideArt.coerceIn(.4f, 2f)); val from = H * .035f
            val lowDefault = if (emblem != null && spine >= 30 * u && m.label == 0) emblem else null; val low = st.sideLow ?: lowDefault
            st.sideBack?.let { k -> design(k, RectF(0f, 0f, W, H), st.sideArt, false)?.let { press(c, it, gold, W, H, 105) } }
            st.sideTop?.let { k -> design(k, RectF(0f, from, W, from + zone), st.sideArt, true)?.let { press(c, it, gold, W, H) } }
            if (low != null) design(low, if (st.sideLow != null) RectF(0f, H - from - zone, W, H - from) else RectF(W * .12f, H * .77f, W * .88f, H * .92f), if (st.sideLow != null) st.sideArt else 1f, true)?.let { press(c, it, gold, W, H) }
            val top = if (st.sideTop != null) from + zone + H * .03f else H * .125f; val room = (if (st.sideLow != null) H - from - zone - H * .03f else if (low != null) H * .75f else H * .875f) - top
            fun up(t: String) = when (st.sideWay) { 1 -> false; 2 -> true; else -> app.bookworm.data.Script.arabic(t) }
            // the second line is smaller, and stands at the far end of the title
            var free = room; val small = Paint(type); val under = m.label != 0 && !flat
            if (note.isNotEmpty()) { small.textSize = min(W * .34f, 24 * u) * st.sideSize.coerceIn(.6f, 1.2f); val most = if (across) W * .86f else room * (if (lines.isEmpty()) .9f else .36f); width(note, font, small).let { if (it > most) small.textSize *= most / it }; free = room - (if (across) small.textSize * 1.5f else width(note, font, small) + H * .035f) }
            // a long name goes on two or three lines when that lets its letters stay larger
            if (lines.isNotEmpty() && !across && '\n' !in own2 && words.size > 1) {
                fun size(l: List<String>): Float { type.textSize = 100f; val w = l.maxOf { width(it, font, type) } / 100; return min(min(W * (if (l.size > 1) .66f / l.size else .5f), 40 * u) * st.sideSize, free * .96f / w) }
                val best = (1..3).filter { it <= words.size }.map { n -> split(words, n) }.maxBy { size(it) * if (it.size == lines.size) 1.18f else 1f }; if (best.size > lines.size) lines = best
            }
            if (lines.isNotEmpty()) {
                val n = lines.size; type.textSize = if (across) min(W * .40f, 34 * u) * st.sideSize else min(W * (if (n > 1) .66f / n else .5f) * st.sideSize, 40 * u * st.sideSize).coerceAtMost(W * if (n > 1) .84f / n else .8f)
                if (across) { lines.maxOf { width(it, font, type) }.let { if (it > W * .88f) type.textSize *= W * .88f / it }; val tall = type.textSize * 1.12f * n; if (tall > free * .98f) type.textSize *= free * .98f / tall } else lines.maxOf { width(it, font, type) }.let { if (it > free * .96f) type.textSize *= free * .96f / it }
                type.typeface = fonts.face(font); val long = if (across) type.textSize * 1.12f * n else lines.maxOf { width(it, font, type) }; val foot = note.isNotEmpty() && !across && up(own2); val head = if (foot) top + room - free else top; val mid = head + long / 2 + (free - long).coerceAtLeast(0f) * st.sideY
                if (under) c.drawRect(0f, if (st.sideY == .5f) top else mid - long / 2 - H * .02f, W, if (st.sideY == .5f) top + room else mid + long / 2 + H * .02f, Paint().apply { color = hex("#fbf5e6") })
                c.save(); c.translate(W / 2, mid); if (!across) c.rotate(if (up(own2)) -90f else 90f); type.typeface = face(own2, font); val f = type.fontMetrics; val lh = type.textSize * if (across) 1.12f else 1.05f
                lines.forEachIndexed { i, s -> write(c, s, 0f, (i - (n - 1) / 2f) * lh - (f.ascent + f.descent) / 2, font, type) }
                c.restore()
            }
            if (note.isNotEmpty()) {
                small.typeface = face(note, font); val f = small.fontMetrics; val long = if (across) small.textSize else width(note, font, small); val rise = !across && up(if (lines.isEmpty()) note else own2); val y = if (lines.isEmpty()) top + room / 2 else if (rise) top + long / 2 else top + room - long / 2
                if (under && lines.isEmpty()) c.drawRect(0f, top, W, top + room, Paint().apply { color = hex("#fbf5e6") }); c.save(); c.translate(W / 2, y); if (!across) c.rotate(if (rise) -90f else 90f); small.typeface = face(note, font); write(c, note, 0f, -(f.ascent + f.descent) / 2, font, small); c.restore()
            }
        }
        val (stamped, solid) = st.extras.partition { !it.kind.startsWith("robot") && !it.kind.startsWith("/") }
        if (!back) stamped.forEach { extra(c, it, W, H, ink) }
        val hard = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.HARD_LIGHT }
        if (flat && m.photo != 0) {
            // only the relief of the real material: its light and dark, without its colour
            val b = source(m.photo); val (mean, spread) = means.getOrPut(m.photo) { mean(b) }; val k = min(1.6f, 26 / spread); val o = 128 - mean * k
            hard.colorFilter = ColorMatrixColorFilter(floatArrayOf(.3f * k, .59f * k, .11f * k, 0f, o, .3f * k, .59f * k, .11f * k, 0f, o, .3f * k, .59f * k, .11f * k, 0f, o, 0f, 0f, 0f, 1f, 0f))
            hard.alpha = (255 * .72f * st.strength).toInt().coerceIn(0, 255); lay(c, b, W, H, along, st.grain, hard); hard.colorFilter = null
        } else if (m.surface != 0) {
            hard.alpha = (255 * m.strength * st.strength * if (flat && st.binding == null && !back) .4f else 1f).toInt().coerceIn(0, 255); lay(c, source(m.surface), W, H, along, st.grain, hard)
            if (st.strength > 1f && m.strength * st.strength > 1f) { hard.alpha = (255 * (m.strength * st.strength - 1)).toInt().coerceIn(0, 200); lay(c, source(m.surface), W, H, along, st.grain, hard) }
        }
        hard.alpha = 255
        if (!back) solid.forEach { extra(c, it, W, H, ink) }
        val worn = st.wear?.let { it > .02f } ?: (m.worn && !flat)
        matt(c, W, H, back, turned)
        if (worn) source(if (m.old || (st.wear ?: 0f) > .6f) (if (back) R.drawable.wear_spine else R.drawable.wear_board) else if (back) R.drawable.rub_spine else R.drawable.rub_board).let { c.save(); if (turned) c.scale(-1f, 1f, W / 2, 0f); if (seed % 2 == 1) c.scale(1f, -1f, 0f, H / 2); p.alpha = (255 * (st.wear ?: 1f)).toInt().coerceIn(0, 255); c.drawBitmap(it, null, RectF(0f, 0f, W, H), p); p.alpha = 255; c.restore() }
        if (!back && st.corner >= 0) corners(c, st, W, H, p, if (turned) 1f else -1f)
        picture?.recycle()
        return out
    }

    /** The shape of the board or the spine in soft shade only: a cloth or paper binding does not shine. */
    private fun matt(c: Canvas, W: Float, H: Float, back: Boolean, turned: Boolean) {
        fun k(a: Float) = Color.argb((255 * a).toInt(), 12, 8, 6)
        val p = Paint(); val x0 = if (turned) W else 0f; val x1 = W - x0
        p.shader = if (back) LinearGradient(0f, 0f, W, 0f, intArrayOf(k(.30f), k(.12f), k(.02f), k(0f), k(.03f), k(.14f), k(.34f)), floatArrayOf(0f, .10f, .28f, .5f, .70f, .89f, 1f), Shader.TileMode.CLAMP)
        // the hinge: a shallow groove where the board bends
        else LinearGradient(x0, 0f, x1, 0f, intArrayOf(k(.16f), k(.05f), k(.05f), k(.24f), k(.06f), k(0f), k(0f), k(.10f)), floatArrayOf(0f, .012f, .036f, .052f, .070f, .10f, .985f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
    }

    /** Metal corners on the side that opens, away from the spine, each with the shadow it throws on the board. */
    private fun corners(c: Canvas, st: CoverStyle, W: Float, H: Float, p: Paint, sx: Float) {
        val b = try { corner(st.corner) } catch (_: java.io.IOException) { return }; val s = W * st.cornerSize; val sh = s * b.height / b.width; val edge = W * .004f
        val dark = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(0xFF140A04.toInt(), PorterDuff.Mode.SRC_IN); maskFilter = BlurMaskFilter(W * .014f, BlurMaskFilter.Blur.NORMAL); alpha = 150 }
        val flat = b.extractAlpha()
        for (sy in listOf(1f, -1f)) {
            c.save(); c.translate(W * .008f, W * .014f); c.scale(sx, sy, W / 2, H / 2); c.drawBitmap(flat, null, RectF(-edge, -edge, s, sh), dark); c.restore()
            // the lamp stays put while the metal is turned round, so the lower corners are a little darker
            c.save(); c.scale(sx, sy, W / 2, H / 2); p.colorFilter = LightingColorFilter(if (sy > 0) 0xFFFFFF else 0xD2CCC4, 0); c.drawBitmap(b, null, RectF(-edge, -edge, s, sh), p); p.colorFilter = null; c.restore()
        }
        flat.recycle()
    }

    /** Presses a shape into the board: a faint lower lip, a dark upper one, then flat colour. */
    private fun press(c: Canvas, shape: Path, color: Int, w: Float, h: Float, alpha: Int = 255) {
        val r = (minOf(w, h) * .008f).coerceAtLeast(.8f); val f = Paint(Paint.ANTI_ALIAS_FLAG); val whole = if (alpha < 255) c.saveLayerAlpha(null, alpha) else 0
        f.color = 0x1FFFFFFF; c.save(); c.translate(0f, r); c.drawPath(shape, f); c.restore(); f.color = 0x59000000; c.save(); c.translate(0f, -r); c.drawPath(shape, f); c.restore()
        f.color = color; c.drawPath(shape, f)
        if (alpha < 255) c.restoreToCount(whole)
    }

    private fun extra(c: Canvas, e: Extra, W: Float, H: Float, ink: Int) {
        val s = W * e.size; c.save(); c.translate(W * e.x, H * e.y); c.rotate(e.turn)
        val path = stamp(e.kind)
        if (path != null) {
            val shape = Path(path); val k = s / 100; shape.transform(Matrix().apply { setTranslate(-50f, -50f); postScale(k, if (e.kind == "Frame") k * H / W else k) }); press(c, shape, e.color ?: ink, s, s)
        } else {
            val b = try { if (e.kind.startsWith("/")) BitmapFactory.decodeFile(e.kind) else sticker(e.kind) } catch (_: java.io.IOException) { null }
            if (b != null) { val hh = s * b.height / b.width; val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); if (e.kind.startsWith("/")) c.drawRect(-s / 2, -hh / 2, s / 2, hh / 2, Paint().apply { setShadowLayer(W * .012f, 0f, W * .006f, 0x66000000) }); c.drawBitmap(b, null, RectF(-s / 2, -hh / 2, s / 2, hh / 2), p) }
        }
        c.restore()
    }

    private val means = java.util.concurrent.ConcurrentHashMap<Int, Pair<Float, Float>>()
    /** How light a material is on the whole, 0 to 255, and how far its light and dark parts lie from that. */
    private fun mean(b: Bitmap): Pair<Float, Float> { val l = FloatArray(60 * 60) { i -> val q = b.getPixel(i % 60 * b.width / 60, i / 60 * b.height / 60); Color.red(q) * .3f + Color.green(q) * .59f + Color.blue(q) * .11f }; val m = l.average().toFloat(); return m to kotlin.math.sqrt(l.sumOf { ((it - m) * (it - m)).toDouble() } / l.size).toFloat().coerceAtLeast(4f) }

    private fun lettering(ink: Int, m: Binding, changed: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = ink; textAlign = Paint.Align.LEFT
        if (m.label == 0) { if (m.print != 0 && !changed) setShadowLayer(.8f, 0f, 1.2f, 0x2EFFFFFF) else setShadowLayer(1.6f, 0f, 1.6f, if (light(ink)) 0x80000000.toInt() else 0x1FFFFFFF) }
    }

    /** Arabic, Persian and Urdu titles are set in their own hands, unless the chosen font can write them. */
    private fun face(s: String, font: String) = if (app.bookworm.data.Script.arabic(s) && !fonts.writes(font, s)) Hands.face(context, R.font.crimson_bold, s, true) else fonts.face(font)

    /** Splits a line into the parts [font] can write and the parts it cannot, which are borrowed from a complete font. */
    private fun runs(s: String, font: String): List<Pair<String, Boolean>> {
        if (s.any(app.bookworm.data.Script::rtl)) return listOf(s to true)
        val gone = fonts.missing(font); val out = ArrayList<Pair<StringBuilder, Boolean>>()
        for (ch in s) { val ok = ch == ' ' || ch !in gone; if (out.isEmpty() || out.last().second != ok) out += StringBuilder() to ok; out.last().first.append(ch) }
        return out.map { it.first.toString() to it.second }
    }
    private fun width(s: String, font: String, p: Paint) = runs(s, font).sumOf { (t, ok) -> p.typeface = if (ok) face(t, font) else fonts.face("crimson"); p.measureText(t).toDouble() }.toFloat()
    private fun write(c: Canvas, s: String, x: Float, y: Float, font: String, p: Paint) { var at = x - width(s, font, p) / 2; runs(s, font).forEach { (t, ok) -> p.typeface = if (ok) face(t, font) else fonts.face("crimson"); c.drawText(t, at, y, p); at += p.measureText(t) } }

    /** [words] on [n] lines that are as even as they can be. */
    private fun split(words: List<String>, n: Int): List<String> = if (n <= 1) listOf(words.joinToString(" ")) else (1..words.size - n + 1).map { k -> listOf(words.take(k).joinToString(" ")) + split(words.drop(k), n - 1) }.minBy { l -> l.maxOf { it.length } }
    private fun wrap(t: String): String { val out = StringBuilder(); var n = 0; for (w in t.split(' ')) { if (n > 0 && n + w.length > 12) { out.append('\n'); n = 0 } else if (n > 0) { out.append(' '); n++ }; out.append(w); n += w.length }; return out.lines().take(6).joinToString("\n") }
    private fun light(c: Int) = (Color.red(c) * .3f + Color.green(c) * .59f + Color.blue(c) * .11f) / 255 > .55f
    private fun mix(a: Int, b: Int, k: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
    private fun hue(deg: Float, sat: Float): ColorMatrix {
        val a = Math.toRadians(deg.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        return ColorMatrix(floatArrayOf(
            .213f + c * .787f - s * .213f, .715f - c * .715f - s * .715f, .072f - c * .072f + s * .928f, 0f, 0f,
            .213f - c * .213f + s * .143f, .715f + c * .285f + s * .140f, .072f - c * .072f - s * .283f, 0f, 0f,
            .213f - c * .213f - s * .787f, .715f - c * .715f + s * .715f, .072f + c * .928f + s * .072f, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
        )).apply { postConcat(ColorMatrix().apply { setSaturation(sat) }) }
    }
}

/** The picture if it is ready, else null while it is being drawn. */
@Composable
fun picture(key: String, draw: Pictures.() -> Bitmap?): ImageBitmap? {
    val p = LocalPictures.current
    // the last picture stays until the new one is ready; one that is ready already takes its place at once
    val ready = p.cached(key)?.let { b -> remember(b) { b.asImageBitmap() } }; var last by remember(key.substringBefore('~')) { mutableStateOf(ready) } // but never the picture of another book
    LaunchedEffect(key) { last = ready ?: p.make(key) { p.draw() }?.asImageBitmap() }
    return ready ?: last
}
