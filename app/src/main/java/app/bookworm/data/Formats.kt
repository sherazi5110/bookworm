package app.bookworm.data

import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipFile

/** What was found in a book file: its chapters and, if the file says, its title, author and cover picture. */
class Found(val title: String, val author: String, val chapters: List<Chapter>, val cover: ByteArray? = null)

/** Book files other than PDF, EPUB and plain text. */
object Formats {
    private const val MOST = 200_000_000L

    /** A comic in a RAR or 7Z file, packed again as the ZIP the rest of the app reads. False if [file] is neither. */
    fun repack(file: File, head: ByteArray, to: File, page: (String) -> Boolean = ::picture): Boolean {
        val rar = String(head.copyOf(4), Charsets.ISO_8859_1) == "Rar!"; val seven = head.size > 5 && head[0] == '7'.code.toByte() && head[1] == 'z'.code.toByte() && head[2] == 0xBC.toByte() && head[3] == 0xAF.toByte(); if (!rar && !seven) return false
        var n = 0; var all = 0L; val names = HashSet<String>()
        java.util.zip.ZipOutputStream(to.outputStream().buffered()).use { z -> z.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
            fun want(name: String) = page(name) || name.substringAfterLast('/').equals("ComicInfo.xml", true)
            fun put(name: String, write: (java.io.OutputStream) -> Unit) { if (!names.add(name)) return; z.putNextEntry(java.util.zip.ZipEntry(name)); var one = 0L
                write(object : java.io.OutputStream() { override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1); override fun write(b: ByteArray, o: Int, l: Int) { one += l; all += l; if (one > MOST || all > 20 * MOST) throw ImportProblem("That comic is too big to open."); z.write(b, o, l) } }); z.closeEntry(); if (page(name)) n++ }
            try {
                if (rar) unrar(file, ::want, ::put)
                // Android 16 has an older copy of this inside, which may be the one that answers: only what both know is used
                else @Suppress("DEPRECATION") org.apache.commons.compress.archivers.sevenz.SevenZFile(file).use { a -> while (true) { val e = a.nextEntry ?: break; val name = e.name.orEmpty().replace('\\', '/'); if (e.isDirectory || !want(name)) continue; put(name) { o -> val b = ByteArray(1 shl 16); while (true) { val r = a.read(b); if (r < 0) break; o.write(b, 0, r) } } } }
            } catch (e: ImportProblem) { throw e } catch (_: org.apache.commons.compress.PasswordRequiredException) { throw ImportProblem("That comic is locked with a password.") } catch (_: Exception) { throw ImportProblem("That comic is damaged or not finished downloading.") } catch (_: LinkageError) { throw ImportProblem("Comics in RAR files cannot be opened on this device.") }
        }
        if (n == 0) throw ImportProblem("There are no pictures in that file."); return true
    }

    private fun unrar(file: File, want: (String) -> Boolean, put: (String, (java.io.OutputStream) -> Unit) -> Unit) = try {
        RarFile(file).use { a ->
            for (i in 0 until a.count) {
                val name = a.name(i) ?: continue; if (!want(name)) continue
                val p = a.check(i); if (p?.kind == RarProblem.Kind.LINK) continue; if (p != null) throw p
                put(name) { a.extract(i, it) }
            }
        }
    } catch (e: RarProblem) { when (e.kind) {
        RarProblem.Kind.LOCKED -> throw ImportProblem("That comic is locked with a password.")
        RarProblem.Kind.PARTS -> throw ImportProblem("That comic is split into several files. Join them into one first.")
        else -> throw e
    } }

    fun detect(file: File, head: ByteArray, name: String): Format = try { look(file, head, name) } catch (_: java.util.zip.ZipException) { throw ImportProblem("That file is damaged or not finished downloading.") }

    private fun look(file: File, head: ByteArray, name: String): Format {
        val s = String(head, Charsets.ISO_8859_1); val start = s.removePrefix("ï»¿").trimStart().lowercase(); fun ends(vararg e: String) = e.any { name.endsWith(it, true) }
        fun no(why: String): Nothing = throw ImportProblem(why)
        return when {
            s.startsWith("%PDF") -> Format.PDF
            s.startsWith("PK") -> ZipFile(file).use { z ->
                val names = z.entries().asSequence().map { it.name }.toList()
                when {
                    "META-INF/container.xml" in names -> Format.EPUB
                    "word/document.xml" in names -> Format.DOCX
                    "content.xml" in names -> Format.ODT
                    names.any { it.endsWith(".fb2", true) } -> Format.FB2
                    pictures(z).isNotEmpty() -> Format.CBZ
                    else -> no("There is no book inside that ZIP file.")
                }
            }
            s.length > 68 && s.substring(60, 68) in listOf("BOOKMOBI", "TEXtREAd") -> Format.MOBI
            s.startsWith("\u00EADRMION") || s.startsWith("CONT\u0002") || ends(".kfx") -> no("That Kindle file is locked to Amazon's own app.")
            s.startsWith("AT&TFORM") -> no("DjVu files cannot be read yet. Save it as PDF first.")
            s.startsWith("\u00D0\u00CF\u0011\u00E0") -> no("Old Word files (DOC) cannot be read. Save it as DOCX first.")
            s.startsWith("ITOLITLS") -> no("Microsoft LIT files cannot be read.")
            start.startsWith("{\\rtf") -> Format.RTF
            "<fictionbook" in start -> Format.FB2
            start.startsWith("<!doctype html") || start.startsWith("<html") || start.startsWith("<?xml") && "<html" in start || ends(".html", ".htm", ".xhtml") -> Format.HTML
            ends(".mobi", ".azw", ".azw3", ".prc") -> no("That Kindle file is damaged.")
            ends(".md", ".markdown") -> Format.MD
            else -> Format.TXT
        }
    }

    fun read(file: File, format: Format): Found = when (format) {
        Format.MOBI -> Mobi(file.readBytes()).read()
        Format.FB2 -> if (file.inputStream().use { it.read() } == 'P'.code) ZipFile(file).use { z -> val e = z.entries().asSequence().first { it.name.endsWith(".fb2", true) }; if (e.size > MOST) throw ImportProblem("That book is too big to open."); z.getInputStream(e).use(::fb2) } else file.inputStream().use(::fb2)
        Format.DOCX -> ZipFile(file).use(::docx)
        Format.ODT -> ZipFile(file).use(::odt)
        Format.RTF -> Found("", "", BookText.fromParagraphs(Rtf(file.readBytes()).text()))
        Format.HTML -> { val t = decode(file.readBytes()); Found(Regex("<title[^>]*>([^<]{1,200})</title", RegexOption.IGNORE_CASE).find(t)?.let { BookText.fromHtml(it.groupValues[1]).body } ?: "", Regex("<meta[^>]*name=[\"']author[\"'][^>]*content=[\"']([^\"']{1,120})", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1) ?: "", BookText.chapters(t)) }
        else -> { val c = BookText.fromMarkdown(decode(file.readBytes())); Found("", "", c) }
    }

    /** The pages of a comic in the order a person would put them: page 2 before page 10. */
    private val PICTURE = Regex(".*\\.(jpe?g|png|webp|gif|bmp)", RegexOption.IGNORE_CASE)
    private fun picture(name: String) = PICTURE.matches(name) && !name.startsWith("__MACOSX") && !name.substringAfterLast('/').startsWith(".")
    fun pictures(z: ZipFile): List<String> = z.entries().asSequence().filter { !it.isDirectory && picture(it.name) }.map { it.name }
        .sortedBy { n -> Regex("\\d+").replace(n.lowercase()) { it.value.trimStart('0').padStart(12, '0') } }.toList()

    /** Uses the encoding the file names, or UTF-8 if it holds together, or the old Western one. */
    fun decode(b: ByteArray): String {
        if (b.size > 1 && (b[0].toInt() and 255 == 0xFF && b[1].toInt() and 255 == 0xFE || b[0].toInt() and 255 == 0xFE && b[1].toInt() and 255 == 0xFF)) return String(b, Charsets.UTF_16)
        try { return Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString().removePrefix("\uFEFF") } catch (_: java.nio.charset.CharacterCodingException) {}
        val named = Regex("(?:charset|encoding)=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE).find(String(b, 0, minOf(b.size, 2048), Charsets.ISO_8859_1))?.groupValues?.get(1)
        return String(b, named?.let { try { Charset.forName(it) } catch (_: IllegalArgumentException) { null } } ?: Charset.forName(if (Script.oldArabic(b)) "windows-1256" else "windows-1252"))
    }

    private fun XmlPullParser.at(n: String): String { for (i in 0 until attributeCount) if (getAttributeName(i).substringAfter(':') == n) return getAttributeValue(i); return "" }
    private inline fun walk(s: InputStream, f: (XmlPullParser, String) -> Unit) { val p = Xml.newPullParser(); p.setInput(s, null); while (p.next() != XmlPullParser.END_DOCUMENT) f(p, (if (p.eventType == XmlPullParser.TEXT) "" else p.name ?: "").substringAfter(':')) }
    private fun tidy(s: CharSequence) = s.replace(Regex("[ \\t\\n\\r\u00A0]+"), " ").trim()

    /** Collects paragraphs into chapters: a heading starts a new one. */
    class Collector {
        private val out = ArrayList<Chapter>(); private var title = ""; private val body = ArrayList<String>()
        fun heading(t: String) { if (t.isBlank()) return; if (body.isEmpty() && title.isNotEmpty()) title = "$title. $t" else { close(); title = t } }
        fun para(t: String) { if (t.isNotBlank()) body += t }
        fun close(): List<Chapter> { if (body.isNotEmpty()) out += Chapter(title, body.joinToString("\n")); title = ""; body.clear(); return out }
    }

    private fun fb2(s: InputStream): Found {
        val c = Collector(); val text = StringBuilder(); var title = ""; val names = ArrayList<String>(); val path = ArrayList<String>(); var coverId = ""; var cover: ByteArray? = null; var head = ArrayList<String>(); var id = ""
        walk(s) { p, n ->
            when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    path += n; when (n) { "p", "v", "subtitle", "text-author", "book-title", "first-name", "last-name", "binary" -> text.setLength(0); "title" -> head = ArrayList(); "image" -> if ("coverpage" in path && coverId.isEmpty()) coverId = p.at("href").removePrefix("#") }
                    if (n == "binary") id = p.at("id"); if (n == "body" && p.at("name") == "notes") { c.close(); c.heading("Notes") }
                }
                XmlPullParser.TEXT -> text.append(p.text)
                XmlPullParser.END_TAG -> {
                    val info = "title-info" in path; val inBody = "body" in path
                    when (n) {
                        "book-title" -> if (info && title.isEmpty()) title = tidy(text)
                        "first-name", "last-name" -> if (info && "author" in path && names.size < 2) tidy(text).let { if (it.isNotEmpty()) names += it }
                        "p", "v", "subtitle", "text-author" -> if (inBody) { if ("title" in path) head += tidy(text) else c.para(tidy(text)) }
                        "title" -> if (inBody && path[path.size - 2] != "body") c.heading(head.filter { it.isNotEmpty() }.joinToString(". "))
                        "binary" -> if (id == coverId && cover == null) cover = try { Base64.decode(text.toString(), Base64.DEFAULT) } catch (_: IllegalArgumentException) { null }
                    }
                    path.removeAt(path.size - 1)
                }
            }
        }
        return Found(title, names.joinToString(" "), c.close(), cover)
    }

    private fun about(z: ZipFile, entry: String): Pair<String, String> {
        var title = ""; var by = ""; val e = z.getEntry(entry) ?: return "" to ""; val t = StringBuilder()
        z.getInputStream(e).use { s -> walk(s) { p, n -> when (p.eventType) { XmlPullParser.START_TAG -> t.setLength(0); XmlPullParser.TEXT -> t.append(p.text); XmlPullParser.END_TAG -> when (n) { "title" -> title = tidy(t); "creator", "initial-creator" -> if (by.isEmpty() || n == "initial-creator") by = tidy(t) } } } }
        return title to by
    }

    private fun docx(z: ZipFile): Found {
        val c = Collector(); val t = StringBuilder(); var style = ""; var on = false; var named = ""; val (title, by) = about(z, "docProps/core.xml")
        z.getInputStream(z.getEntry("word/document.xml")).use { s ->
            walk(s) { p, n ->
                when (p.eventType) {
                    XmlPullParser.START_TAG -> when (n) { "p" -> { t.setLength(0); style = "" }; "pStyle" -> style = p.at("val"); "t" -> on = true; "tab" -> t.append(' '); "br", "cr" -> t.append(' '); "noBreakHyphen" -> t.append('-') }
                    XmlPullParser.TEXT -> if (on) t.append(p.text)
                    XmlPullParser.END_TAG -> if (n == "t") on = false else if (n == "p") { val x = tidy(t); t.setLength(0); if (style == "Title" && named.isEmpty()) named = x else if (Regex("(heading|titre|berschrift).*[12]", RegexOption.IGNORE_CASE).containsMatchIn(style)) c.heading(x) else c.para(x) }
                }
            }
        }
        return Found(title.ifBlank { named }, by, c.close())
    }

    private fun odt(z: ZipFile): Found {
        val c = Collector(); val t = StringBuilder(); var skip = 0; var level = 9; var named = ""; var style = ""; val (title, by) = about(z, "meta.xml")
        z.getInputStream(z.getEntry("content.xml")).use { s ->
            walk(s) { p, n ->
                when (p.eventType) {
                    XmlPullParser.START_TAG -> when (n) { "p", "h" -> if (skip == 0) { t.setLength(0); level = if (n == "h") p.at("outline-level").toIntOrNull() ?: 1 else 9; style = p.at("style-name") }; "s", "tab", "line-break" -> t.append(' '); "note", "annotation", "tracked-changes" -> skip++ }
                    XmlPullParser.TEXT -> if (skip == 0) t.append(p.text)
                    XmlPullParser.END_TAG -> when (n) { "note", "annotation", "tracked-changes" -> skip--; "p", "h" -> if (skip == 0) { val x = tidy(t); t.setLength(0); if (style == "Title" && named.isEmpty()) named = x else if (level <= 2) c.heading(x) else c.para(x) } }
                }
            }
        }
        return Found(title.ifBlank { named }, by, c.close())
    }
}

/** Rich Text: keeps the words and paragraph ends, and leaves out tables of fonts, styles and pictures. */
class Rtf(private val b: ByteArray) {
    fun text(): List<String> {
        val out = ArrayList<String>(); val t = StringBuilder(); class State(var skip: Boolean, var uc: Int); val stack = ArrayList<State>(); var now = State(false, 1); var i = 0; var page = Charset.forName("windows-1252"); var drop = 0; val raw = ByteArrayOutputStream(); var fresh = false
        fun flushRaw() { if (raw.size() > 0) { t.append(String(raw.toByteArray(), page)); raw.reset() } }
        fun put(c: Char) { if (drop > 0) { drop--; return }; if (!now.skip) { flushRaw(); t.append(c) } }
        fun par() { flushRaw(); if (!now.skip) { val s = t.replace(Regex("\\s+"), " ").trim(); if (s.isNotEmpty()) out += s; t.setLength(0) } }
        while (i < b.size) {
            val c = (b[i].toInt() and 255).toChar()
            when (c) {
                '{' -> { stack += State(now.skip, now.uc); fresh = true; i++; continue }
                '}' -> { flushRaw(); now = stack.removeLastOrNull() ?: State(false, 1); i++ }
                '\\' -> {
                    val n = (b.getOrNull(i + 1) ?: break).toInt().toChar()
                    if (n.isLetter()) {
                        var j = i + 1; while (j < b.size && b[j].toInt().toChar().let { it in 'a'..'z' || it in 'A'..'Z' }) j++; val word = String(b, i + 1, j - i - 1, Charsets.ISO_8859_1); val from = j
                        if (j < b.size && b[j].toInt().toChar() == '-') j++; while (j < b.size && b[j].toInt().toChar() in '0'..'9') j++; val num = String(b, from, j - from, Charsets.ISO_8859_1).toIntOrNull(); if (j < b.size && b[j].toInt().toChar() == ' ') j++; i = j
                        when (word) {
                            "par", "sect", "page", "row" -> par(); "line", "tab", "cell" -> put(' ')
                            "u" -> if (num != null) { put((if (num < 0) num + 65536 else num).toChar()); drop = now.uc }
                            "uc" -> now.uc = num ?: 1; "ansicpg" -> page = try { Charset.forName("windows-$num") } catch (_: IllegalArgumentException) { page }
                            "lquote" -> put('‘'); "rquote" -> put('’'); "ldblquote" -> put('“'); "rdblquote" -> put('”'); "emdash" -> put('—'); "endash" -> put('–'); "bullet" -> put('•')
                            "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer", "headerl", "headerr", "headerf", "footerl", "footerr", "footerf", "footnote", "themedata", "fldinst", "listtable", "listoverridetable", "generator" -> if (fresh) now.skip = true
                            "bin" -> i += (num ?: 0).coerceAtLeast(0)
                        }
                    } else when (n) {
                        '\'' -> { val v = String(b, i + 2, minOf(2, b.size - i - 2), Charsets.ISO_8859_1).toIntOrNull(16); i += 4; if (drop > 0) drop-- else if (v != null && !now.skip) raw.write(v) }
                        '*' -> { now.skip = true; i += 2 }
                        '~' -> { put(' '); i += 2 }; '_' -> { put('-'); i += 2 }; '\n', '\r' -> { par(); i += 2 }
                        '\\', '{', '}' -> { put(n); i += 2 }; else -> i += 2
                    }
                }
                '\r', '\n' -> i++
                else -> { put(c); i++ }
            }
            fresh = false
        }
        par(); return out
    }
}

/** Kindle and Mobipocket books: MOBI, PRC, AZW and AZW3, as long as they are not locked to a shop's app. */
class Mobi(private val b: ByteArray) {
    private fun u8(i: Int) = b[i].toInt() and 255
    private fun u16(i: Int) = u8(i) shl 8 or u8(i + 1)
    private fun u32(i: Int) = u16(i) shl 16 or u16(i + 2)
    private val count = u16(76); private val at = IntArray(count + 1) { if (it == count) b.size else u32(78 + it * 8) }
    private fun tag(i: Int, n: Int = 4) = if (i >= 0 && i + n <= b.size) String(b, i, n, Charsets.ISO_8859_1) else ""

    fun read(): Found {
        if (count < 2) throw ImportProblem("That Kindle file is damaged.")
        val h = at[0]; val packed = u16(h); val records = u16(h + 8); if (u16(h + 12) != 0) throw ImportProblem("That Kindle book is locked by the shop it came from, so only that shop's app can open it.")
        val mobi = tag(h + 16) == "MOBI"; val len = if (mobi) u32(h + 20) else 0; val utf = mobi && u32(h + 28) == 65001; val cs = if (utf) Charsets.UTF_8 else Charset.forName("windows-1252"); val version = if (mobi) u32(h + 36) else 1
        var title = ""; var author = ""; var cover: ByteArray? = null
        if (mobi) {
            val o = u32(h + 84); val n = u32(h + 88); if (o in 1..(at[1] - h) && n in 1..500 && h + o + n <= b.size) title = String(b, h + o, n, cs)
            val x = h + 16 + len; val first = u32(h + 108)
            if (u32(h + 128) and 0x40 != 0 && tag(x) == "EXTH") { var p = x + 12; val end = minOf(b.size, at[1]); repeat(u32(x + 8).coerceIn(0, 1000)) { if (p + 8 > end) return@repeat; val t = u32(p); val l = u32(p + 4); if (l < 8 || p + l > end) return@repeat
                when (t) { 100 -> author = (if (author.isEmpty()) "" else "$author, ") + String(b, p + 8, l - 8, cs); 503 -> title = String(b, p + 8, l - 8, cs); 201 -> { val r = first + u32(p + 8); if (first > 0 && r in 1 until count) cover = b.copyOfRange(at[r], at[r + 1]) } }; p += l } }
        }
        val flags = if (mobi && len >= 228) u16(h + 242) else 0
        val open: (ByteArray) -> ByteArray = when (packed) { 1 -> { d -> d }; 2 -> ::palm; 17480 -> Huff(u32(h + 112), u32(h + 116))::unpack; else -> throw ImportProblem("That Kindle file is packed in a way Bookworm does not know.") }
        val out = ByteArrayOutputStream(); for (r in 1..minOf(records, count - 1)) { val d = b.copyOfRange(at[r], at[r + 1]); out.write(open(d.copyOf(d.size - extra(d, flags)))) }
        var raw = out.toByteArray()
        if (version == 8) { val f = u32(h + 192); if (f in 1 until count && tag(at[f]) == "FDST") { val end = u32(at[f] + 16); if (end in 1..raw.size) raw = raw.copyOf(end) } }  // after this come style sheets
        val html = String(raw, cs)
        if (!html.contains('<')) return Found(title, author, BookText.fromPlain(html), cover)
        return Found(tidy(title), tidy(author), html.split(Regex("(?=<mbp:pagebreak|<\\?xml|<html)", RegexOption.IGNORE_CASE)).flatMap(BookText::chapters), cover)
    }
    private fun tidy(s: String) = BookText.fromHtml(s).body.replace('\n', ' ')

    /** Some records carry index data after the text; [flags] says how many pieces. */
    private fun extra(d: ByteArray, flags: Int): Int {
        var n = 0; var f = flags shr 1
        while (f != 0) { if (f and 1 != 0) { var bit = 0; var v = 0; var e = d.size - n; while (e > 0) { val x = d[e - 1].toInt() and 255; v = v or (x and 127 shl bit); bit += 7; e--; if (x and 128 != 0 || bit >= 28) break }; n += v }; f = f shr 1 }
        if (flags and 1 != 0 && d.size - n > 0) n += (d[d.size - n - 1].toInt() and 3) + 1
        return n.coerceIn(0, d.size)
    }

    private fun palm(d: ByteArray): ByteArray {
        var o = ByteArray(8192); var n = 0; fun put(v: Int) { if (n == o.size) o = o.copyOf(n * 2); o[n++] = v.toByte() }; var i = 0
        while (i < d.size) {
            val c = d[i++].toInt() and 255
            when { c in 1..8 -> repeat(c) { if (i < d.size) put(d[i++].toInt()) }; c < 128 -> put(c); c >= 192 -> { put(32); put(c xor 128) }
                else -> if (i < d.size) { val v = c shl 8 or (d[i++].toInt() and 255); val back = v shr 3 and 0x7FF; if (back in 1..n) repeat((v and 7) + 3) { put(o[n - back].toInt()) } } }
        }
        return o.copyOf(n)
    }

    /** The tighter packing of later Kindle books: variable-length codes that point into a dictionary of phrases, themselves packed. */
    private inner class Huff(first: Int, n: Int) {
        private val short = IntArray(256); private val low = LongArray(33); private val high = LongArray(33); private val words = ArrayList<ByteArray?>(); private val plain = ArrayList<Boolean>()
        init {
            val r = at[first]; if (tag(r) != "HUFF") throw ImportProblem("That Kindle file is damaged."); val a = r + u32(r + 8); val c = r + u32(r + 12); for (i in 0..255) short[i] = u32(a + i * 4)
            for (i in 1..32) { low[i] = (u32(c + (i - 1) * 8).toLong() and 0xFFFFFFFFL) shl (32 - i); high[i] = (((u32(c + (i - 1) * 8 + 4).toLong() and 0xFFFFFFFFL) + 1) shl (32 - i)) - 1 }
            for (k in 1 until n) { val q = at[first + k]; val total = u32(q + 8); val bits = u32(q + 12); for (i in 0 until minOf(1 shl bits, total - words.size)) { val o = q + 16 + u16(q + 16 + i * 2); val l = u16(o); words += b.copyOfRange(o + 2, o + 2 + (l and 0x7FFF)); plain += l and 0x8000 != 0 } }
        }
        fun unpack(d: ByteArray): ByteArray = unpack(d, 0)
        private fun unpack(d: ByteArray, depth: Int): ByteArray {
            if (depth > 40) throw ImportProblem("That Kindle file is damaged."); val out = ByteArrayOutputStream(); var left = d.size * 8; var pos = 0
            fun code(): Long { var v = 0L; val s = pos shr 3; for (i in 0..4) v = v shl 8 or (if (s + i < d.size) d[s + i].toLong() and 255 else 0); return v shr (8 - (pos and 7)) and 0xFFFFFFFFL }
            while (true) {
                val c = code(); val e = short[(c shr 24).toInt()]; var l = e and 31; var most: Long
                if (e and 128 != 0) most = (((e.toLong() and 0xFFFFFFFFL) shr 8) + 1 shl (32 - l)) - 1 else { while (l < 32 && c < low[l]) l++; most = high[l] }
                if (l == 0) break; pos += l; left -= l; if (left < 0) break
                val r = ((most - c) shr (32 - l)).toInt(); if (r !in words.indices) throw ImportProblem("That Kindle file is damaged.")
                if (!plain[r]) { val w = words[r] ?: throw ImportProblem("That Kindle file is damaged."); words[r] = null; words[r] = unpack(w, depth + 1); plain[r] = true }
                out.write(words[r]!!)
            }
            return out.toByteArray()
        }
    }
}
