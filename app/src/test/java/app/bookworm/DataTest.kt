package app.bookworm

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import app.bookworm.reader.*
import app.bookworm.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class DataTest {
    // the drawing library looks up its classes once, and has to do it from this thread
    init { android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4)) }
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val store = Store(app)

    private fun epub(encrypted: Boolean = false): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container xmlns='urn:oasis:names:tc:opendocument:xmlns:container'><rootfiles><rootfile full-path='OEBPS/a.opf'/></rootfiles></container>")
            if (encrypted) { put("META-INF/encryption.xml", "<a/>"); put("META-INF/rights.xml", "<a/>") }
            put("OEBPS/a.opf", "<package xmlns='http://www.idpf.org/2007/opf' xmlns:dc='http://purl.org/dc/elements/1.1/'><metadata><dc:title>Sea &amp; Sky</dc:title><dc:creator>A. Writer</dc:creator></metadata><manifest><item id='b' href='text/two%20b.xhtml'/><item id='a' href='text/one.xhtml'/></manifest><spine><itemref idref='a'/><itemref idref='b'/></spine></package>")
            put("OEBPS/text/one.xhtml", "<html><head><title>No</title><style>p{}</style></head><body><h1>One</h1><p>First &ldquo;line&rdquo;<br/>and more &#8212; done.</p><p>Second</p></body></html>")
            put("OEBPS/text/two b.xhtml", "<html><body><h2>Two</h2><div>Broken <p>markup & all</div></body></html>")
        }
    }.toByteArray()

    @Test fun `awards are complete`() {
        val awards = store.awards(); assertTrue("a new app has no books of its own", store.load().imported.isEmpty())
        assertEquals(1000, awards.all.size); assertEquals(20, awards.sets.size)
        assertTrue(awards.all.all { it.set == it.n / 50 })
    }

    private fun put(n: String) = Importer(app).import(javaClass.getResourceAsStream("/books/$n")!!, n)

    @Test fun `books of every kind open with their chapters`() {
        val named = setOf("river.fb2", "river.fb2.zip", "river.docx", "river.odt", "river.html", "plain.mobi", "palm.mobi", "huff.azw", "kf8.azw3")
        for (n in listOf("river.fb2", "river.fb2.zip", "river.docx", "river.odt", "river.rtf", "river_lo.rtf", "river.html", "river.md", "plain.mobi", "palm.mobi", "huff.azw", "kf8.azw3")) {
            val b = put(n); val c = Importer.text(b).filter { "Chapter" in it.title || "Chapter" in it.body }.also { assertEquals("$n: ${Importer.text(b)}", 2, it.size) }
            if (n in named) { assertEquals(n, "The River Book", b.title); if (n != "river.html") assertEquals(n, "Ada Quill", b.author) }
            assertTrue("$n ${c[0]}", c[0].title.startsWith("Chapter 1. The Bend")); assertEquals(n, "Chapter 2. The Weir", c[1].title); assertTrue("$n ${c[0].body}", "The river turned “twice”" in c[0].body); assertTrue("$n ${c[1]}", c[1].body.endsWith("They crossed at dawn."))
            if (n !in listOf("kf8.azw3")) assertTrue(n, "Zoë waited at the café." in c[0].body); assertFalse(n, "**" in c[0].body || "<" in c[0].body || "color:red" in c[1].body); assertTrue(b.format.label.isNotEmpty())
        }
        val palm = put("palm.mobi"); assertEquals(Format.MOBI, palm.format); assertNotNull(palm.coverPath)
        val blue = android.graphics.BitmapFactory.decodeFile(palm.coverPath).getPixel(5, 5); assertTrue("second picture is the cover", android.graphics.Color.blue(blue) > android.graphics.Color.red(blue))
        assertEquals(Importer.text(put("plain.mobi")), Importer.text(put("huff.azw")))
    }

    @Test fun `comics show their pictures in order`() = runBlocking {
        val b = put("comic.cbz"); assertEquals(Format.CBZ, b.format); assertEquals(3, b.pages)
        Pages.make(app, b, PageStyle(300, 460, 1f, 20f, false, false, 0, 0)).use { p -> assertEquals(3, p.count); assertEquals(listOf("R", "B", "G"), (0..2).map { i -> val c = p.draw(i).getPixel(200, 200); val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val l = android.graphics.Color.blue(c); if (r > g && r > l) "R" else if (l > g) "B" else "G" }) }
    }

    @Test fun `locked and broken files say why`() {
        fun why(n: String) = try { put(n); "" } catch (e: ImportProblem) { e.message!! }
        assertTrue(why("locked.azw"), "locked" in why("locked.azw")); assertTrue(why("x.cbr"), "damaged" in why("x.cbr"))
        for (n in listOf("palm.mobi", "huff.azw", "river.docx", "comic.cbz", "river.rtf", "river.fb2")) { val d = javaClass.getResourceAsStream("/books/$n")!!.readBytes(); for (cut in listOf(70, 200, d.size / 2, d.size - 40)) try { Importer(app).import(d.copyOf(cut).inputStream(), n) } catch (_: ImportProblem) {} }
    }

    @Test fun `awards are drawn at any size and look like the design`() {
        val a = store.awards(); val art = AwardArt(Fonts(app).face("schibsted")); val t = System.nanoTime(); art.draw(3, "20", "minutes", 460); println("AWARD 460px ${(System.nanoTime() - t) / 1000000} ms")
        val s = android.graphics.Bitmap.createBitmap(8 * 187, 2 * 220, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(s); c.drawColor(0xFF7896BE.toInt())
        listOf(3, 0, 110, 223, 300, 570, 840, 950, 60, 380, 600, 650, 480, 777, 999, 512).forEachIndexed { i, n -> c.drawBitmap(art.draw(n, a.all[n].big, a.all[n].small, 187), i % 8 * 187f, i / 8 * 220f, null) }
        for (n in 0 until 1000 step 7) assertEquals(60, art.draw(n, a.all[n].big, a.all[n].small, 60).width)
        System.getProperty("shots")?.let { d -> java.io.File(d, "awards.png").outputStream().use { s.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun `the dictionary knows words and their forms`() {
        val d = Dictionary(app); fun roots(w: String) = d.look(w).map { it.word.lowercase() }
        val t = System.nanoTime(); d.look("melancholy"); println("AWARD dictionary first look ${(System.nanoTime() - t) / 1000000} ms")
        assertEquals("ˈmɛlənˌkɑli", d.look("“Melancholy,”")[0].sound); assertTrue("sadness" in d.look("melancholy")[0].meanings[0].text)
        for ((w, r) in listOf("mice" to "mouse", "went" to "go", "walked" to "walk", "stories" to "story", "boxes" to "box", "stopping" to "stop", "captain’s" to "captain", "happily" to "happily", "leaves" to "leaf", "thou" to "thou", "The" to "the", "don’t" to "do", "zebras" to "zebra", "aardvark" to "aardvark")) if (w != "don’t") assertTrue("$w ${roots(w)}", r in roots(w))
        assertEquals("mice", d.look("mice")[0].asked); assertTrue(d.look("qzxv").isEmpty()); assertTrue(d.look("...").isEmpty()); assertTrue(d.look("happy")[0].meanings.any { "unhappy" in it.opposite })
        val common = "the quick brown captain walked slowly towards an open window because he had seen something strange moving among those dark trees while everyone else was sleeping and the women didn’t speak whenever he couldn’t".split(' '); assertEquals(emptyList<String>(), common.filter { d.look(it).isEmpty() })
    }

    @Test fun `words can be picked, stretched and highlighted`() = runBlocking {
        val b = Importer(app).import((1..40).joinToString("\n\n") { "The captain’s ship number $it sailed slowly towards the distant harbour under a melancholy sky." }.byteInputStream(), "sea.txt")
        Pages.make(app, b, PageStyle(600, 900, 1f, 22f, false, false, 0, 0)).use { p ->
            val found = ArrayList<Pick>(); for (y in 60..840 step 12) for (x in 30..570 step 10) p.wordAt(0, x.toFloat(), y.toFloat())?.let { k -> if (found.none { it.from == k.from }) found += k; val r = k.rects[0]; assertTrue("$x,$y in $r for ${k.text}", x in (r.left - 40).toInt()..(r.right + 14).toInt()) }
            assertTrue(found.any { it.text == "captain’s" }); assertTrue(found.any { it.text == "melancholy" }); assertTrue(found.none { it.text.isBlank() || ' ' in it.text }); assertNull(p.wordAt(0, 300f, 5f))
            val a = found.first { it.text == "captain’s" }; val z = found.first { it.text == "slowly" }; val both = p.stretch(a, z.rects[0].centerX(), z.rects[0].centerY()); assertEquals("captain’s ship number 1 sailed slowly", both.text); assertEquals(both.from to both.to, p.stretch(z, a.rects[0].centerX(), a.rects[0].centerY()).let { it.from to it.to })
            val clean = p.draw(0); val h = Highlight(both.from, both.to, 1, both.text, 0); p.highlights = listOf(h); val marked = p.draw(0); val q = both.rects[0]; assertNotEquals(clean.getPixel(q.left.toInt() + 3, q.top.toInt() + 3), marked.getPixel(q.left.toInt() + 3, q.top.toInt() + 3)); assertEquals(clean.getPixel(300, 700), marked.getPixel(300, 700)); assertEquals(h, p.highlightAt(0, q.centerX(), q.centerY())?.old)
        }
    }

    @Test fun `books from the right`() = runBlocking {
        val arabic = "كان الولد يمشي على ضفة النهر الطويل حتى غابت الشمس وراء الجبال البعيدة ثم عاد إلى بيته سعيدا."; val urdu = "وہ لڑکا دریا کے کنارے چلتا رہا یہاں تک کہ سورج پہاڑوں کے پیچھے ڈوب گیا اور پھر گھر لوٹ آیا۔"; val persian = "پسر در کنار رودخانه راه می‌رفت تا خورشید پشت کوه‌ها پنهان شد و سپس به خانه بازگشت."
        fun put(t: String, n: String, c: java.nio.charset.Charset = Charsets.UTF_8) = Importer(app).import((1..40).joinToString("\n\n") { t }.toByteArray(c).inputStream(), n)
        assertTrue(put(arabic, "a.txt").rtl); assertTrue(put(urdu, "u.txt").rtl); assertTrue(put(persian, "p.txt").rtl); assertFalse(put("The river ran on under the hills until the light failed.", "e.txt").rtl)
        val old = put(arabic, "old.txt", java.nio.charset.Charset.forName("windows-1256")); assertTrue(old.rtl); assertTrue(arabic in Importer.text(old)[0].body)
        assertTrue(Script.urdu(urdu)); assertFalse(Script.urdu(arabic)); assertFalse(Script.urdu(persian))
        val b = put(urdu, "u.txt"); assertEquals(b, Store.parse(Store.json(Memory(imported = listOf(b), sides = mapOf("x" to true), settings = Settings(day = 2, dark = 1, dim = true, hand = 3, strip = -5, power = .4f, mute = setOf("horror", "faith"))))).also { assertEquals(mapOf("x" to true), it.sides); assertEquals(Settings(day = 2, dark = 1, dim = true, hand = 3, strip = -5, power = .4f, mute = setOf("horror", "faith")), it.settings) }.imported[0])
        for (hand in 0..3) for (two in listOf(false, true)) Pages.make(app, b, PageStyle(700, 1000, 1f, 24f, false, two, 0, 0, true, hand)).use { p ->
            assertTrue("$hand ${p.count}", p.count in 2..60); val first = generateSequence(690) { it - 6 }.takeWhile { it > 0 }.firstNotNullOf { p.wordAt(0, it.toFloat(), 75f) }; assertEquals("the line starts on the right", "وہ", first.text); assertTrue(first.rects[0].left > 350)
            val next = generateSequence(first.rects[0].left.toInt() - 14) { it - 4 }.firstNotNullOf { p.wordAt(0, it.toFloat(), first.rects[0].centerY()) }; assertEquals("لڑکا", next.text); assertEquals("وہ لڑکا", p.stretch(first, next.rects[0].centerX(), next.rects[0].centerY()).text)
            val plain = p.draw(0); p.highlights = listOf(Highlight(first.from, next.to, 1, "", 0)); val m = p.draw(0); val r = first.rects[0]; val x = 700 - r.centerX().toInt(); assertNotEquals("marked, on a page drawn as in a mirror", plain.getPixel(x, r.top.toInt() + 3), m.getPixel(x, r.top.toInt() + 3))
        }
        val e = Importer(app).import(epub().let { z -> val out = ByteArrayOutputStream(); java.util.zip.ZipOutputStream(out).use { o -> java.util.zip.ZipInputStream(z.inputStream()).use { i -> while (true) { val n = i.nextEntry ?: break; o.putNextEntry(java.util.zip.ZipEntry(n.name)); o.write(String(i.readBytes(), Charsets.ISO_8859_1).replace("<spine", "<spine page-progression-direction=\"rtl\"").toByteArray(Charsets.ISO_8859_1)) } } }; out.toByteArray() }.inputStream(), "m.epub"); assertTrue(e.rtl)
        val f = Fonts(app); assertTrue(f.writes("personal/Alvi Nastaleeq.ttf", urdu)); assertFalse(f.writes("personal/Kamangir.otf", urdu)); assertTrue(f.writes("personal/Kamangir.otf", persian)); assertTrue(f.writes("personal/Gandhara Suls.ttf", arabic)); assertFalse(f.writes("personal/Gandhara Suls.ttf", "Moby")); assertFalse(f.writes("abril", arabic))
    }

    @Test fun `a backup brings everything back`() {
        val b = Importer(app).import(epub().inputStream(), "a.epub"); val pic = java.io.File(app.filesDir, "pictures").apply { mkdirs() }.resolve("p.webp").apply { writeText("picture") }
        val m = Memory(Settings(night = true, awake = false, folder = "content://x"), listOf(b), position = mapOf(b.id to 40), highlights = mapOf(b.id to listOf(Highlight(3, 9, 2, "a \"quoted\" bit", 20000))), visits = listOf(Visit(b.id, b.title, 1_700_000_000, 600, 12)), words = listOf("mouse"), covers = mapOf(b.id to CoverStyle(extras = listOf(Extra("picture:${pic.path}")))), days = mapOf(20000L to Day(60, 2)))
        val out = ByteArrayOutputStream(); val k = Backup(app); k.write(out, m); assertFalse("no device paths inside", app.filesDir.path in java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { z -> z.nextEntry; String(z.readBytes()).replace("\\/", "/") })
        java.io.File(b.filePath!!).delete(); pic.delete(); val back = k.read(out.toByteArray().inputStream()); assertEquals(m, back.copy(imported = m.imported)); assertEquals(b.filePath, back.imported.single().filePath); assertEquals(listOf("One", "Two"), Importer.text(back.imported.single()).map { it.title }); assertEquals("picture", pic.readText())
        // the daily one keeps seven days, and leaves out books that are gone
        val day = LocalDate.of(2026, 1, 1); for (i in 0L..9L) k.daily(m, day.plusDays(i)); assertEquals((9L downTo 3L).map { day.plusDays(it) }, k.saved.filter { it.year == 2026 && it.monthValue == 1 }); assertEquals(m, k.daily(day.plusDays(9)))
        java.io.File(b.filePath!!).delete(); assertTrue(k.daily(day.plusDays(9)).imported.isEmpty())
        // files that are not backups, or that try to write elsewhere, change nothing
        for (bad in listOf("rubbish".toByteArray(), epub(), out.toByteArray().copyOf(300))) assertThrows(ImportProblem::class.java) { k.read(bad.inputStream()) }
        val evil = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> for (n in listOf("books/../../evil", "../evil", "shared_prefs/evil", "bookworm.json")) { z.putNextEntry(ZipEntry(n)); z.write((if (n.endsWith("json")) Store.json(Memory()).toString() else "x").toByteArray()); z.closeEntry() } } }
        assertEquals(Memory(), k.read(evil.toByteArray().inputStream())); assertFalse(java.io.File(app.filesDir, "../evil").exists() || java.io.File(app.filesDir, "evil").exists())
    }

    @Test fun `memory survives saving`() {
        val b = Book("x1", "My \"file\"", "", "Mine", -123, Format.PDF, 12, 210, 297, coverPath = "/a.jpg", filePath = "/a.pdf")
        val m = Memory(Settings(true, true, 3, false), listOf(b), mapOf("x1" to 5), mapOf("x1" to .5f), listOf("x1"), mapOf("x1" to setOf(3, 9)), mapOf(20000L to Day(61, 4, true, false, 2)), mapOf("x1" to 20000L), mapOf(3 to 20000L), homes = mapOf("x1" to "Night reading"), things = mapOf("Mine" to listOf(Thing(0, "lamp", 1, true), Thing(1, "diya", 4, gap = 12.5f)), "Awards" to emptyList()), covers = mapOf("x1" to CoverStyle(binding = "gold", photo = "/p.webp"))).let { it.copy(settings = it.settings.copy(met = true)) }
        store.save(m); assertEquals(m, store.load())
    }

    @Test fun `a damaged save file is kept, not lost`() {
        java.io.File(app.filesDir, "bookworm.json").writeText("{oops"); assertEquals(Memory(), store.load())
        assertTrue(app.filesDir.list()!!.any { it.startsWith("bookworm-unreadable") })
    }

    @Test fun `epub is read in spine order`() {
        val b = Importer(app).import(epub().inputStream(), "whatever.bin"); val t = Importer.text(b)
        assertEquals("Sea & Sky", b.title); assertEquals("A. Writer", b.author); assertEquals(Format.EPUB, b.format)
        assertEquals(listOf("One", "Two"), t.map { it.title }); assertEquals("First “line”\nand more — done.\nSecond", t[0].body); assertEquals("Broken\nmarkup & all", t[1].body)
    }

    @Test fun `files that cannot be read say why`() {
        fun say(bytes: ByteArray, name: String) = assertThrows(ImportProblem::class.java) { Importer(app).import(bytes.inputStream(), name) }.message!!
        assertTrue("empty" in say(ByteArray(0), "a.txt")); assertTrue("Kindle" in say("BOOKMOBI".toByteArray(), "a.mobi"))
        assertTrue("locked" in say(epub(true), "a.epub")); assertTrue("damaged" in say("PK\u0003\u0004rubbish".toByteArray(), "a.epub")); assertTrue("not a kind" in say(ByteArray(5000), "a.dat"))
        assertEquals(0, java.io.File(app.filesDir, "books").list()!!.count { it.endsWith(".epub") })
    }

    @Test fun `plain text becomes chapters`() {
        val c = BookText.fromPlain("CHAPTER I\r\n\r\nIt was\r\na dark night.\r\n\r\nRain fell.\r\n\r\nChapter 2\r\n\r\nMorning.")
        assertEquals(listOf("CHAPTER I", "Chapter 2"), c.map { it.title }); assertEquals("It was a dark night.\nRain fell.", c[0].body)
    }

    @Test fun `ornaments stand where they are put`() {
        val books = testBooks(app, true).take(6).map { Stands.Volume(it, thick(it), 160f) }; val things = listOf(Thing(0, "lamp", 6), Thing(1, "fern", 6), Thing(2, "diya", 2)); val l = Lineup(books, things)
        fun order(t: List<Thing>) = Lineup(books, t).all.map { it.key }
        assertEquals(books.map { it.key }.take(2) + "t2" + books.map { it.key }.drop(2) + "t0" + "t1", l.all.map { it.key }); for ((a, b) in l.all.zipWithNext()) assertTrue(l.at[b.key]!! >= l.at[a.key]!! + a.w)
        assertEquals("t0", order(l.moved(0, 0f)).first()); assertEquals("t1", order(l.moved(1, l.at["t0"]!! - 8)).let { it[it.size - 2] }) // before the lamp
        val far = Lineup(books, l.moved(0, 900f)); assertEquals(900f, far.at["t0"]!!, .5f); assertEquals("the fern stays", l.at["t1"]!!, far.at["t1"]!!, .5f)
        val back = Lineup(books, far.moved(0, l.at[books[3].key]!! + 1)); assertEquals(3, back.things.first { it.id == 0 }.at); assertEquals(0f, back.things.first { it.id == 0 }.gap, 0f)
        for (x in 0..1400 step 35) for (id in 0..2) { val m = Lineup(books, far.moved(id, x.toFloat())); assertEquals(9, m.all.size); for ((a, b) in m.all.zipWithNext()) assertTrue(m.at[b.key]!! >= m.at[a.key]!! + a.w - .01f) }
    }

    @Test fun `books come first and piles hold more`() {
        val books = testBooks(app, true).map { Stands.Volume(it, thick(it), tall(it)) }; fun long(l: List<Stands>) = Lineup(l, emptyList()).end
        for (n in 0..80) for (room in listOf(500f, 900f, 1600f)) for (likes in listOf(false, true)) {
            val b = books.take(n); val l = piled(b, room, likes); assertEquals(b.map { it.key }.toSet(), l.flatMap { if (it is Stands.Pile) it.books else listOf(it) }.map { it.key }.toSet()); assertEquals(n, l.sumOf { it.count }); if (long(b) > room) assertTrue(long(l) <= long(b)); for (p in l.filterIsInstance<Stands.Pile>()) assertTrue(p.h <= 188)
        }
        val things = listOf(Thing(0, "lamp", 99, gap = Thing.AUTO), Thing(1, "fern", 3, gap = Thing.AUTO), Thing(2, "globe", 2, gap = 60f))
        for (n in 0..40) { val b = piled(books.take(n), 852f, true); val l = Lineup.fit(b, things, 900f); assertTrue(l.at.size == l.all.size); if (long(b) > 880) assertTrue(l.things.isEmpty()) else assertTrue("$n ${l.end}", l.end <= 901) }
        assertEquals("they all come back", 3, Lineup.fit(books.take(3), things, 900f).things.size)
    }

    /** A material is laid over a book's own cover; only a book without one is bound in it. */
    @Test fun `textures go over the cover`() {
        val p = Pictures(app); val b = testBooks(app).first { it.id == "treasure" }.let { b -> if (b.coverPath != null) b else testBooks(app).first { it.coverPath != null } }; val out = android.graphics.Bitmap.createBitmap(7 * 210, 6 * 310, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(out)
        val own = p.cover(b, 200, 300); fun hues(x: android.graphics.Bitmap) = android.graphics.Bitmap.createScaledBitmap(x, 10, 15, true).let { t -> (0 until 150).map { t.getPixel(it % 10, it / 10) } }
        fun far(x: android.graphics.Bitmap) = hues(x).zip(hues(own)).sumOf { (m, n) -> Math.abs(android.graphics.Color.red(m) - android.graphics.Color.red(n)) + Math.abs(android.graphics.Color.green(m) - android.graphics.Color.green(n)) + Math.abs(android.graphics.Color.blue(m) - android.graphics.Color.blue(n)) } / 450
        for ((i, m) in MATERIALS.withIndex()) { val over = p.cover(b, 200, 300, 0, CoverStyle(binding = m.first)); val bound = p.cover(b, 200, 300, 0, CoverStyle(binding = m.first, drawing = false)); println("AWARD ${m.second} over ${far(over)} bound ${far(bound)}"); assertTrue("${m.second}: the picture shows through, ${far(over)}", far(over) < 34); c.drawBitmap(over, i % 7 * 210f, i / 7 * 620f, null); c.drawBitmap(bound, i % 7 * 210f, i / 7 * 620f + 310, null) }
        System.getProperty("shots")?.let { d -> java.io.File(d, "textures.png").outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun `the spine has words of its own`() {
        val p = Pictures(app); val b = testBooks(app).first { it.coverPath != null }; val all = listOf(CoverStyle(), CoverStyle(sideTitle = ""), CoverStyle(sideTitle = "Another name"), CoverStyle(sideNote = "R. L. Stevenson"), CoverStyle(sideTitle = "", sideNote = "Volume II"), CoverStyle(sideTitle = "کلیات اقبال", sideNote = "علامہ اقبال"), CoverStyle(sideTitle = "Another name", sideNote = "Someone", sideWay = 2),
            CoverStyle(sideTitle = "The Sea Cook", sideNote = "Vol. 3", sideWay = 3), CoverStyle(sideTitle = "A much longer name that has to go on two lines", sideNote = "A. Writer", sideTop = "Ten stars", sideLow = "Ten stars", sideInk = 0xFFE9C678.toInt()), CoverStyle(sideTitle = "دیوان حافظ", sideWay = 1, sideBack = "Paisleys", sideInk = 0xFFE9C678.toInt()))
        val s = android.graphics.Bitmap.createBitmap(all.size * 110, 460, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(s); c.drawColor(-1); val seen = HashSet<Int>()
        all.forEachIndexed { i, st -> val x = p.cover(b, 300, 440, 90, st); c.drawBitmap(x, i * 110f, 0f, null); val px = IntArray(x.width * x.height); x.getPixels(px, 0, x.width, 0, 0, x.width, x.height); assertTrue("spine $i looks like another", seen.add(px.contentHashCode())); assertEquals(st, CoverStyle.parse(org.json.JSONObject(st.json().toString()))) }
        System.getProperty("shots")?.let { d -> java.io.File(d, "spinewords.png").outputStream().use { s.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        val gold = 0xFFE9C678.toInt(); val fronts = listOf(CoverStyle(faceArt = "Damask"), CoverStyle(faceArt = "Interlace", faceBand = "Zellige", faceInk = gold, drawing = false), CoverStyle(faceBand = "Palmettes", faceInk = gold, drawing = false), CoverStyle(faceArt = "Shell", faceInk = gold, drawing = false), CoverStyle(faceBand = "Bee", faceArt = "Waves", faceSize = 1.6f, faceDepth = .7f, faceInk = -1, drawing = false), CoverStyle(faceArt = "Hemp leaf", faceSize = .5f, faceInk = gold, binding = "leather", drawing = false))
        val f = android.graphics.Bitmap.createBitmap(fronts.size * 310, 440, android.graphics.Bitmap.Config.ARGB_8888); val fc = android.graphics.Canvas(f); fc.drawColor(-1)
        fronts.forEachIndexed { i, st -> fc.drawBitmap(p.cover(b, 300, 440, 0, st), i * 310f, 0f, null); assertEquals(st, CoverStyle.parse(org.json.JSONObject(st.json().toString()))) }
        System.getProperty("shots")?.let { d -> java.io.File(d, "fronts.png").outputStream().use { f.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun `every design is drawn`() {
        assertEquals(DESIGNS.flatMap { it.all }.size, DESIGNS.flatMap { it.all }.distinct().size); for (g in DESIGNS) {
            val n = g.all.size; val s = android.graphics.Bitmap.createBitmap(n.coerceAtMost(8) * 190, (n + 7) / 8 * 190, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(s); c.drawColor(-1); val ink = android.graphics.Paint(1).apply { color = 0xFF1B2130.toInt() }
            g.all.forEachIndexed { i, k -> val t = System.nanoTime(); val p = design(k, android.graphics.RectF(0f, 0f, 170f, 170f), if (k in WEAVES) .62f else 1f, k in WEAVES)!!; val ms = (System.nanoTime() - t) / 1000000; if (ms > 60) println("AWARD slow $k $ms ms"); val r = android.graphics.RectF(); p.computeBounds(r, true); assertTrue("$k $r", r.width() > 60 && r.height() > 60 && r.left > -14 && r.right < 184 && r.top > -14 && r.bottom < 184); c.save(); c.translate(i % 8 * 190f + 10, i / 8 * 190f + 10); c.drawPath(p, ink); c.restore() }
            System.getProperty("shots")?.let { d -> java.io.File(d, "design-${g.name.take(6).trim()}.png").outputStream().use { s.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }

    @Test fun `spines take every design`() {
        val p = Pictures(app); val b = testBooks(app).first { it.coverPath != null }; val all = (STAMPS + WEAVES); val s = android.graphics.Bitmap.createBitmap(18 * 100, ((all.size + 17) / 18) * 460, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(s)
        all.forEachIndexed { i, k -> val t = System.nanoTime(); val st = CoverStyle(binding = MATERIALS[i % 8].first, sideTop = k, sideLow = k, sideBack = if (i % 5 == 4) k else null, sideInk = if (i % 2 == 0) 0xFFE9C678.toInt() else null, bands = "line"); val x = p.cover(b, 300, 440, 90, st); println("AWARD design $k ${(System.nanoTime() - t) / 1000000} ms"); c.drawBitmap(x, i % 18 * 100f, i / 18 * 460f, null); assertEquals(st, CoverStyle.parse(org.json.JSONObject(st.json().toString()))); assertNotNull(k, design(k, android.graphics.RectF(0f, 0f, 90f, 90f), 1f, true)) }
        System.getProperty("shots")?.let { d -> java.io.File(d, "spines.png").outputStream().use { s.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        // a title can stand anywhere, and never leaves the cover
        for (x in listOf(0f, .3f, 1f)) for (y in listOf(0f, .5f, 1f)) assertEquals(300, p.cover(b, 300, 440, 0, CoverStyle(title = "A long title for a cover", titleX = x, titleY = y)).width)
    }

    @Test fun `updating keeps the reader's own books and drops the samples`() {
        val b = Book("x1", "Mine", "", "My files", -123, Format.PDF, 12, 210, 297, filePath = "/a.pdf"); val old = Store.json(Memory(imported = listOf(b), recent = listOf("treasure", "x1"), position = mapOf("treasure" to 4, "x1" to 7), progress = mapOf("treasure" to 1f, "x1" to .5f), days = mapOf(20000L to Day(61, 4))))
        for (k in listOf("homes", "things")) old.remove(k); for (k in listOf("paper", "photo", "met")) old.getJSONObject("settings").remove(k); old.put("hidden", org.json.JSONArray(listOf("pride")))
        java.io.File(app.filesDir, "bookworm.json").writeText(old.toString()); val m = store.load(); assertEquals(listOf(b), m.imported); assertEquals(7, m.position["x1"]); assertEquals(1, m.days.size); assertFalse(m.settings.met)
        val model = AppModel(app); assertEquals(listOf("x1"), model.books.map { it.id }); assertEquals(listOf("Continue", "Mine", "Awards"), model.sections.map { it.key }); assertEquals(listOf("x1"), model.sections[0].books.map { it.id })
    }

    @Test fun `awards follow real reading`() {
        val books = testBooks(app, true); val a = store.awards(); val mon = LocalDate.of(2026, 2, 2).toEpochDay()
        assertTrue(a.earned(Memory(), books).isEmpty())
        val m = Memory(days = (0L..6L).associate { mon + it to Day(25 * 60, 10, it == 0L) }, finished = mapOf("treasure" to mon))
        val best = a.best(m, books)
        assertEquals(25, best[0]); assertEquals(7, best[4]); assertEquals(7, best[6]); assertEquals(1, best[8]); assertEquals(70, best[10]); assertEquals(1, best[12]); assertEquals(1, best[14]); assertEquals(1, best[18])
        val got = a.earned(m, books); assertTrue(got.isNotEmpty()); assertTrue(got.none { a.all[it].set in listOf(1, 3) })
        got.filter { a.all[it].set == 0 }.forEach { assertTrue(a.all[it].goal <= 25) }
    }

    @Test fun `every part of a book lands on exactly one page`() = runBlocking {
        val body = (1..400).joinToString("\n") { "Paragraph $it. " + "The quick brown fox jumps over the lazy dog. ".repeat(it % 7 + 1) }
        for ((w, two) in listOf(1080 to false, 1280 to true)) for (size in listOf(47f, 70f)) {
            val chapters = Pages.split(listOf(Chapter("One", body), Chapter("Two", "Short.")), 20_000)
            val p = TextPages(app, testBooks(app, true)[0], PageStyle(w, 1700, 2.6f, size, false, two, 60, 0), chapters).also { it.build() }
            val all = (0 until p.count).joinToString("") { p.textOf(it) }
            assertEquals(chapters.joinToString("") { (if (it.title.isEmpty()) "" else it.title + "\n") + it.body }, all)
            for (i in 0 until p.count) assertEquals(i, p.pageAt(p.positionOf(i)))
        }
    }

    @Test fun `a very long book opens fast`() = runBlocking {
        val line = "Shall I compare thee to a summer's day? Thou art more lovely and more temperate, and often is his gold complexion dimmed."; val f = java.io.File(app.filesDir, "long.epub")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z -> fun put(n: String, t: String) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"b.opf\"/></rootfiles></container>")
            put("b.opf", "<package><metadata><title>Long</title></metadata><manifest>" + (1..45).joinToString("") { "<item id=\"c$it\" href=\"c$it.html\"/>" } + "</manifest><spine>" + (1..45).joinToString("") { "<itemref idref=\"c$it\"/>" } + "</spine></package>")
            for (i in 1..45) put("c$i.html", "<html><body><h1>Play $i</h1>" + (1..1000).joinToString("") { "<p>$it $line</p>" } + "</body></html>") }
        val b = Book("long1", "Long", "", "Mine", 0, Format.EPUB, 3000, 130, 200, filePath = f.path); val s = PageStyle(1000, 1600, 2f, 40f, false, true, 0, 0)
        Shelved.forget(app, b); fun open(st: PageStyle) = runBlocking { val t = System.nanoTime(); val p = Pages.make(app, b, st); p.draw(p.pageAt(2_000_000)); p to (System.nanoTime() - t) / 1_000_000 }
        val t = System.nanoTime(); val l = Importer.text(b); val read = (System.nanoTime() - t) / 1_000_000; val (a, first) = open(s); val (c, second) = open(s); val (d, night) = open(s.copy(dark = true))
        println("AWARD long book: ${l.sumOf { it.body.length }} letters, ${a.count} pages, reading alone $read ms, first $first ms, again $second ms, dark $night ms on ${Runtime.getRuntime().availableProcessors()} cores")
        assertEquals(a.count, c.count); assertEquals(a.count, d.count); for (i in 0 until a.count step 97) { assertEquals(a.positionOf(i), c.positionOf(i)); assertEquals(a.textOf(i), c.textOf(i)) }
        assertTrue("$second of $first", second * 2 < first)
        val big = Pages.make(app, b, s.copy(textPx = 60f)); assertTrue(big.count > a.count); f.writeBytes(f.readBytes().copyOf()); f.setLastModified(1_000_000); assertEquals(a.count, Pages.make(app, b, s).count)
    }

    @Test fun `paper folds without stretching`() {
        val f = Fold(400f, 600f, Offset(400f, 600f), Offset(250f, 420f))
        assertEquals(250f, f.mirror(Offset(400f, 600f)).x, .1f); assertEquals(420f, f.mirror(Offset(400f, 600f)).y, .1f)
        for (s in listOf(Offset(0f, 0f), Offset(0f, 600f))) for (p in listOf(Offset(-900f, 0f), Offset(100f, -700f))) assertTrue((Fold.reach(p, Offset(400f, 300f), 600f) - s).getDistance() <= (Offset(400f, 300f) - s).getDistance() + 12f)
        val t = Turn(true, 400f, 600f, 500f, 0, 1); var n = 0; while (!t.step(.016f)) { assertTrue(n++ < 200) }; assertTrue(t.lands); assertEquals(1f, t.gone, .01f)
    }

    @Test fun `paper sound is audible and never clips hard`() {
        val s = PaperSound.rustle(); val rms = Math.sqrt(s.sumOf { it.toDouble() * it } / s.size); assertTrue("rms $rms", rms in 500.0..9000.0)
        assertTrue(s.count { Math.abs(it.toInt()) >= 32000 } < s.size / 100); assertTrue(PaperSound.pat(s).maxOf { Math.abs(it.toInt()) } > 1500)
    }
}
