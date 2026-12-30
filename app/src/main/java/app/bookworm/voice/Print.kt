package app.bookworm.voice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.bookworm.data.Book
import app.bookworm.data.Format
import app.bookworm.data.Formats
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.json.JSONArray
import java.io.Closeable
import java.io.File
import java.io.StringWriter
import kotlin.math.min
import kotlin.math.roundToInt

/** One word on a page; its box is in parts of the page's width and height. [line] and [block] count up as the page is read. */
class Word(val text: String, val box: RectF, val line: Int, val block: Int)

/** The words of a page that is drawn, not typeset by the app, put together again as running text. */
class PageWords(val raw: List<Word>, twins: Collection<String>? = null, bare: Boolean = true) {
    val text: String
    /** Where each word is in [text], and its box. */
    val spots: List<Triple<Int, Int, RectF>>

    init {
        val b = StringBuilder(); val out = ArrayList<Triple<Int, Int, RectF>>(); val all = raw.filter { it.text.isNotBlank() }; val lines = all.groupBy { it.line }; val tail = if (!bare) emptySet() else if (twins == null) furniture(lines) else furniture(lines).filter { !Sift.heading(lines, it) } + Sift.around(lines, twins)
        var was: Word? = null
        for (w in all) {
            if (w.line in tail) continue; val p = was
            if (p != null) when {
                w.block != p.block && !(b.last().isLetter() && w.text.first().isLowerCase()) -> b.append('\n')
                // a word cut in two at the end of a line
                w.line != p.line && b.length > 2 && b.last() in "-\u00AD\u2010" && b[b.length - 2].isLetter() && w.text.first().isLowerCase() -> b.setLength(b.length - 1)
                else -> b.append(' ')
            }
            val from = b.length; b.append(w.text); out += Triple(from, b.length, w.box); was = w
        }
        text = b.toString(); spots = out
    }

    /** Page numbers and running titles at the very top and foot, which nobody reads aloud. */
    private fun furniture(lines: Map<Int, List<Word>>): Set<Int> {
        if (lines.size < 4) return emptySet(); val out = HashSet<Int>(); val keys = lines.keys.toList()
        fun of(k: Int) = lines.getValue(k).joinToString(" ") { it.text }
        fun bare(s: String) = s.any { it.isDigit() } && s.none { it.isLetter() }
        // some books put the page number, the title and the number of the poem one under another
        val head = keys.takeWhile { k -> lines.getValue(k).maxOf { it.box.bottom } < .115f }; if (head.size in 2..4 && head.any { bare(of(it)) } && head.all { of(it).length < 40 }) out += head
        for (k in listOf(keys.first(), keys.last())) {
            val l = lines.getValue(k); val t = l.joinToString(" ") { it.text }; val top = l.minOf { it.box.top }; val foot = l.maxOf { it.box.bottom }
            val number = t.any { it.isDigit() } && t.count { it.isLetter() } < 4 || Regex("[ivxlcIVXLC]{1,6}").matches(t.trim('-', ' ', '.'))
            val beside = if (k == keys.first()) lines.getValue(keys[1]).minOf { it.box.top } - foot else top - lines.getValue(keys[keys.size - 2]).maxOf { it.box.bottom }; val high = (foot - top).coerceAtLeast(.004f)
            if ((top < .12f || foot > .88f) && (number || t.length < 70 && beside > high * .8f && (t.any { it.isDigit() } || top < .09f) && t.trimEnd().lastOrNull() !in setOf('.', '!', '?', '۔', '؟'))) out += k
        }
        return out
    }

    fun boxes(from: Int, to: Int): List<RectF> {
        val out = ArrayList<RectF>()
        for ((a, b, r) in spots) if (b > from && a < to) { val l = out.lastOrNull(); val same = l != null && min(l.bottom, r.bottom) - maxOf(l.top, r.top) > min(l.height(), r.height()) * .5f; if (same) l!!.union(r) else out += RectF(r) }
        return out
    }
    fun at(x: Float, y: Float) = spots.firstOrNull { (_, _, r) -> x > r.left - .006f && x < r.right + .006f && y > r.top - .004f && y < r.bottom + .004f }
}

/** Finds the words of PDF pages and pictures: first those the file itself knows, else by looking at the page. */
class Print(private val context: Context, private val book: Book) : Closeable {
    /** A page is only a picture and the letters to read it with are not here yet. */
    class NoLetters(val lang: String) : Exception()

    private val kept = object : LinkedHashMap<Int, Pair<Pack?, PageWords>>(12, .75f, true) { override fun removeEldestEntry(e: Map.Entry<Int, Pair<Pack?, PageWords>>) = size > 12 }
    private var doc: PDDocument? = null; private var tried = false; private var pdf: PdfRenderer? = null; private var fd: ParcelFileDescriptor? = null; private var zip: java.util.zip.ZipFile? = null; private var names: List<String> = emptyList()
    private var eye: TessBaseAPI? = null; private var eyeLang = ""; private var scribe: Scribe? = null; private var scribeFor: Pack? = null; private var closed = false
    private val store = File(context.filesDir, "print/${book.id.hashCode().toUInt().toString(16)}")
    val count: Int by lazy { synchronized(this) { open(); pdf?.pageCount ?: names.size } }

    private fun open() { if (pdf != null || zip != null || closed) return; val f = File(book.filePath!!); if (book.format == Format.PDF) { fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); pdf = PdfRenderer(fd!!) } else { zip = java.util.zip.ZipFile(f); names = Formats.pictures(zip!!) } }

    /** Words that were read from a picture are forgotten once the page has been read again with other letters. */
    fun known(page: Int): PageWords? = synchronized(kept) { kept[page]?.let { (by, w) -> if (by == null || file(page, by).isFile) w else { kept.remove(page); null } } }

    /** The words the file itself knows of a page. */
    fun own(page: Int): String = synchronized(this) { if (closed) "" else typed(page)?.text.orEmpty() }

    /** Slow: call it off the main thread. [lang] is only for pages that are pictures; without it, those come back empty. */
    fun words(page: Int, lang: String?, ai: Boolean = false): PageWords {
        val pack = lang?.let(::lettersOf); synchronized(kept) { known(page)?.let { if (pack == null || kept[page]?.first.let { by -> by == null || by == pack && !(ai && wants(page, pack)) }) return it } }
        synchronized(this) {
            if (closed) return PageWords(emptyList())
            var w = typed(page); var by: Pack? = null; var sure = true
            // scans often carry letters guessed by a machine that did not know the script
            if (w != null && lang in RIGHT && !app.bookworm.data.Script.rtl(w.text) && w.text.count { it.isLetter() } > 40) w = null
            if (w == null || w.text.count { it.isLetterOrDigit() } < 12) { val seen = saved(page, pack) ?: if (pack == null) { sure = false; null } else pack to seen(page, pack); if (seen != null) { by = seen.first; w = if (pack != null && ai) asked(page, pack, seen.second) else seen.second } }
            return (w ?: PageWords(emptyList())).also { if (sure) synchronized(kept) { kept[page] = by to it } }
        }
    }

    // ---- what an AI on the internet makes of it, for those who have turned that on ----
    private val done = HashSet<Int>()
    private fun wants(page: Int, by: Pack) = Ai.now != null && page !in done && android.os.SystemClock.elapsedRealtime() >= Ai.rest && !better(page, by).isFile
    private fun asked(page: Int, by: Pack, seen: PageWords): PageWords {
        val ai = Ai.now; if (ai == null || !wants(page, by)) return seen
        return try {
            open(); val b = picture(page, 2000) ?: return seen; val out = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 85, out); b.recycle(); val lang = by.langs.first(); val text = ai.read(out.toByteArray(), lang); done += page
            val l = Ai.lay(text, seen.raw, lang in RIGHT); if (l == null) seen else { store.mkdirs(); write(better(page, by), l); app.bookworm.data.Learn.let { k -> if (k.ai) k.note("ai", "page", null, "lang" to lang, "from" to ai.maker.name, "seen" to seen.raw.size, "words" to org.json.JSONArray(k.words(seen.raw.map { it.text }, l.map { it.text }).map { org.json.JSONArray(it) })) }; Ai.told?.invoke(null); PageWords(l) }
        } catch (e: AiTrouble) { if (e.later) Ai.hold(e) else done += page; Ai.told?.invoke(e); seen } catch (_: java.io.IOException) { seen }
    }

    private val spoken = object : LinkedHashMap<Triple<Int, String, Boolean>, PageWords>(8, .75f, true) { override fun removeEldestEntry(e: Map.Entry<Triple<Int, String, Boolean>, PageWords>) = size > 8 }
    /** The words of a page as they are read aloud; if [bare], without what its neighbours show to be a running title. Slow, like [words]. */
    fun told(page: Int, lang: String, bare: Boolean): PageWords {
        val key = Triple(page, lang, bare); synchronized(spoken) { spoken[key] }?.let { return it }
        val w = words(page, lang, true); if (!bare) return PageWords(w.raw, null, false).also { synchronized(spoken) { spoken[key] = it } }
        val quick = synchronized(kept) { kept[page]?.first } == null // the file knows its own words, so more pages can be asked
        val near = (if (quick) listOf(page + 1, page + 2, page - 1, page - 2) else listOf(page + 1, page - 1)).filter { it in 0 until count }.filter { it > page || quick || page == count - 1 || known(it) != null }
        return PageWords(w.raw, near.flatMap { Sift.edges(words(it, lang).raw) }).also { synchronized(spoken) { spoken[key] = it } }
    }

    /** The place in what is read aloud of the word at [at] of what can be picked on the page. */
    fun near(page: Int, lang: String, bare: Boolean, at: Int): Int {
        return near(known(page) ?: return 0, told(page, lang, bare), at)
    }

    // ---- the words a PDF knows itself ----
    private fun typed(page: Int): PageWords? {
        if (book.format != Format.PDF) return null
        try {
            if (!tried) { tried = true; PDFBoxResourceLoader.init(context); doc = PDDocument.load(File(book.filePath!!), MemoryUsageSetting.setupTempFileOnly().also { it.tempDir = context.cacheDir }) }
            val d = doc ?: return null; val s = Words(); s.startPage = page + 1; s.endPage = page + 1; s.sortByPosition = true; s.writeText(d, StringWriter()); return PageWords(s.out)
        } catch (e: Throwable) { if (e !is Exception && e !is LinkageError && e !is OutOfMemoryError) throw e; app.bookworm.data.Journal.trouble("The words of page ${page + 1} could not be taken from the PDF", e); return null }
    }

    private class Words : PDFTextStripper() {
        val out = ArrayList<Word>(); private var line = 0; private var block = 0
        override fun writeString(text: String, p: List<TextPosition>) {
            val f = p.firstOrNull() ?: return; val w = f.pageWidth.takeIf { it > 0 } ?: return; val h = f.pageHeight.takeIf { it > 0 } ?: return
            // a run may hold several words; their letters stand in the order they are seen, which for Arabic is backwards
            val groups = ArrayList<ArrayList<TextPosition>>(); var fresh = true; for (t in p) if (t.unicode.isNullOrBlank()) fresh = true else { if (fresh) groups += ArrayList<TextPosition>(); groups.last() += t; fresh = false }
            val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }; if (groups.isEmpty() || words.isEmpty()) return
            val pairs = if (words.size != groups.size) listOf(text.trim() to groups.flatten()) else if (words.count { x -> x.any(app.bookworm.data.Script::rtl) } * 2 > words.size) words.zip(groups.asReversed()) else words.zip(groups)
            for ((t, g) in pairs) { val r = RectF(g.minOf { it.xDirAdj } / w, g.minOf { it.yDirAdj - it.heightDir * 1.25f } / h, g.maxOf { it.xDirAdj + it.widthDirAdj } / w, g.maxOf { it.yDirAdj + it.heightDir * .35f } / h); if (r.right > 0 && r.left < 1 && r.bottom > 0 && r.top < 1) out += Word(t, r, line, block) }
        }
        override fun writeLineSeparator() { line++ }
        override fun writeParagraphSeparator() { line++; block++ }
        override fun writeParagraphStart() { if (out.isNotEmpty() && out.last().block == block) { line++; block++ } }
    }

    // ---- looking at the page ----
    private fun seen(page: Int, pack: Pack): PageWords {
        open(); val lang = pack.langs.first(); val dir = File(context.filesDir, "voices"); if (pack.parts.any { File(dir, it.name).length() < it.bytes }) throw NoLetters(lang); val f = File(dir, pack.parts[0].name)
        if (pack.kind == Kind.Scribe) {
            val s = scribe?.takeIf { scribeFor == pack } ?: run { scribe?.close(); scribe = null; val p = pack.parts.map { File(dir, it.name) }; Scribe(p[0], p[1], p[2], p.getOrNull(3)).also { scribe = it; scribeFor = pack } }
            val b = picture(page) ?: return PageWords(emptyList()); val w = b.width; val h = b.height; val g = grey(b); b.recycle()
            return s.read(g, w, h).let { keep(page, pack, it); PageWords(it) }
        }
        val name = f.name.removeSuffix(".traineddata")
        val api = eye?.takeIf { eyeLang == name } ?: run { eye?.recycle(); eye = null; TessBaseAPI().also { if (!it.init(dir.path, name, TessBaseAPI.OEM_LSTM_ONLY)) { it.recycle(); throw NoLetters(lang) }; it.pageSegMode = if (book.comic) TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT else TessBaseAPI.PageSegMode.PSM_AUTO; eye = it; eyeLang = name } }
        val b = picture(page) ?: return PageWords(emptyList()); val out = ArrayList<Word>()
        try {
            // on yellow or shaded paper the letter reader takes the shadow for ink, and loses whole paragraphs
            if (!book.comic) { val w = b.width; val h = b.height; val g = Scribe.even(grey(b), w, h); val row = IntArray(w); for (y in 0 until h) { for (x in 0 until w) { val v = g[y * w + x].toInt(); row[x] = Color.rgb(v, v, v) }; b.setPixels(row, 0, w, 0, y, w, 1) } }
            api.setImage(b); api.utF8Text; val i = api.resultIterator
            if (i != null) { var line = -1; var block = -1; val W = TessBaseAPI.PageIteratorLevel.RIL_WORD; i.begin()
                do {
                    if (i.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_PARA)) block++; if (i.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)) line++
                    val t = i.getUTF8Text(W)?.trim().orEmpty(); if (t.isEmpty() || i.confidence(W) < 38) continue
                    val r: Rect = i.getBoundingRect(W); out += Word(t, RectF(r.left / b.width.toFloat(), r.top / b.height.toFloat(), r.right / b.width.toFloat(), r.bottom / b.height.toFloat()), line, block)
                } while (i.next(W)); i.delete() }
        } finally { api.clear(); b.recycle() }
        keep(page, pack, out); return PageWords(out)
    }

    private fun grey(b: Bitmap): FloatArray { val w = b.width; val h = b.height; val row = IntArray(w); val g = FloatArray(w * h); for (y in 0 until h) { b.getPixels(row, 0, w, 0, y, w, 1); for (x in 0 until w) { val c = row[x]; g[y * w + x] = .299f * (c shr 16 and 255) + .587f * (c shr 8 and 255) + .114f * (c and 255) } }; return g }

    /** The page, large enough to read small print from. */
    internal fun picture(page: Int, long: Int = 2400): Bitmap? {
        open()
        pdf?.let { d -> d.openPage(page).use { p -> val k = long.toFloat() / maxOf(p.width, p.height); val b = Bitmap.createBitmap((p.width * k).roundToInt().coerceAtLeast(1), (p.height * k).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); return b } }
        val z = zip ?: return null; val bytes = z.getInputStream(z.getEntry(names[page])).use { it.readBytes() }; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o); if (o.outWidth <= 0) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = (maxOf(o.outWidth, o.outHeight) / long).coerceAtLeast(1); inPreferredConfig = Bitmap.Config.ARGB_8888 })
    }

    // looking takes a second or more, so what was seen is written down
    private fun keep(page: Int, by: Pack, l: List<Word>) = try { store.mkdirs(); store.listFiles { x -> x.name.startsWith("$page.") && x != file(page, by) }?.forEach { it.delete() }; write(file(page, by), l) } catch (_: java.io.IOException) {}
    private fun file(page: Int, by: Pack) = File(store, "$page.${by.id}" + if (by.kind == Kind.Letters) ".2" else "")
    /** The same page as an AI read it. */
    private fun better(page: Int, by: Pack) = File(store, "$page.ai-${by.langs.first()}")
    private fun write(f: File, l: List<Word>) = f.writeText(JSONArray(l.map { w -> JSONArray(listOf(w.text, w.box.left.toDouble(), w.box.top.toDouble(), w.box.right.toDouble(), w.box.bottom.toDouble(), w.line, w.block)) }).toString())
    private fun saved(page: Int, by: Pack?): Pair<Pack, PageWords>? {
        val p = by ?: LETTERS.firstOrNull { file(page, it).isFile } ?: return null; val f = better(page, p).takeIf { it.isFile } ?: file(page, p).takeIf { it.isFile } ?: return null
        return try { val a = JSONArray(f.readText()); p to PageWords((0 until a.length()).map { i -> a.getJSONArray(i).let { w -> Word(w.getString(0), RectF(w.getDouble(1).toFloat(), w.getDouble(2).toFloat(), w.getDouble(3).toFloat(), w.getDouble(4).toFloat()), w.getInt(5), w.getInt(6)) } }) } catch (_: Exception) { null }
    }

    override fun close() = synchronized(this) { closed = true; doc?.close(); pdf?.close(); fd?.close(); zip?.close(); eye?.recycle(); scribe?.close(); scribe = null; doc = null; pdf = null; fd = null; zip = null; eye = null }

    companion object {
        fun near(all: PageWords, told: PageWords, at: Int): Int {
            val box = all.spots.firstOrNull { it.second > at }?.third ?: return 0; val l = told.spots
            return (l.firstOrNull { it.third == box } ?: l.minByOrNull { (_, _, r) -> kotlin.math.hypot(r.centerX() - box.centerX(), (r.centerY() - box.centerY()) * 3) })?.first ?: 0
        }
        private val RIGHT = setOf("ur", "fa", "ar"); private fun lettersOf(lang: String) = LETTERS.firstOrNull { lang in it.langs } ?: LETTERS.first()
        fun forget(context: Context, book: Book) { File(context.filesDir, "print/${book.id.hashCode().toUInt().toString(16)}").deleteRecursively() } }
}
