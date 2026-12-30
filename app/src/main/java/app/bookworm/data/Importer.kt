package app.bookworm.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.math.roundToInt

class ImportProblem(message: String) : Exception(message)

/** Copies a file the reader picked into the app and works out its title, cover, size and page count. */
class Importer(private val context: Context) {
    private val dir = File(context.filesDir, "books").apply { mkdirs() }

    fun import(uri: Uri): Book {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment ?: "Book"
        val stream = context.contentResolver.openInputStream(uri) ?: throw ImportProblem("That file could not be opened.")
        return stream.use { import(it, name) }
    }

    fun import(stream: InputStream, name: String): Book {
        val temp = File.createTempFile("import", null, context.cacheDir)
        try {
            val sha = MessageDigest.getInstance("SHA-1"); val head = ByteArray(1024); var size = 0L
            temp.outputStream().use { out ->
                val buf = ByteArray(1 shl 16)
                while (true) { val n = stream.read(buf); if (n < 0) break; if (size < head.size) buf.copyInto(head, size.toInt(), 0, minOf(head.size - size.toInt(), n)); sha.update(buf, 0, n); out.write(buf, 0, n); size += n }
            }
            if (size == 0L) throw ImportProblem("That file is empty.")
            if (head.size > 5) { val again = File.createTempFile("comic", null, context.cacheDir); try { if (Formats.repack(temp, head, again)) { again.copyTo(temp, true); temp.inputStream().use { it.read(head) } } } finally { again.delete() } }
            // the file's own contents say what it is; names and types are often wrong
            val format = Formats.detect(temp, head, name)
            val id = sha.digest().joinToString("") { "%02x".format(it) }.take(16)
            val file = File(dir, "$id.${format.name.lowercase()}")
            if (!file.exists()) temp.copyTo(file)
            val plain = name.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Untitled" }
            return try {
                when {
                    format == Format.PDF -> pdf(id, plain, file); format == Format.EPUB -> epub(id, plain, file); format == Format.CBZ -> comic(id, plain, file); format.converted -> converted(id, plain, file, format, temp); else -> txt(id, plain, file)
                }
            } catch (e: ImportProblem) { file.delete(); throw e } catch (e: Exception) { file.delete(); throw ImportProblem(if (e is SecurityException) "That PDF is locked with a password." else "That file is damaged or not a book Bookworm can read.") }
        } finally { temp.delete() }
    }

    private fun pdf(id: String, name: String, file: File): Book = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { r ->
            if (r.pageCount == 0) throw ImportProblem("That PDF has no pages.")
            r.openPage(0).use { p ->
                val bmp = Bitmap.createBitmap(600, (600f * p.height / p.width).roundToInt().coerceIn(200, 1600), Bitmap.Config.ARGB_8888); bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val cover = saveCover(id, bmp)
                Book(id, name, "", "Mine", spineColor(bmp), Format.PDF, r.pageCount, (p.width * MM).roundToInt().coerceIn(70, 320), (p.height * MM).roundToInt().coerceIn(90, 420), coverPath = cover, filePath = file.path, rtl = name.any(Script::rtl) && Script.rtl(name) || fromRight(file, r))
            }
        }
    }

    /** A PDF may say that it opens from the right; on Android 15 and later its words can be looked at too. */
    private fun fromRight(file: File, r: PdfRenderer): Boolean {
        val said = Regex("/Direction\\s*/(R2L|L2R)").find(java.io.RandomAccessFile(file, "r").use { f -> val part = ByteArray(minOf(f.length(), 2_000_000L).toInt()); f.readFully(part); val tail = ByteArray((f.length() - part.size).coerceIn(0, 2_000_000L).toInt()); f.seek(f.length() - tail.size); f.readFully(tail); String(part, Charsets.ISO_8859_1) + " " + String(tail, Charsets.ISO_8859_1) })
        if (said != null) return said.groupValues[1] == "R2L"
        if (android.os.Build.VERSION.SDK_INT < 35) return false
        return try { val words = (0 until minOf(r.pageCount, 6)).joinToString(" ") { i -> r.openPage(i).use { p -> p.textContents.joinToString(" ") { it.text } } }; words.any(Script::rtl) && Script.rtl(words) } catch (_: Exception) { false }
    }

    /** Reads the file once and keeps only its chapters, so that opening it later is quick. */
    private fun converted(id: String, name: String, file: File, format: Format, from: File): Book {
        val r = Formats.read(from, format); val chapters = r.chapters.filter { it.body.isNotBlank() }; if (chapters.isEmpty()) throw ImportProblem("There is no text in that file.")
        file.writeText(org.json.JSONArray(chapters.map { org.json.JSONObject().put("t", it.title).put("b", it.body) }).toString()); val art = r.cover?.let { decode(it) }
        return Book(id, r.title.ifBlank { name }, r.author, "Mine", art?.let(::spineColor) ?: colorFor(id), format, pagesFor(chapters), 129, tall(art), coverPath = art?.let { saveCover(id, it) }, filePath = file.path, rtl = Script.rtl(chapters))
    }

    private fun comic(id: String, name: String, file: File): Book = ZipFile(file).use { zip ->
        val pages = Formats.pictures(zip); val first = decode(zip.getInputStream(zip.getEntry(pages[0])).use { it.readBytes() }) ?: throw ImportProblem("The pictures in that comic could not be opened.")
        val info = Comics.info(zip); Book(id, name, info?.author.orEmpty(), "Mine", spineColor(first), Format.CBZ, pages.size, 170, (170f * first.height / first.width).roundToInt().coerceIn(110, 300), coverPath = saveCover(id, first), filePath = file.path,
            rtl = Script.rtl(name) && name.any(Script::rtl) || zip.entries().asSequence().firstOrNull { it.name.substringAfterLast('/').equals("ComicInfo.xml", true) && it.size < 1_000_000 }?.let { e -> "YesAndRightToLeft" in zip.getInputStream(e).use { String(it.readBytes()) } } ?: false)
    }

    private fun txt(id: String, name: String, file: File): Book {
        val chapters = plainChapters(file); if (chapters.isEmpty()) throw ImportProblem("There is no text in that file.")
        return Book(id, name, "", "Mine", colorFor(id), Format.TXT, pagesFor(chapters), 129, 198, filePath = file.path, rtl = Script.rtl(chapters))
    }

    private fun epub(id: String, name: String, file: File): Book = ZipFile(file).use { zip ->
        val opf = package_(zip); val chapters = chapters(zip, opf)
        if (chapters.isEmpty()) throw ImportProblem("There is no text in that EPUB.")
        val art = opf.cover?.let { zip.getEntry(it) }?.takeIf { it.size < 30_000_000 }?.let { e -> decode(zip.getInputStream(e).use { it.readBytes() }) }
        Book(id, opf.title.ifBlank { name }, opf.author, "Mine", art?.let(::spineColor) ?: colorFor(id), Format.EPUB, pagesFor(chapters), 129, tall(art), coverPath = art?.let { saveCover(id, it) }, filePath = file.path, rtl = opf.rtl || Script.rtl(chapters))
    }

    private fun decode(bytes: ByteArray, width: Int = 600): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = (o.outWidth / width).coerceAtLeast(1) })
    }

    fun picture(uri: Uri, width: Int = 1000): String? = try { picture(context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, width) } catch (_: Exception) { null }
    fun picture(bytes: ByteArray, width: Int = 1000): String? = try {
        decode(bytes, width)?.let { b -> val f = File(File(context.filesDir, "pictures").apply { mkdirs() }, "${MessageDigest.getInstance("SHA-1").digest(bytes).take(8).joinToString("") { "%02x".format(it) }}.webp"); f.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP, 90, it) }; f.path }
    } catch (_: Exception) { null }

    /** A book 129 mm wide is as tall as its own cover asks for. */
    private fun tall(art: Bitmap?) = if (art == null) 198 else (129f * art.height / art.width).roundToInt().coerceIn(120, 230)

    private fun saveCover(id: String, b: Bitmap): String = File(dir, "$id.jpg").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }.path

    fun delete(book: Book) { listOfNotNull(book.filePath, book.coverPath).forEach { File(it).delete() } }

    companion object {
        private const val MM = 25.4f / 72
        private const val CHARS_PER_PAGE = 1800
        private const val MAX_CHAPTER = 20_000_000L

        fun pagesFor(c: List<Chapter>) = (c.sumOf { it.body.length } / CHARS_PER_PAGE + 1)

        /** All the text of a book, whatever kind of file it came from. */
        fun text(b: Book): List<Chapter> = when (b.format) {
            Format.EPUB -> ZipFile(b.filePath!!).use { chapters(it, package_(it)) }
            Format.TXT -> plainChapters(File(b.filePath!!))
            Format.PDF, Format.CBZ -> emptyList()
            else -> org.json.JSONArray(File(b.filePath!!).readText()).objects().map { Chapter(it.getString("t"), it.getString("b")) }
        }

        /** An EPUB that a machine made from scanned pages: how many words in a hundred it thinks it got right, and where the scans are. */
        class Scan(val right: Int, val home: String?)
        private val GUESS = Regex("The text on this page is estimated to be only ([\\d.]+)% accurate\\s*")

        fun scan(b: Book): Scan? = if (b.format != Format.EPUB) null else try {
            ZipFile(b.filePath!!).use { zip ->
                val pages = zip.entries().asSequence().filter { it.name.endsWith("html") && it.size < 200_000 }.toList(); val step = (pages.size / 60).coerceAtLeast(1)
                val some = pages.filterIndexed { i, _ -> i % step == 0 }.map { e -> GUESS.find(zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) })?.groupValues?.get(1)?.toFloatOrNull() }
                val said = some.filterNotNull(); if (said.size * 2 < some.size || said.isEmpty()) return null
                val opf = zip.entries().asSequence().firstOrNull { it.name.endsWith(".opf") }?.let { e -> zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) } }.orEmpty()
                Scan((said.sum() / said.size).roundToInt(), Regex("https?://(www\\.)?archive\\.org/details/[\\w.-]+").find(opf)?.value?.replace("http://", "https://"))
            }
        } catch (_: Exception) { null }

        private fun plainChapters(f: File): List<Chapter> {
            val bytes = f.readBytes()
            val text = try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString() } catch (_: java.nio.charset.CharacterCodingException) { String(bytes, if (Script.oldArabic(bytes)) java.nio.charset.Charset.forName("windows-1256") else Charsets.ISO_8859_1) }
            if (text.take(4000).count { it.code == 0 } > 8) throw ImportProblem("That is not a kind of book file Bookworm knows.")
            return BookText.fromPlain(text)
        }

        /** What an EPUB says about itself. */
        fun about(file: File): Facts = ZipFile(file).use { zip ->
            var root = ""; parse(zip, "META-INF/container.xml") { if (it.name.endsWith("rootfile") && root.isEmpty()) root = it.getAttributeValue(null, "full-path") ?: "" }
            var f = Facts(); val topics = ArrayList<String>()
            parse(zip, root) { p ->
                fun t() = try { p.nextText().trim() } catch (_: Exception) { "" }
                when (p.name.substringAfter(':')) {
                    "title" -> if (f.title.isEmpty()) f = f.copy(title = t()); "creator" -> if (f.author.isEmpty()) f = f.copy(author = t()); "publisher" -> if (f.publisher.isEmpty()) f = f.copy(publisher = t())
                    "description" -> if (f.about.isEmpty()) f = f.copy(about = Catalogue.words(t())); "subject" -> topics += t(); "language" -> if (f.language.isEmpty()) f = f.copy(language = Catalogue.tongue(t()))
                    "identifier" -> if (f.isbn.isEmpty()) f = f.copy(isbn = Clues.isbn(t(), true)); "date" -> if (f.year.isEmpty() && (p.getAttributeValue(null, "event") ?: p.getAttributeValue("http://www.idpf.org/2007/opf", "event") ?: "publication").contains("publication")) f = f.copy(year = t().take(4).filter(Char::isDigit))
                }
            }
            f.copy(subjects = topics.filter { it.length in 3..34 }.distinct().take(6))
        }

        class Opf(val title: String, val author: String, val spine: List<String>, val cover: String?, val rtl: Boolean)

        private fun parse(zip: ZipFile, path: String, f: (XmlPullParser) -> Unit) {
            val e = zip.getEntry(path) ?: throw ImportProblem("That file is not an EPUB book.")
            zip.getInputStream(e).use { s -> val p = Xml.newPullParser(); p.setInput(s, null); while (p.next() != XmlPullParser.END_DOCUMENT) if (p.eventType == XmlPullParser.START_TAG) f(p) }
        }

        private fun package_(zip: ZipFile): Opf {
            if (zip.getEntry("META-INF/encryption.xml") != null && zip.getEntry("META-INF/rights.xml") != null) throw ImportProblem("That EPUB is locked by the shop it came from, so only that shop's app can open it.")
            var root = ""; parse(zip, "META-INF/container.xml") { if (it.name.endsWith("rootfile") && root.isEmpty()) root = it.getAttributeValue(null, "full-path") ?: "" }
            val base = root.substringBeforeLast('/', ""); var title = ""; var author = ""; var coverId = ""; var cover: String? = null; var rtl = false
            val items = HashMap<String, String>(); val order = ArrayList<String>()
            fun full(href: String) = resolve(base, href)
            parse(zip, root) { p ->
                fun a(n: String) = p.getAttributeValue(null, n) ?: ""
                when (p.name.substringAfter(':')) {
                    "title" -> if (title.isEmpty()) title = p.nextText().trim()
                    "creator" -> if (author.isEmpty()) author = p.nextText().trim()
                    "meta" -> if (a("name") == "cover") coverId = a("content")
                    "item" -> { items[a("id")] = full(a("href")); if ("cover-image" in a("properties")) cover = full(a("href")) }
                    "spine" -> rtl = a("page-progression-direction") == "rtl"
                    "itemref" -> order += a("idref")
                }
            }
            return Opf(title, author, order.mapNotNull { items[it] }, cover ?: items[coverId], rtl)
        }

        fun resolve(base: String, href: String): String {
            val parts = ArrayList<String>()
            (if (base.isEmpty()) href else "$base/$href").substringBefore('#').split('/').forEach { when (it) { "", "." -> {}; ".." -> parts.removeLastOrNull(); else -> parts += it } }
            return URLDecoder.decode(parts.joinToString("/").replace("+", "%2B"), "UTF-8")
        }

        private fun chapters(zip: ZipFile, opf: Opf): List<Chapter> = opf.spine.mapNotNull { path ->
            val e = zip.getEntry(path) ?: return@mapNotNull null
            if (e.size > MAX_CHAPTER) return@mapNotNull null
            BookText.fromHtml(zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) }).let { c -> if (GUESS in c.body) c.copy(body = c.body.replace(GUESS, "")) else c }
                .takeIf { it.body.isNotBlank() && !it.body.startsWith("This book was produced in EPUB format by the Internet Archive") }
        }

        private val cloths = intArrayOf(0xFF1F4E79.toInt(), 0xFF7B1F2B.toInt(), 0xFF2B5A4A.toInt(), 0xFF8A5A1E.toInt(), 0xFF4A2D52.toInt(), 0xFF2F6F7E.toInt(), 0xFFB4532A.toInt(), 0xFF3B3F63.toInt())
        fun colorFor(id: String) = cloths[(id.hashCode() and 0x7fffffff) % cloths.size]

        /** The cover's main colour: the biggest group of similar, reasonably strong colours. */
        fun spineColor(b: Bitmap): Int {
            val s = Bitmap.createBitmap(24, 36, Bitmap.Config.ARGB_8888); Canvas(s).drawBitmap(b, null, android.graphics.Rect(0, 0, 24, 36), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            val px = IntArray(24 * 36); s.getPixels(px, 0, 24, 0, 0, 24, 36)
            val hsv = FloatArray(3)
            return px.groupBy { c -> Color.colorToHSV(c, hsv); if (hsv[1] < .18f || hsv[2] < .15f) -1 - (hsv[2] * 3).toInt() else (hsv[0] / 30).toInt() }
                .maxBy { (k, v) -> v.size * if (k < 0) .45f else 1f }.value
                .let { g -> Color.rgb(g.sumOf(Color::red) / g.size, g.sumOf(Color::green) / g.size, g.sumOf(Color::blue) / g.size) }
        }
    }
}
