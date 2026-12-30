package app.bookworm.reader

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.LeadingMarginSpan
import android.text.style.TypefaceSpan
import androidx.core.content.res.ResourcesCompat
import app.bookworm.R
import app.bookworm.data.Book
import app.bookworm.data.Chapter
import app.bookworm.data.Format
import app.bookworm.data.Importer
import app.bookworm.ui.PENS
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** Everything that changes how a page looks. A new one means new pages. */
data class PageStyle(val width: Int, val height: Int, val density: Float, val textPx: Float, val dark: Boolean, val two: Boolean, val topInset: Int, val bottomInset: Int, val rtl: Boolean = false, val hand: Int = 0)

/** Chosen words: where they stand on their page, and in the book's text ([from] is -1 where a place cannot be kept; [spot] is then their place on the page). */
data class Pick(val page: Int, val text: String, val rects: List<RectF>, val from: Int = -1, val to: Int = -1, val old: app.bookworm.data.Highlight? = null, val spot: Int = -1)

/** A book cut into pages. Positions do not depend on the text size: a place in the text, or a PDF page number. */
abstract class Pages(protected val context: Context, val book: Book, val style: PageStyle) : Closeable {
    abstract val count: Int
    abstract fun positionOf(page: Int): Int
    abstract fun pageAt(position: Int): Int
    open fun textOf(page: Int): String = ""
    /** The word under a point on the page, if the book has text there. */
    open fun wordAt(page: Int, x: Float, y: Float): Pick? = null
    /** The same choice, stretched to take in the word under another point. */
    open fun stretch(from: Pick, x: Float, y: Float): Pick = from
    /** What the reader has marked; set it before drawing. */
    @Volatile var highlights: List<app.bookworm.data.Highlight> = emptyList()
    open fun highlightAt(page: Int, x: Float, y: Float): Pick? = null
    protected abstract fun content(c: Canvas, page: Int)
    /** Where the sentence being read aloud stands on a page. */
    abstract fun said(page: Int, s: app.bookworm.voice.Saying): List<RectF>
    /** The page a spoken sentence begins or ends on. */
    abstract fun pageOf(s: app.bookworm.voice.Saying, end: Boolean = false): Int
    /** How much of a spoken sentence is over by the foot of [page], from 0 to 1. */
    abstract fun share(s: app.bookworm.voice.Saying, page: Int): Float
    /** Finds the words of a drawn page, so that a finger can pick them. Slow. */
    open fun learn(page: Int) {}

    private val grain by lazy { BitmapFactory.decodeResource(context.resources, R.drawable.paper) }

    protected val dark = style.dark

    /** Where a picture [w] wide stands on its page: against the spine when two pages are open. */
    protected fun edge(page: Int, w: Float) = if (!style.two) (style.width - w) / 2f else if ((page % 2 == 0) != style.rtl) style.width - w else 0f

    /** A book that opens from the right is drawn as in a mirror and shown through the same mirror, so its paper bends and turns the other way. */
    fun draw(page: Int): Bitmap {
        val s = style; val b = Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(tone(s.dark))
        grain?.let { c.drawPaint(Paint().apply { shader = BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); blendMode = BlendMode.HARD_LIGHT; alpha = if (s.dark) 110 else 150 }) }
        if (page in 0 until count) { c.save(); if (s.rtl) c.scale(-1f, 1f, s.width / 2f, 0f); content(c, page); c.restore() }
        // the page dips towards the spine
        val inner = s.two && page % 2 == 0; val w = s.width.toFloat(); val r = w * .11f
        val ink = if (s.dark) 0x000000 else 0x3A2410; fun a(n: Int) = (n shl 24) or ink
        val g = if (inner) LinearGradient(w, 0f, w - r, 0f, intArrayOf(a(70), a(22), a(0)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) else LinearGradient(0f, 0f, r, 0f, intArrayOf(a(if (s.two) 60 else 34), a(14), a(0)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(if (inner) w - r else 0f, 0f, if (inner) w else r, s.height.toFloat(), Paint().apply { shader = g })
        return b
    }

    override fun close() {}

    companion object {
        fun tone(dark: Boolean) = if (dark) 0xFF17181B.toInt() else 0xFFFFFEFB.toInt()
        fun ink(dark: Boolean) = if (dark) 0xFFD9DADE.toInt() else 0xFF24262A.toInt()
        fun soft(dark: Boolean) = if (dark) 0xFFA4A8B0.toInt() else 0xFF64676E.toInt()

        suspend fun make(context: Context, book: Book, style: PageStyle): Pages = if (book.format == Format.PDF) PdfPages(context, book, style) else if (book.format == Format.CBZ) ComicPages(context, book, style) else TextPages(context, book, style, Shelved.text(context, book)).also { it.build() }

        /** Works out ahead of time what opening [book] will need. */
        suspend fun prepare(context: Context, book: Book, style: PageStyle) { if (book.format != Format.PDF && book.format != Format.CBZ && Shelved.cuts(context, book, style) == null) make(context, book, style).close() }

        /** Very long chapters are laid out in parts so that no single step takes long. */
        fun split(chapters: List<Chapter>, limit: Int = 60_000): List<Chapter> = chapters.flatMap { ch ->
            if (ch.body.length <= limit) listOf(ch) else {
                val out = ArrayList<Chapter>(); var from = 0
                while (from < ch.body.length) {
                    var to = min(ch.body.length, from + limit)
                    if (to < ch.body.length) to = ch.body.lastIndexOf('\n', to).takeIf { it > from } ?: ch.body.lastIndexOf(' ', to).takeIf { it > from } ?: to
                    out += Chapter(if (from == 0) ch.title else "", ch.body.substring(from, to).trim('\n')); from = to; while (from < ch.body.length && ch.body[from] == '\n') from++
                }
                out
            }
        }
    }
}

class TextPages(context: Context, book: Book, style: PageStyle, private val chapters: List<Chapter>) : Pages(context, book, style) {
    private class Page(val chapter: Int, val first: Int, val last: Int, val position: Int)

    private val d = style.density
    private val side = (if (style.two) 40 else 26) * d
    private val top = style.topInset + 50 * d
    private val bottom = style.bottomInset + 46 * d
    private val textWidth = (style.width - side * 2).roundToInt().coerceAtLeast(50).let { min(it, (620 * d * style.textPx / (20 * d)).roundToInt().coerceAtLeast(50)) }
    private val left = (style.width - textWidth) / 2f
    private val room = (style.height - top - bottom).coerceAtLeast(style.textPx * 2)
    private val sample = chapters.take(6).joinToString(" ") { it.body.take(1500) }; private val arabic = app.bookworm.data.Script.arabic(sample); private val urdu = arabic && app.bookworm.ui.Hands.hangs(sample, style.hand)
    private val face = if (arabic) app.bookworm.ui.Hands.face(context, R.font.crimson_regular, sample, false, style.hand) else ResourcesCompat.getFont(context, R.font.crimson_regular)!!
    private val titleFace = if (arabic) app.bookworm.ui.Hands.face(context, R.font.crimson_bold, sample, true, style.hand) else ResourcesCompat.getFont(context, R.font.crimson_bold)!!
    private val label = if (arabic) app.bookworm.ui.Hands.face(context, R.font.figtree_medium, sample, false, style.hand) else ResourcesCompat.getFont(context, R.font.figtree_medium)!!
    private val starts = IntArray(chapters.size + 1)
    private val texts = chapters.map { if (it.title.isEmpty()) it.body else it.title + "\n" + it.body }
    private var pages: List<Page> = emptyList()
    private val layouts = object : LinkedHashMap<Int, StaticLayout>(8, .75f, true) { override fun removeEldestEntry(e: Map.Entry<Int, StaticLayout>) = size > 4 }

    init { texts.forEachIndexed { i, t -> starts[i + 1] = starts[i] + t.length + 1 } }

    override val count get() = pages.size

    suspend fun build() {
        Shelved.cuts(context, book, style)?.let { c -> pages = List(c.size / 4) { Page(c[it * 4], c[it * 4 + 1], c[it * 4 + 2], c[it * 4 + 3]) }; if (pages.isNotEmpty() && pages.all { it.chapter < chapters.size }) return }
        // the parts do not depend on each other, so several are laid out at once; one core is left for the screen
        val hands = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 6); val next = java.util.concurrent.atomic.AtomicInteger(); val done = arrayOfNulls<List<Page>>(chapters.size)
        coroutineScope { repeat(hands) { launch(Dispatchers.Default) { while (true) { val ch = next.getAndIncrement(); if (ch >= chapters.size) break; ensureActive(); done[ch] = cut(ch) } } } }
        pages = done.flatMap { it.orEmpty() }.ifEmpty { listOf(Page(0, 0, -1, 0)) }
        Shelved.keep(context, book, style, IntArray(pages.size * 4) { i -> pages[i / 4].let { p -> when (i % 4) { 0 -> p.chapter; 1 -> p.first; 2 -> p.last; else -> p.position } } })
    }

    private fun cut(ch: Int): List<Page> {
        val out = ArrayList<Page>(); run {
            val l = set(ch); var first = 0
            while (first < l.lineCount) {
                val y = l.getLineTop(first); var last = first
                while (last + 1 < l.lineCount && l.getLineBottom(last + 1) - y <= room) last++
                // never leave a chapter title alone at the foot of a page or start a page with an empty line
                out += Page(ch, first, last, starts[ch] + l.getLineStart(first)); first = last + 1
            }
        }
        return out
    }

    private fun lay(ch: Int): StaticLayout = synchronized(layouts) { layouts[ch] } ?: set(ch).also { synchronized(layouts) { layouts[ch] = it } }
    private fun set(ch: Int): StaticLayout {
        val text = texts[ch]; val title = chapters[ch].title.length; val s = SpannableString(text)
        if (title > 0) { s.setSpan(AbsoluteSizeSpan((style.textPx * 1.6f).roundToInt()), 0, title, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); s.setSpan(TypefaceSpan(titleFace), 0, title, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        val indent = (style.textPx * 1.25f).roundToInt(); var at = if (title > 0) title + 1 else 0; var n = 0
        while (at < text.length) { val end = text.indexOf('\n', at).let { if (it < 0) text.length else it + 1 }; if (n++ > 0) s.setSpan(LeadingMarginSpan.Standard(indent, 0), at, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); at = end }
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textSize = this@TextPages.style.textPx; typeface = face; color = ink(dark) }
        return StaticLayout.Builder.obtain(s, 0, s.length, p, textWidth).setLineSpacing(0f, if (urdu) 1f else if (arabic) 1.12f else 1.32f).setIncludePad(false)
            .setUseLineSpacingFromFallbacks(arabic).setTextDirection(if (style.rtl) android.text.TextDirectionHeuristics.FIRSTSTRONG_RTL else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build()
    }

    override fun positionOf(page: Int) = pages[page.coerceIn(0, count - 1)].position
    override fun pageAt(position: Int): Int { val i = pages.binarySearchBy(position) { it.position }; return if (i >= 0) i else (-i - 2).coerceIn(0, count - 1) }
    override fun said(page: Int, s: app.bookworm.voice.Saying): List<RectF> { val p = pages.getOrNull(page)?.takeIf { it.last >= it.first } ?: return emptyList(); val o = starts[p.chapter]; val n = texts[p.chapter].length; return if (s.to <= o || s.from >= o + n) emptyList() else boxes(p, (s.from - o).coerceIn(0, n), (s.to - o).coerceIn(0, n)) }
    override fun pageOf(s: app.bookworm.voice.Saying, end: Boolean) = pageAt(if (end) (s.to - 1).coerceAtLeast(s.from) else s.from)
    override fun share(s: app.bookworm.voice.Saying, page: Int) = if (page + 1 >= count) 1f else ((positionOf(page + 1) - s.from).toFloat() / (s.to - s.from).coerceAtLeast(1)).coerceIn(0f, 1f)
    override fun textOf(page: Int): String { val p = pages.getOrNull(page)?.takeIf { it.last >= it.first } ?: return ""; val l = lay(p.chapter); return texts[p.chapter].substring(l.getLineStart(p.first), l.getLineEnd(p.last)) }

    /** The letter under a point, as a place in its chapter. */
    private fun letterAt(p: Page, x: Float, y: Float, strict: Boolean): Int? {
        if (p.last < p.first) return null; val l = lay(p.chapter); val yy = y - top + l.getLineTop(p.first); if (strict && (yy < l.getLineTop(p.first) || yy > l.getLineBottom(p.last))) return null
        val line = l.getLineForVertical(yy.roundToInt()).coerceIn(p.first, p.last); val xx = x - left; val slack = style.textPx * .5f; if (strict && (xx < l.getLineLeft(line) - slack || xx > l.getLineRight(line) + slack)) return null
        val o = l.getOffsetForHorizontal(line, xx); val before = if (o > 0 && l.isRtlCharAt(o - 1)) l.getPrimaryHorizontal(o) < xx else l.getPrimaryHorizontal(o) > xx; return if (o > l.getLineStart(line) && before) o - 1 else o
    }

    /** A finger between two words means the nearer one. */
    private fun wordAround(ch: Int, o: Int): IntRange? = around(ch, o) ?: around(ch, o - 1)?.takeIf { it.last == o - 1 } ?: around(ch, o + 1)?.takeIf { it.first == o + 1 && texts[ch][o] != '\n' }

    private fun around(ch: Int, o: Int): IntRange? {
        val t = texts[ch]; if (o !in t.indices) return null; val i = o; val a = (i - 120).coerceAtLeast(0); val b = (i + 120).coerceAtMost(t.length)
        val it = java.text.BreakIterator.getWordInstance().apply { setText(t.substring(a, b)) }; val end = it.following(i - a).let { e -> if (e < 0) b else a + e }; val start = a + it.previous().coerceAtLeast(0)
        if (end <= start || (start until end).none { k -> t[k].isLetterOrDigit() }) return null
        // some devices cut "captain's" in two at the apostrophe
        fun joint(k: Int) = k in 1 until t.length - 1 && t[k] in "'\u2019" && t[k - 1].isLetter() && t[k + 1].isLetter()
        var from = start; var to = end; while (joint(from - 1)) { from -= 2; while (from > 0 && t[from - 1].isLetter()) from-- }; while (joint(to)) { to += 2; while (to < t.length && t[to].isLetter()) to++ }
        return from until to
    }

    private fun pick(page: Int, a: Int, b: Int, old: app.bookworm.data.Highlight? = null): Pick { val ch = pages[page].chapter; return Pick(page, texts[ch].substring(a, b).replace('\n', ' ').trim(), boxes(pages[page], a, b), starts[ch] + a, starts[ch] + b, old) }

    private fun boxes(p: Page, a: Int, b: Int): List<RectF> {
        val l = lay(p.chapter); val out = ArrayList<RectF>(); val y0 = top - l.getLineTop(p.first)
        for (i in p.first..p.last) {
            val s = maxOf(a, l.getLineStart(i)); val e = min(b, l.getLineVisibleEnd(i)); if (s >= e) continue
            val x0 = l.getPrimaryHorizontal(s); val x1 = if (e >= l.getLineVisibleEnd(i)) l.getLineRight(i) else l.getPrimaryHorizontal(e); val base = l.getLineBaseline(i) + y0; val rise = -l.getLineAscent(i)
            if (texts[p.chapter].subSequence(s, e).any(app.bookworm.data.Script::rtl)) {  // letters may run either way on this line
                val shape = Path(); l.getSelectionPath(s, e, shape); val r = RectF(); shape.computeBounds(r, true); out += RectF(r.left + left - 2 * d, base - style.textPx * (if (urdu) 1.35f else .95f), r.right + left + 2 * d, base + style.textPx * (if (urdu) .55f else .42f)); continue
            }
            out += RectF(min(x0, x1) + left - 2 * d, base - rise * .92f, maxOf(x0, x1) + left + 2 * d, base + rise * .32f)
        }
        return out
    }

    override fun wordAt(page: Int, x: Float, y: Float): Pick? { val p = pages.getOrNull(page) ?: return null; val w = wordAround(p.chapter, letterAt(p, x, y, true) ?: return null) ?: return null; return pick(page, w.first, w.last + 1) }
    override fun stretch(from: Pick, x: Float, y: Float): Pick { val p = pages[from.page]; val o = letterAt(p, x, y, false) ?: return from; val w = wordAround(p.chapter, o) ?: (o until o); val s = starts[p.chapter]; return pick(from.page, min(from.from - s, w.first), maxOf(from.to - s, w.last + 1)) }
    override fun highlightAt(page: Int, x: Float, y: Float): Pick? {
        val p = pages.getOrNull(page) ?: return null; val at = starts[p.chapter] + (letterAt(p, x, y, true) ?: return null); val h = highlights.firstOrNull { at in it.from until it.to } ?: return null
        val s = starts[p.chapter]; return pick(page, (h.from - s).coerceIn(0, texts[p.chapter].length), (h.to - s).coerceIn(0, texts[p.chapter].length), h).copy(text = h.text)
    }

    override fun content(c: Canvas, page: Int) {
        val p = pages[page]; val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = label; textSize = 13 * d; color = soft(dark); textAlign = Paint.Align.CENTER }
        val name = if (style.two && page % 2 == 1) chapters[p.chapter].title.ifEmpty { book.title } else book.title
        c.drawText(android.text.TextUtils.ellipsize(name, TextPaint(small), style.width - side * 2, android.text.TextUtils.TruncateAt.END).toString(), style.width / 2f, style.topInset + 28 * d, small)
        c.drawText("${page + 1} of $count", style.width / 2f, style.height - style.bottomInset - 18 * d, small)
        if (p.last < p.first) return
        val l = lay(p.chapter); val y0 = l.getLineTop(p.first); val y1 = l.getLineBottom(p.last); val s = starts[p.chapter]
        for (h in highlights) if (h.to > s && h.from < s + texts[p.chapter].length) for (r in boxes(p, h.from - s, h.to - s)) {
            // a felt pen: a flat wash with darker edges where the ink has pooled
            val ink = PENS[h.color.coerceIn(PENS.indices)].second.toArgb(); val q = 3 * d
            c.drawRoundRect(r, q, q, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; alpha = if (dark) 92 else 150; if (!dark) blendMode = BlendMode.MULTIPLY })
            c.drawRoundRect(r, q, q, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; alpha = if (dark) 70 else 110; style = Paint.Style.STROKE; strokeWidth = d; if (!dark) blendMode = BlendMode.MULTIPLY })
        }
        c.save(); c.translate(left, top - y0); c.clipRect(-side, y0.toFloat(), textWidth + side, y1.toFloat()); l.draw(c); c.restore()
        if (page == count - 1) { val y = top + (y1 - y0) + 44 * d; if (y < style.height - bottom) c.drawText("The end", style.width / 2f, y, small) }
    }
}

/** Pages that are drawn, not typeset: their words are found by [app.bookworm.voice.Print]. */
abstract class DrawnPages(context: Context, book: Book, style: PageStyle) : Pages(context, book, style) {
    private val print = app.bookworm.voice.Print(context, book); private val areas = java.util.concurrent.ConcurrentHashMap<Int, RectF>()
    /** Remembers where a page's picture was put. */
    protected fun put(page: Int, r: RectF) { areas[page] = r }
    private fun full(page: Int, r: RectF): RectF? = areas[page]?.let { a -> RectF(a.left + r.left * a.width(), a.top + r.top * a.height(), a.left + r.right * a.width(), a.top + r.bottom * a.height()) }
    override fun learn(page: Int) { if (page in 0 until count) try { print.words(page, null) } catch (_: Exception) {} }
    override fun textOf(page: Int) = print.known(page)?.text.orEmpty()
    override fun wordAt(page: Int, x: Float, y: Float): Pick? { val a = areas[page] ?: return null; val w = print.known(page) ?: return null; val (from, to, r) = w.at((x - a.left) / a.width(), (y - a.top) / a.height()) ?: return null; return full(page, r)?.let { Pick(page, w.text.substring(from, to).trim { c -> !c.isLetterOrDigit() }, listOf(it), spot = from) }?.takeIf { it.text.isNotEmpty() } }
    override fun said(page: Int, s: app.bookworm.voice.Saying) = s.boxes.filter { it.first == page }.mapNotNull { full(page, it.second) }
    override fun pageOf(s: app.bookworm.voice.Saying, end: Boolean) = if (end) s.boxes.lastOrNull()?.first ?: s.page else s.page
    override fun share(s: app.bookworm.voice.Saying, page: Int): Float { fun w(l: List<Pair<Int, RectF>>) = l.sumOf { it.second.width().toDouble() }.toFloat()
        return w(s.boxes.filter { it.first <= page }) / w(s.boxes).coerceAtLeast(.001f) }
    override fun close() = print.close()
}

class PdfPages(context: Context, book: Book, style: PageStyle) : DrawnPages(context, book, style) {
    private val fd = ParcelFileDescriptor.open(File(book.filePath!!), ParcelFileDescriptor.MODE_READ_ONLY)
    private val pdf = PdfRenderer(fd); private var closed = false
    override val count = pdf.pageCount
    override fun positionOf(page: Int) = page
    override fun pageAt(position: Int) = position.coerceIn(0, count - 1)

    // PdfRenderer can only have one page open at a time
    override fun content(c: Canvas, page: Int) = synchronized(pdf) {
        if (closed) return
        pdf.openPage(page).use { p ->
            val k = min(style.width.toFloat() / p.width, style.height.toFloat() / p.height); val w = (p.width * k).roundToInt().coerceAtLeast(1); val h = (p.height * k).roundToInt().coerceAtLeast(1)
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val x = edge(page, w.toFloat()); put(page, RectF(x, (style.height - h) / 2f, x + w, (style.height + h) / 2f))
            // dark pages: light and dark change places, colours keep their hue
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                if (dark) { colorFilter = ColorMatrixColorFilter(floatArrayOf(.52f, -1.29f, -.13f, 0f, 252f, -.38f, -.39f, -.13f, 0f, 252f, -.38f, -1.29f, .77f, 0f, 252f, 0f, 0f, 0f, 1f, 0f)); blendMode = BlendMode.SCREEN } else blendMode = BlendMode.MULTIPLY
            }
            c.drawBitmap(b, x, (style.height - h) / 2f, paint); b.recycle()
        }
    }

    override fun close() { super.close(); synchronized(pdf) { if (!closed) { closed = true; pdf.close(); fd.close() } } }

    companion object {
        /** How tall the pages inside are for their width; the cover, which the book's own measure is from, is often another shape. */
        fun shape(book: Book): Float? = try { ParcelFileDescriptor.open(File(book.filePath!!), ParcelFileDescriptor.MODE_READ_ONLY).use { f -> PdfRenderer(f).use { d -> d.openPage(d.pageCount / 2).use { it.height / it.width.toFloat() } } } } catch (_: Exception) { null }
    }
}

/** A comic: every page is a picture. */
class ComicPages(context: Context, book: Book, style: PageStyle) : DrawnPages(context, book, style) {
    private val zip = java.util.zip.ZipFile(book.filePath!!); private val names = app.bookworm.data.Formats.pictures(zip)
    override val count = names.size
    override fun positionOf(page: Int) = page
    override fun pageAt(position: Int) = position.coerceIn(0, count - 1)
    override fun content(c: Canvas, page: Int) {
        val bytes = try { zip.getInputStream(zip.getEntry(names[page])).use { it.readBytes() } } catch (_: IllegalStateException) { return } catch (_: java.io.IOException) { return }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o); if (o.outWidth <= 0) return
        val k = min(style.width.toFloat() / o.outWidth, style.height.toFloat() / o.outHeight); val w = o.outWidth * k; val h = o.outHeight * k
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = (1 / k).toInt().coerceAtLeast(1) }) ?: return
        val x = edge(page, w); val y = (style.height - h) / 2
        put(page, RectF(x, y, x + w, y + h)); c.drawBitmap(b, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG).apply { if (dark) colorFilter = LightingColorFilter(0xD0D0D0, 0) else blendMode = BlendMode.MULTIPLY }); b.recycle()
    }
    override fun close() { super.close(); zip.close() }
}
