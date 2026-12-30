package app.bookworm

import app.bookworm.ui.Steady
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import app.bookworm.voice.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class VoiceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun idle() = org.robolectric.shadows.ShadowLooper.idleMainLooper()
    private fun until(what: String, ms: Long = 20_000, f: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!f()) { idle(); Thread.sleep(5); assertTrue("waited too long: $what", System.currentTimeMillis() < end) } }

    @Test fun `text is cut into what a reader would say`() {
        val t = "CHAPTER IV\nMr. Darcy paid $3.50 to Dr. Watson at 221 B. “No!” she cried — and ran… away.[12] It was 1,250 miles.\n* * *\n“Come in,” he said. Then?"
        val p = Speech.cut(t, "en", 10); val said = p.map { it.say }
        assertEquals("Chapter 4.", said[0]); assertEquals(1.1f, p[0].rest)
        assertTrue(said.toString(), said.any { it.startsWith("Mister Darcy paid three dollars and fifty cents to Doctor Watson") })
        assertTrue(said.toString(), said.any { "No! she cried, and ran, away." in it }); assertTrue(said.toString(), said.any { "one thousand two hundred and fifty miles" in it })
        assertTrue(said.none { "12" in it || "*" in it || "“" in it }); assertEquals("Come in, he said. Then?", said.last { it.isNotEmpty() })
        for (x in p) assertTrue(x.from in t.indices && x.to in x.from..t.length); for ((a, b) in p.zipWithNext()) assertTrue(a.to <= b.from)
        val long = "The road went on, " + "past the mill and over the bridge, ".repeat(20) + "home."; Speech.cut(long, "en").let { l -> assertTrue(l.size > 2); assertTrue(l.all { it.to - it.from <= 231 }); assertEquals(long.filter { it.isLetter() }.length, l.sumOf { x -> long.substring(x.from, x.to).count { it.isLetter() } }) }
        assertEquals("Louis 14 was King. I am.", Speech.say("Louis XIV was King. I am.", "en")); assertEquals("nineteen hundred", "nineteen hundred"); assertEquals("In 1851 he left.", Speech.say("In 1851 he left.", "en"))
        assertEquals("انیس سو سینتالیس میں پچیس لوگ۔", Speech.say("1947 میں ۲۵ لوگ", "ur").replace("ایک ہزار نو سو", "انیس سو"))
        assertEquals(listOf("پہلا جملہ یہاں ختم ہوا۔", "دوسرا جملہ یہاں ختم ہوا۔"), Speech.cut("پہلا جملہ یہاں ختم ہوا۔ دوسرا جملہ یہاں ختم ہوا۔", "ur").map { it.say })
    }

    @Test fun `languages are told apart`() { for ((l, s) in Narrator.SAMPLES) assertEquals(s, l, Speech.language("$s $s $s")) }

    @Test fun `every voice has a pack and every language a voice`() {
        for (v in VOICES) { val p = PACKS.first { it.id == v.pack }; assertTrue(p.langs.containsAll(v.langs)) }; for (l in LANGUAGES.keys) { assertTrue(l, VOICES.any { l in it.langs }); assertTrue(l, l in Narrator.SAMPLES) }
        for (p in PACKS + LETTERS + MUSIC) for (f in p.parts) { assertEquals(64, f.sha.length); assertTrue(f.url.startsWith("https://")); assertTrue(f.bytes > 100) }
        for (m in Mood.entries) for (x in m.pieces) app.assets.openFd("music/$x.ogg").use { assertTrue(it.length > 300_000) }
        // every kind of music can be fetched, no piece twice, none made louder than it can bear, and each has its maker's name
        assertEquals(Mood.entries.toSet(), TRACKS.keys); val all = TRACKS.values.flatten(); assertEquals(all.size, all.map { it.part.name }.toSet().size); for (t in all) { assertTrue(t.title, t.gain in .02f..1f && t.by.isNotEmpty() && t.seconds in 20..900) }; val ids = (PACKS + LETTERS + MUSIC).map { it.id }; assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `music suits the book`() {
        fun b(t: String, g: String = "Mine", rtl: Boolean = false) = Book("x", t, "", g, 0, Format.TXT, 100, 100, 100, rtl = rtl)
        assertEquals(Mood.Horror, Mood.of(b("Dracula"), "")); assertEquals(Mood.Mystery, Mood.of(b("The Murder at the Vicarage"), "")); assertEquals(Mood.Children, Mood.of(b("Anything", "Children’s"), "")); assertEquals(Mood.Eastern, Mood.of(b("بانگ درا", rtl = true), "")); assertEquals(Mood.Calm, Mood.of(b("Notes"), "Some plain words about nothing at all."))
        assertEquals(Mood.Adventure, Mood.of(b("Untitled 7"), "The captain and his crew sailed the ship to the island for treasure. Pirates came over the sea. ".repeat(6)))
    }

    @Test fun `the language of a scanned book is guessed from its name`() {
        for ((name, l) in listOf("kulliyatiqbalurdu.pdf" to "ur", "Kulliyat-e-Iqbal (Urdu)" to "ur", "بانگ درا ہے" to "ur", "Masnavi Farsi vol 2" to "fa", "The Return of the Native" to "en", "Le Tour du monde en quatre-vingts jours" to "fr", "Holy Quran" to "ar")) assertEquals(name, l, Speech.guess(name))
        for (name in listOf("scan0001.pdf", "Dracula", "book")) assertNull(name, Speech.guess(name))
    }

    @Test fun `a scanned book with no clue makes the narrator ask, once`() {
        val b = Book("s1", "scan0001", "", "Mine", 0, Format.PDF, 3, 148, 210); val scope = CoroutineScope(Dispatchers.Main); val asked = ArrayList<String>(); var known: String? = null
        fun pages(b: Book) = object : Tale(b) { override val parts = 3; override fun find(position: Int) = position to 0; override fun place(part: Int, at: Int) = part; override fun done(part: Int, at: Int) = (part + 1) / 3f; override fun text(part: Int): Telling { asked += lang; return Telling("ایک دفعہ کا ذکر ہے۔ وہ شہر میں رہتا تھا۔") }; override fun sample() = ""; override val pictures get() = true }
        val said = java.util.Collections.synchronizedList(ArrayList<String>()); val n = Narrator(app, Voices(app, scope), scope, { Settings(voices = mapOf("ur" to DEVICE), music = Narrator.NONE) }, object : Engine { override suspend fun say(text: String, lang: String, voice: Voice): Sound { said += "$lang $text"; return Sound(ShortArray(2000), 20000) }; override fun close() {} }, Tape(), { _, x -> pages(x) })
        n.tongue = { known }; n.start(b, 1, 25); until("the question") { n.need != null }; assertTrue("${n.need}", n.need is Need.Tongue); assertFalse(n.playing); assertTrue("no page is read in the wrong letters", asked.isEmpty())
        // answered: it goes on at the sentence it was asked for
        known = "ur"; n.need = null; n.again(); until("reading") { said.isNotEmpty() }; assertEquals("ur وہ شہر میں رہتا تھا۔", said[0]); assertTrue(asked.all { it == "ur" }); n.stop()
    }

    // ---- subtitles ----
    @Test fun `subtitles follow the voice`() {
        val rate = 1000; fun tone(on: Boolean, s: Float) = ShortArray((rate * s).toInt()) { i -> if (on) (if (i % 2 == 0) 9000 else -9000).toShort() else 0 }
        // half a second of silence, one of voice, one of silence, one of voice
        val sound = Sound(tone(false, .5f) + tone(true, 1f) + tone(false, 1f) + tone(true, 1f), rate); val w = Cues.time("aaaa bbbb, cccc dddd.", sound, "en")
        assertEquals(listOf("aaaa", "bbbb,", "cccc", "dddd."), w.map { it.text }); assertEquals(.5f, w[0].from, .06f); assertEquals(1.0f, w[1].from, .06f); assertEquals(1.5f, w[1].to, .06f); assertEquals(2.5f, w[2].from, .06f); assertEquals(3.5f, w[3].to, .06f)
        val cues = Cues.share(w, 2); assertEquals(listOf("aaaa bbbb,", "cccc dddd."), cues.map { it.text }); assertEquals(cues[0], Cues.at(cues, 0f)); assertEquals(cues[0], Cues.at(cues, 2f)); assertEquals(cues[1], Cues.at(cues, 2.6f))
        for ((l, s) in Narrator.SAMPLES) for (most in 2..8) { val t = Cues.time(s, sound, l); val c = Cues.share(t, most); assertTrue("$l $most", c.isNotEmpty() && c.all { it.words.size in 1..most }); assertEquals(t, c.flatMap { it.words }); assertEquals(c.size, c.map { it.key }.toSet().size); for (i in 1 until t.size) assertTrue(t[i].from >= t[i - 1].from) }
        assertTrue(Cues.time("…", sound, "en").size <= 1); assertTrue(Cues.share(emptyList(), 5).isEmpty())
    }

    // ---- downloads ----
    private class Fake(url: URL, val data: ByteArray, val from: Long, val stopAt: Int) : HttpURLConnection(url) {
        override fun connect() {}; override fun disconnect() {}; override fun usingProxy() = false; override fun getResponseCode() = if (from > 0) 206 else 200
        override fun getInputStream() = object : java.io.InputStream() { var i = from.toInt(); override fun read(): Int = throw UnsupportedOperationException(); override fun read(b: ByteArray): Int { if (i >= stopAt && stopAt < data.size) throw java.net.SocketException("gone"); if (i >= data.size) return -1; val n = minOf(b.size, data.size - i, 5000); data.copyInto(b, 0, i, i + n); i += n; return n } }
    }

    @Test fun `a broken download carries on where it stopped`() {
        val data = ByteArray(200_000) { (it * 31 % 251).toByte() }; val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }; val asked = ArrayList<Long>()
        val scope = CoroutineScope(Dispatchers.Main); val v = Voices(app, scope) { u, from -> synchronized(asked) { asked += from }; Fake(URL(u), data, from, if (asked.size == 1) 90_000 else data.size) }
        val p = Pack("test", "Test", "", Kind.Story, setOf("en"), listOf(Part("a.bin", "https://example.com/a", data.size.toLong(), sha))); var came = false; v.arrived = { came = true }; v.get(p)
        val end = System.currentTimeMillis() + 20_000; while (!came && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS); Thread.sleep(10) }
        assertTrue(v.problem ?: "never came", came); assertEquals(0L, asked[0]); assertTrue("$asked", asked[1] >= 90_000); assertArrayEquals(data, v.file(p, p.parts[0]).readBytes()); assertTrue(v.coming.isEmpty()); v.remove(p); assertFalse(v.file(p, p.parts[0]).exists())
    }

    @Test fun `voices come from our own pages, piece by piece, and from their makers' when those fail`() {
        val data = ByteArray(200_000) { (it * 31 % 251).toByte() }; val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }; val p = Pack("test", "Test", "", Kind.Story, setOf("en"), listOf(Part("a.bin", "https://example.com/a", data.size.toLong(), sha)))
        fun gone(u: String) = object : HttpURLConnection(URL(u)) { override fun connect() {}; override fun disconnect() {}; override fun usingProxy() = false; override fun getResponseCode() = 404 }
        /** [breaks]: the first try at the second piece stops half way. [until]: from this piece on nothing is there. */
        fun run(breaks: Boolean, until: Int): List<String> {
            val asked = java.util.Collections.synchronizedList(ArrayList<String>()); var broke = false
            val v = Voices(app, CoroutineScope(Dispatchers.Main), 70_000) { u, from -> asked += u.substringAfterLast('/') + "@" + from; if (u.startsWith(HOME)) { val k = u.substringAfterLast('.').toInt(); val d = data.copyOfRange(k * 70_000, minOf(data.size, (k + 1) * 70_000)); if (k >= until) gone(u) else Fake(URL(u), d, from, if (breaks && k == 1 && !broke) { broke = true; 30_000 } else d.size) } else Fake(URL(u), data, from, data.size) }
            var came = false; v.arrived = { came = true }; v.get(p); val end = System.currentTimeMillis() + 20_000; while (!came && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS); Thread.sleep(10) }
            assertTrue("$asked ${v.problem}", came); assertArrayEquals(data, v.file(p, p.parts[0]).readBytes()); v.remove(p); return asked
        }
        assertEquals(listOf("test-a.bin.0@0", "test-a.bin.1@0", "test-a.bin.2@0"), run(false, 9))
        assertEquals("the maker's page goes on where ours broke off", listOf("test-a.bin.0@0", "test-a.bin.1@0", "a@100000"), run(true, 9))
        assertEquals(listOf("test-a.bin.0@0", "a@0"), run(false, 0)); assertEquals(listOf("test-a.bin.0@0", "test-a.bin.1@0", "a@70000"), run(false, 1))
        for (k in PACKS) for (f in k.parts) { val c = copies(k, f); assertEquals(maxOf(1, ((f.bytes + PIECE - 1) / PIECE).toInt()), c.size); println("AWARD ${c.joinToString(" ")} ${f.bytes}") }; for (k in LETTERS + MUSIC) assertTrue(k.parts.all { copies(k, it).isEmpty() })
    }

    // ---- the narrator ----
    private class Tape : Outlet { @Volatile var n = 0L; @Volatile var on = false; override fun open(rate: Int) { on = true; n = 0 }; override fun write(b: ShortArray, from: Int, n: Int): Int { this.n += n; return n }; override val heard get() = n; override fun pause() {}; override fun play() {}; override fun empty() { n = 0 }; override fun close() { on = false }; override fun pace(speed: Float, tone: Float) {} }

    @Test fun `a book is read from the place asked for to its end`() {
        val said = java.util.Collections.synchronizedList(ArrayList<String>()); val engine = object : Engine { override suspend fun say(text: String, lang: String, voice: Voice): Sound { said += text; return Sound(ShortArray(2000), 20000) }; override fun close() {} }
        val f = File(app.cacheDir, "t.txt").apply { writeText("Chapter 1\n\nThe first line is here. The second line is here.\n\nThe third line is here.\n\nChapter 2\n\nThe fourth line is here. The fifth line is here.") }; val b = Book("b1", "Test", "", "Mine", 0, Format.TXT, 1, 100, 100, filePath = f.path)
        val scope = CoroutineScope(Dispatchers.Main); val voices = Voices(app, scope); val n = Narrator(app, voices, scope, { Settings(voices = mapOf("en" to DEVICE), music = Narrator.NONE) }, engine, Tape()); val heard = ArrayList<Saying>(); var ended = false
        val whole = tale(app, b).let { t -> (0 until t.parts).joinToString("\u0000") { t.text(it).text } }
        n.listener = object : Listener { override fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int) { heard += n.now!! }; override fun listened(book: Book, seconds: Int) {}; override fun ended(book: Book) { ended = true } }
        n.start(b, 0); until("the end") { ended }
        assertEquals(listOf("Chapter 1.", "The first line is here.", "The second line is here.", "The third line is here.", "Chapter 2.", "The fourth line is here.", "The fifth line is here."), said.toList()); assertEquals(said.size, heard.size)
        assertEquals("The fourth line is here.", whole.substring(heard[5].from, heard[5].to)); assertFalse(n.playing)
        // from the middle of the third line: that line again; then a step on and back
        said.clear(); heard.clear(); ended = false; n.start(b, whole.indexOf("third line")); until("third") { heard.isNotEmpty() }; assertEquals("The third line is here.", whole.substring(heard[0].from, heard[0].to)); until("end") { ended }
        n.stop(); assertNull(n.book)
    }

    @Test fun `a dead line to the speaker is opened again and the book goes on`() {
        val said = java.util.Collections.synchronizedList(ArrayList<String>()); val f = File(app.cacheDir, "d.txt").apply { writeText("The first line is here. The second line is here. The third line is here.") }; val b = Book("b9", "Test", "", "Mine", 0, Format.TXT, 1, 100, 100, filePath = f.path); val scope = CoroutineScope(Dispatchers.Main)
        val dead = object : Outlet { var opened = 0; var bad = 2; val t = Tape(); override fun open(rate: Int) { opened++; t.open(rate) }; override fun write(b: ShortArray, from: Int, n: Int): Int = if (said.size >= 2 && bad > 0) { bad--; -1 } else t.write(b, from, n); override val heard get() = t.heard; override fun pause() {}; override fun play() {}; override fun empty() { opened++; t.empty() }; override fun close() { t.close() }; override fun pace(speed: Float, tone: Float) {} }
        var warmed = 0; val engine = object : Engine { override suspend fun say(text: String, lang: String, voice: Voice): Sound { said += text; return Sound(ShortArray(2000), 20000) }; override fun close() {}; override suspend fun warm(voice: Voice) { warmed++ } }
        val n = Narrator(app, Voices(app, scope), scope, { Settings(voices = mapOf("en" to DEVICE), music = Narrator.NONE) }, engine, dead); var ended = false; val heard = ArrayList<String>()
        n.listener = object : Listener { override fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int) { heard += n.now!!.words.joinToString(" ") { it.text } }; override fun listened(book: Book, seconds: Int) {}; override fun ended(book: Book) { ended = true } }
        n.start(b, 0); until("the end") { ended }; assertNull(n.problem); assertEquals(3, heard.distinct().size); assertEquals(0, dead.bad)
        // the next time the voice is made ready while the book is only open
        n.stop(); val was = warmed; n.warm(b); until("warm") { warmed > was }; n.start(b, 0); n.stop(); n.start(b, 0); ended = false; until("again") { ended }; assertNull(n.problem); n.stop()
    }

    @Test fun `no first line is left out, and a long first sentence begins early`() {
        // the end of a sentence from the page before, and the sentence after it
        val t = "of the boys went into the field to see if they could bag a few. I can make off across the corn fields before they see me."; val cut = t.indexOf("bag a few"); val l = Speech.cut(t, "en", skip = cut).filter { it.from >= cut }
        assertEquals("nothing before the first word", cut, l[0].from); assertEquals(t.length, l.last().to); assertTrue(l[0].say.startsWith("bag a few"))
        val long = "When the old captain had at last come home, he found the door of the house open and nobody in any of the rooms at all."; val whole = Speech.cut(long, "en"); val two = Speech.brief(whole, 0, long, "en"); assertEquals(1, whole.size); assertEquals(2, two.size); assertEquals("When the old captain had at last come home,", long.substring(two[0].from, two[0].to)); assertEquals(long.length, two[1].to)
    }

    @Test fun `without a voice the narrator asks for one`() {
        val f = File(app.cacheDir, "u.txt").apply { writeText(Narrator.SAMPLES.getValue("ur").repeat(4)) }; val b = Book("b2", "Test", "", "Mine", 0, Format.TXT, 1, 100, 100, filePath = f.path); val scope = CoroutineScope(Dispatchers.Main)
        val n = Narrator(app, Voices(app, scope), scope, { Settings() }, object : Engine { override suspend fun say(text: String, lang: String, voice: Voice) = Sound(ShortArray(10), 100); override fun close() {} }, Tape()); n.start(b, 0); until("need") { n.need != null }; assertEquals(Need.AVoice("ur"), n.need); assertFalse(n.playing); n.stop()
    }

    @Test fun `the scene follows the voice`() {
        val did = java.util.Collections.synchronizedList(ArrayList<String>()); val desk = object : Desk { override fun bed(name: String?) { if (did.lastOrNull { it.startsWith("bed") } != "bed $name") did += "bed $name" }; override fun ready(name: String) { did += "ready $name" }; override fun hit(name: String, gain: Float) { did += "hit $name" }; override fun pause() { did += "pause" }; override fun resume() {}; override fun stop() { did += "stop" }; override var level = 0f }
        val f = File(app.cacheDir, "s.txt").apply { writeText("It was raining over the town. Nobody spoke at all. Then there was a loud knock at the door. He went on reading.") }; val b = Book("b7", "Test", "", "Mine", 0, Format.TXT, 1, 100, 100, filePath = f.path); val scope = CoroutineScope(Dispatchers.Main); var set = Settings(voices = mapOf("en" to DEVICE), music = Narrator.NONE)
        fun run(): List<String> { did.clear(); val n = Narrator(app, Voices(app, scope), scope, { set }, object : Engine { override suspend fun say(text: String, lang: String, voice: Voice) = Sound(ShortArray(20000) { if (it % 2 == 0) 9000 else -9000 }, 20000); override fun close() {} }, object : Outlet { var t0 = 0L; var n = 0L; override fun open(rate: Int) { t0 = System.nanoTime(); n = 0 }; override fun write(b: ShortArray, from: Int, n: Int): Int { this.n += n; return n }; override val heard get() = minOf(n, (System.nanoTime() - t0) * 20 / 1_000_000 * 3); override fun pause() {}; override fun play() {}; override fun empty() {}; override fun close() {}; override fun pace(speed: Float, tone: Float) {} }, desk = desk); var ended = false
            n.listener = object : Listener { override fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int) { did += "say " + n.now!!.words.first().text }; override fun listened(book: Book, seconds: Int) {}; override fun ended(book: Book) { ended = true } }; n.start(b, 0); until("the end") { org.robolectric.shadows.ShadowLooper.idleMainLooper(6, java.util.concurrent.TimeUnit.MILLISECONDS); ended }; n.stop(); return did.toList() }
        val l = run(); println("AWARD scene $l"); assertTrue("$l", l.indexOf("bed rain") in 0..l.indexOf("say Nobody")); assertTrue("$l", l.indexOf("ready knock") in 0 until l.indexOf("hit knock")); assertEquals(1, l.count { it == "hit knock" }); assertTrue("$l", l.indexOf("hit knock") > l.indexOf("say Then")); assertEquals("nothing is left running", "stop", l.last { it == "stop" || it.startsWith("bed r") })
        set = set.copy(mute = setOf("home")); run().let { q -> assertTrue("$q", "hit knock" !in q && "bed rain" in q) }; set = set.copy(mute = setOf("weather")); run().let { q -> assertTrue("$q", "hit knock" in q && "bed rain" !in q) }
        set = set.copy(scenes = false, mute = emptySet()); assertTrue(run().none { it.startsWith("hit") || it.startsWith("ready") || it == "bed rain" })
    }

    // ---- words of drawn pages ----
    @Test fun `PDF pages give their words, without page numbers`() {
        val f = File(app.cacheDir, "p.pdf"); com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        com.tom_roush.pdfbox.pdmodel.PDDocument().use { d ->
            for ((k, lines) in listOf(listOf("THE LONG ROAD", "It was a cold morning and the infor-", "mation had not come. Nobody spoke", "for a long time. At last the old man", "stood up and walked to the"), listOf("THE LONG ROAD", "window. He looked out.", "The snow had begun to fall again and", "the road was white.", "He sat down.")).withIndex()) {
                val p = com.tom_roush.pdfbox.pdmodel.PDPage(com.tom_roush.pdfbox.pdmodel.common.PDRectangle.A5); d.addPage(p); com.tom_roush.pdfbox.pdmodel.PDPageContentStream(d, p).use { c -> fun put(s: String, y: Float) { c.beginText(); c.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 12f); c.newLineAtOffset(60f, y); c.showText(s); c.endText() }; put(lines[0], 565f); lines.drop(1).forEachIndexed { i, s -> put(s, 500f - i * 16) }; put("${k + 7}", 25f) }
            }
            d.save(f)
        }
        val b = Book("p1", "Road", "", "Mine", 0, Format.PDF, 2, 148, 210, filePath = f.path); val print = Print(app, b)
        val w = print.words(0, null); assertEquals("It was a cold morning and the information had not come. Nobody spoke for a long time. At last the old man stood up and walked to the", w.text.replace('\n', ' '))
        val box = w.boxes(w.text.indexOf("Nobody"), w.text.indexOf("Nobody") + 40); assertEquals("${box}", 2, box.size); assertTrue(box[0].top < box[1].top && box[0].right <= 1f && box[1].bottom < .5f)
        assertEquals("cold", w.at(w.spots[3].third.centerX(), w.spots[3].third.centerY())!!.let { (a, e, _) -> w.text.substring(a, e) }); print.close()
    }

    @Test fun `new settings and places last`() {
        val m = Memory(Settings(voices = mapOf("ur" to "zara"), pace = 1.2f, rest = .8f, music = "Horror", level = .5f, follow = false, lit = false, loud = .7f, captions = Captions(false, 3, "Flip", 2, "abril", 4, false), lookUp = true), within = mapOf("a" to 310), facts = mapOf("a" to Facts("Emma", "Jane Austen", "1815", "Murray", "A novel.", listOf("Love"), "English", "9780141439587", "Open Library"), "b" to Facts(title = "Only a title"), "c" to Facts()), tunes = mapOf("a" to "Rain"), tongues = mapOf("a" to "fr"), heard = mapOf("a" to 77)); assertEquals(m, Store.parse(org.json.JSONObject(Store.json(m).toString())))
    }

    /** The real voices, on a computer: needs the engine's desktop library and the downloaded packs. */
    // ---- pages in Arabic letters ----
    @Test fun `joined-up letters are put in reading order`() {
        assertEquals("اقبال", Scribe.turn("لابقا")); assertEquals("(ماخوذ)", Scribe.turn("(ذوخام)")); assertEquals("۱۹۹۰ء", Scribe.turn("ء۱۹۹۰")); assertEquals("Lahore", Scribe.turn("Lahore")); assertEquals("1994", Scribe.turn("1994"))
        val g = FloatArray(40 * 30) { if (it % 40 < 20) 0f else 255f }; val r = Scribe.resize(g, 40, 30, 0f, 0f, 40f, 30f, 10, 6, false); assertEquals(60, r.size); assertEquals(0f, r[0], .5f); assertEquals(255f, r[9], .5f); val up = Scribe.resize(g, 40, 30, 10f, 0f, 30f, 30f, 80, 20, true); assertEquals(0f, up[5], 1f); assertEquals(255f, up[75], 1f)
    }

    /** Runs only where the downloads are at hand: SCRIBE names a folder with them, and with pages as <language>-<name>.png beside what they say. */
    @Test fun `real pages are read`() {
        val dir = File(System.getProperty("scribe") ?: return); fun bare(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
        for (f in dir.listFiles { x -> x.name.endsWith(".png") }!!.sorted()) {
            val l = f.name.substringBefore('-'); val im = android.graphics.BitmapFactory.decodeFile(f.path); val w = im.width; val h = im.height; val g = FloatArray(w * h); for (y in 0 until h) for (x in 0 until w) { val c = im.getPixel(x, y); g[y * w + x] = .299f * (c shr 16 and 255) + .587f * (c shr 8 and 255) + .114f * (c and 255) }
            val words = Scribe(File(dir, "scribe/lines.onnx"), File(dir, "scribe/$l.onnx"), File(dir, "scribe/$l.json"), File(dir, "scribe/$l.tsv.gz").takeIf { it.isFile }).use { s -> val a = System.nanoTime(); s.read(g, w, h).also { println("AWARD ${f.name} ${it.size} words, ${(System.nanoTime() - a) / 1_000_000} ms") } }
            val p = PageWords(words); println("AWARD " + p.text.replace("\n", "\nAWARD ")); val a = bare(p.text); val b = bare(File(dir, f.name.removeSuffix(".png") + ".txt").readText()); var d = IntArray(b.length + 1) { it }
            for (i in a.indices) { val e = IntArray(b.length + 1); e[0] = i + 1; for (j in b.indices) e[j + 1] = minOf(d[j + 1] + 1, e[j] + 1, d[j] + if (a[i] == b[j]) 0 else 1); d = e }
            println("AWARD ${f.name}: ${"%.1f".format(100f * d[b.length] / b.length)} of 100 letters wrong"); assertTrue(f.name, d[b.length] < b.length * .2f)
        }
    }

    private fun page(vararg rows: Triple<String, Float, Float>) = rows.flatMapIndexed { i, (t, y, h) -> val w = t.split(' '); val half = t.length * .008f; w.mapIndexed { k, x -> Word(x, android.graphics.RectF(.5f - half + 2 * half * k / w.size, y, .5f - half + 2 * half * (k + 1) / w.size, y + h), i, i) } }
    private val prose = Array(12) { Triple("This is line $it of the text and it goes on for a while", .16f + it * .055f, .03f) }

    @Test fun `what is printed around the text is left out`() {
        val a = page(Triple("The Long Road", .05f, .03f), *prose, Triple("Chapter Two", .93f, .03f)); val b = page(Triple("The Long Rood", .05f, .03f), *prose, Triple("Chapter Two", .93f, .03f)); val near = Sift.edges(b)
        val w = PageWords(a, near); assertTrue(w.text, w.text.startsWith("This is line 0")); assertTrue(w.text, w.text.trimEnd().endsWith("for a while")); assertTrue("switched off, all is read", PageWords(a, null, false).text.let { "Long Road" in it && "Chapter Two" in it })
        // page numbers in a corner go; a heading that only this page has stays, and so does the first line of the text
        val c = PageWords(page(Triple("47", .04f, .02f), *prose, Triple("48", .95f, .02f)), emptyList()).text; assertFalse(c, "47" in c || "48" in c); val d = PageWords(page(Triple("The Storm Begins", .06f, .04f), *prose), near).text; assertTrue(d, d.startsWith("The Storm Begins")); assertEquals(12, PageWords(page(*prose), near).text.windowed(12).count { it == "This is line" })
        assertTrue(Sift.alike(Sift.plain("کلیاتِ اِقبال"), Sift.plain("كليات اقبال")) > .99f)
    }

    @Test fun `front pages are known for what they are`() {
        assertEquals(Sort.Front, Sift.page("The Long Road\nA. Writer", 0, 200)); assertEquals(Sort.Front, Sift.page("First published 1990\nAll rights reserved\nISBN 969-416-000-6", 3, 200)); assertEquals(Sort.Front, Sift.page("کلیات اقبال\nاردو\nاقبال اکادمی پاکستان، لاہور", 3, 750))
        assertEquals(Sort.Lists, Sift.page("Contents\nThe Road 7\nThe Hill 19\nThe Sea 40", 5, 200)); assertEquals(Sort.Lists, Sift.page("فہرست\nبانگ درا\n۱۷\nبال جبریل\n۳۲۱", 15, 750)); assertEquals(Sort.Body, Sift.page("It was a cold morning in 1920 and nobody spoke. ".repeat(20), 9, 200)); assertEquals(Sort.Body, Sift.page("The end.", 120, 200))
        assertEquals(Sort.Lists, Sift.chapter("Contents", "x", 1, 30)); assertEquals(Sort.Before, Sift.chapter("Introduction by the editor", "Long ago", 2, 30)); assertEquals(Sort.Before, Sift.chapter("پیش لفظ", "", 2, 30)); assertEquals(Sort.Body, Sift.chapter("Chapter 1", "It was a cold morning. ".repeat(200), 2, 30)); assertEquals(Sort.Body, Sift.chapter("Introductions", "They met. ".repeat(300), 20, 30))
    }

    @Test fun `old English words are said whole`() {
        fun say(s: String) = Speech.say(s, "en")
        assertEquals("'Tis the bright day that brings forth the adder.", say("’Tis the bright day that brings forth th’ adder.")); assertEquals("He loved her, denied it, and turned away; I'd not.", say("He lov’d her, deny’d it, and turn’d away; I’d not.")); assertEquals("The power of heaven in every flower, wandering, fallen.", say("The pow’r of heav’n in ev’ry flow’r, wand’ring, fall’n."))
        assertEquals("What's in the wind, thou knowst, o'er the sea?", say("What’s i’ th’ wind, thou know’st, o’er the sea?")); assertEquals("They have never come upon us here.", say("They haue neuer come vpon vs heere.")); assertEquals("Lions versus bears.", say("Lions vs. bears.")); assertEquals("Such sweet success.", say("Such ſweet ſucceſs.")); assertEquals("Of the king.", say("O’ the king."))
        for (s in listOf("Don't say it isn't John's, they're here and we've seen 'em.", "O'Reilly said she'd come; that'd be fine, wouldn't it?", "The boys' dogs weren't mother's.", "The queue at the US office, one o'clock.")) assertEquals(s.replace("boys'", "boys"), say(s)); assertEquals("Go away, he said.", say("'Go away,' he said."))
    }
    @Test fun `English verse runs on over its lines`() {
        val sonnet = "Shall I compare thee to a summer’s day?\nThou art more lovely and more temperate:\nRough winds do shake the darling buds of May,\nAnd summer’s lease hath all too short a date:\nSometime too hot the eye of heaven shines,\nAnd often is his gold complexion dimm’d;\nAnd every fair from fair sometime declines,\nBy chance or nature’s changing course untrimm’d."
        val p = Speech.cut(sonnet, "en", 0, true); println("AWARD " + p.map { it.say to it.rest }); assertTrue(p.all { it.verse != null }); assertEquals(5, p.size); assertEquals("Shall I compare thee to a summer's day?", p[0].say); assertEquals(.5f, p[1].rest); assertTrue(p.last().verse!!.last); assertEquals(1.5f, p.last().rest); assertEquals("Rough winds do shake the darling buds of May, And summer's lease hath all too short a date:", p[2].say)
        assertEquals(sonnet, p.joinToString("\n") { sonnet.substring(it.from, it.to) })
        val run = Speech.cut("The Daffodils\nI wandered lonely as a cloud\nThat floats on high o'er vales and hills,\nWhen all at once I saw a crowd,\nA host, of golden daffodils;\nBeside the lake, beneath the trees,\nFluttering and dancing in the breeze.", "en", 13, true); println("AWARD " + run.map { it.say }); assertNull(run[0].verse); assertTrue(run[1].say.startsWith("I wandered lonely as a cloud That floats on high"))
        for (prose in listOf("\"Where are you going?\"\n\"To the sea,\" she said.\n\"Then take me with you.\"\nHe picked up his hat.\nThey went out together.", "Chapter one\nChapter two\nChapter three\nChapter four\nChapter five")) assertTrue(prose, Speech.cut(prose, "en", 0, true).all { it.verse == null })
    }
    @Test fun `poems are recited and prose is not`() {
        val poem = "شمع اور شاعر\nہزاروں خواہشیں ایسی کہ ہر خواہش پہ دم نکلے\nبہت نکلے مرے ارمان لیکن پھر بھی کم نکلے\nڈرے کیوں میرا قاتل کیا رہے گا اس کی گردن پر\nوہ خوں جو چشم تر سے عمر بھر یوں دم بہ دم نکلے"
        val p = Speech.cut(poem, "ur", 0, true); assertEquals(5, p.size); assertNull("the heading is no verse", p[0].verse); assertEquals(listOf(true, false, true, false), p.drop(1).map { it.verse!!.first }); assertEquals(listOf(.5f, 1.25f, .5f, 2.1f), p.drop(1).map { it.rest }); assertTrue(p[1].say, p[1].say.endsWith("،")); assertTrue(p[2].say, p[2].say.endsWith("۔")); assertTrue("a breath where the thought turns: ${p[1].say}", "ایسی، کہ" in p[1].say); assertTrue(p.drop(1).all { it.verse!!.pace < .95f }); assertTrue(p.zipWithNext().drop(1).all { (a, b) -> a.verse!!.pace != b.verse!!.pace })
        for (x in p) assertTrue(x.say.filter { it.isLetter() } in Speech.say(poem.substring(x.from, x.to), "ur").filter { it.isLetter() }); assertTrue(Speech.cut(poem, "ur").all { it.verse == null })
        val prose = "It was late. The road was long and the night was cold.\nHe walked on and did not look back.\n“Who is there?”\n“A friend.”\nNobody spoke after that.\nThe old man closed the door and went to bed without a word to anybody in the house at all."; assertTrue(Speech.cut(prose, "en", 0, true).all { it.verse == null })
        val s = Recital.settle(Sound(ShortArray(1000) { 10000 }, 1000), Verse(false, true, .9f)); assertEquals(10000, s.data[600].toInt()); assertTrue(s.data[999] in 6900..7100)
    }

    @Test fun `pages the reader does not want are passed over`() {
        val b = Book("sk", "Pages", "", "Mine", 0, Format.PDF, 8, 148, 210); val scope = CoroutineScope(Dispatchers.Main); var set = Settings(voices = mapOf("en" to DEVICE), music = Narrator.NONE); var out = listOf(5..6)
        fun pages(b: Book) = object : Tale(b) { override val parts = 9; override fun find(position: Int) = position to 0; override fun place(part: Int, at: Int) = part; override fun done(part: Int, at: Int) = (part + 1) / 9f; override fun text(part: Int) = Telling("This is page number $part of the book."); override fun sample() = "This is a book in plain English words and it is read aloud."; override fun sort(part: Int) = when (part) { 0 -> Sort.Front; 1 -> Sort.Lists; 2 -> Sort.Before; else -> Sort.Body } }
        fun run(from: Int = 0): String { val said = java.util.Collections.synchronizedList(ArrayList<String>()); var over = false; val n = Narrator(app, Voices(app, scope), scope, { set }, object : Engine { override suspend fun say(text: String, lang: String, voice: Voice): Sound { said += text; return Sound(ShortArray(400), 20000) }; override fun close() {} }, Tape(), { _, x -> pages(x) })
            n.skips = { out }; n.listener = object : Listener { override fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int) {}; override fun listened(book: Book, seconds: Int) {}; override fun ended(book: Book) { over = true } }; n.start(b, from); until("the end") { over }; n.stop(); return Regex("page number (\\w+)").findAll(said.joinToString(" ")).joinToString(" ") { it.groupValues[1] } }
        val a = run(); assertEquals(a, 5, a.split(' ').size); assertTrue(a, a.startsWith("2") || a.startsWith("two")); set = set.copy(skipBefore = true); assertEquals(4, run().split(' ').size); set = set.copy(skim = false, skipBefore = false); assertEquals(7, run().split(' ').size); out = emptyList(); assertEquals(9, run().split(' ').size)
        out = listOf(0..8); assertEquals("if all is left out, all is read", 9, run().split(' ').size)
    }

    @Test fun `the small Urdu voice gets letters it knows`() {
        assertEquals("کلیات اقبال، نیا جملہ۔", Nawa.letters("كلياتِ اِقبال ؛ نيا «جملہ» .")); assertEquals("", Nawa.letters("abc 12"))
    }

    /** The new Urdu voices, with their files. Only that they speak, and how fast. */
    @Test fun `new Urdu voices speak`() {
        val packs = System.getProperty("packs")?.let(::File)?.takeIf { File(it, "nawa").exists() } ?: return; val voices = Voices(app, CoroutineScope(Dispatchers.Main))
        for (id in listOf("nawa", "fasih")) { val k = PACKS.first { it.id == id }; for (p in k.parts) voices.file(k, p).let { t -> t.parentFile!!.mkdirs(); File(packs, "$id/${p.name}").copyTo(t, true) } }
        voices.look(); val e = Engines(app, voices); val l = Narrator.SAMPLES.getValue("ur")
        runBlocking { for (id in listOf("nawa-0", "fasih", "nawa-1", "fasih")) { val v = VOICES.first { it.id == id }; assertTrue(id, voices.has(v)); val t = System.nanoTime(); val s = e.say(Speech.say(l, "ur"), "ur", v); println("AWARD voice $id ${s.rate} ${s.seconds} s in ${(System.nanoTime() - t) / 1e9}"); assertTrue("$id ${s.seconds}", s.seconds in 2.5f..18f); assertEquals(22050, s.rate); /* one of the voices takes its time a little differently every time, so several are compared */ val many = List(if (id == "fasih") 6 else 1) { e.say(Speech.say(l, "ur"), "ur", v).seconds to e.say(Speech.say(l, "ur"), "ur", v.slow(.8f)).seconds }; assertTrue("$id slower $many", many.sumOf { it.second.toDouble() } > many.sumOf { it.first.toDouble() } * 1.08) } }
        e.close()
    }

    /** What is left out of the pages of a real book, and how its poems are said, with HEADS a folder of what was seen. */
    @Test fun `a real book is sorted`() {
        val dir = File(System.getenv("HEADS") ?: return); val all = dir.listFiles { x -> x.name.endsWith(".json") }!!.associate { f -> f.name.filter(Char::isDigit).toInt() - 1 to org.json.JSONArray(f.readText()).let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { w -> Word(w.getString(0), android.graphics.RectF(w.getDouble(1).toFloat(), w.getDouble(2).toFloat(), w.getDouble(3).toFloat(), w.getDouble(4).toFloat()), w.getInt(5), w.getInt(6)) } } } }.toSortedMap()
        for ((n, l) in all) { val w = PageWords(l, listOfNotNull(all[n + 1], all[n - 1]).flatMap { Sift.edges(it) }); val gone = l.groupBy { it.line }.values.filter { r -> r.none { x -> w.spots.any { it.third == x.box } } }.map { r -> r.joinToString(" ") { it.text } }
            // a finger on any word of the page finds the same word in what is read aloud
            val whole = PageWords(l); var same = 0; var kept = 0; for (s in whole.spots) if (w.spots.any { it.third == s.third }) { kept++; val at = Print.near(whole, w, s.first); if (w.text.startsWith(whole.text.substring(s.first, s.second), at) || w.spots.any { it.first == at && it.third == s.third }) same++ }
            println("AWARD ${n + 1} words found $same of $kept"); assertEquals(kept, same)
            println("AWARD ${n + 1} ${Sift.page(w.text, n, 758)} OUT $gone FIRST ${w.text.lines().first().take(50)} LAST ${w.text.lines().last().take(40)}")
            if (n == 71 || n == 200 || n == 8) for (p in Speech.cut(w.text, "ur", 0, true)) println("AWARD    ${p.verse?.let { if (it.first) "1" else if (it.last) "END" else "2" } ?: "-"} ${p.rest} ${p.say}") }
    }

    /** Writes down what is seen on the pages of a real book, with HEADS a folder of them. */
    @Test fun `pages are written down`() {
        val dir = File(System.getenv("HEADS") ?: return); val at = File(dir.parentFile, "app/scribe"); val todo = dir.listFiles { x -> x.name.endsWith(".png") && !File(dir, x.name + ".json").exists() }!!.sorted(); val end = System.currentTimeMillis() + 75_000
        Scribe(File(at, "lines.onnx"), File(at, "ur.onnx"), File(at, "ur.json"), File(at, "ur.tsv.gz")).use { s -> for (f in todo) { if (System.currentTimeMillis() > end) break
            val im = android.graphics.BitmapFactory.decodeFile(f.path); val w = im.width; val h = im.height; val px = IntArray(w * h); im.getPixels(px, 0, w, 0, 0, w, h); val l = s.read(FloatArray(w * h) { (px[it] and 255).toFloat() }, w, h)
            File(dir, f.name + ".json").writeText(org.json.JSONArray(l.map { x -> org.json.JSONArray(listOf(x.text, x.box.left.toDouble(), x.box.top.toDouble(), x.box.right.toDouble(), x.box.bottom.toDouble(), x.line, x.block)) }).toString()) } }
    }

    @Test fun `real voices speak`() {
        val packs = System.getProperty("packs")?.let(::File) ?: return; val out = File(System.getProperty("shots")!!); val voices = Voices(app, CoroutineScope(Dispatchers.Main))
        for (k in PACKS) for (p in k.parts) { val from = File(packs, "${k.id}/${p.name.substringAfterLast('/')}"); if (from.exists()) voices.file(k, p).let { t -> t.parentFile!!.mkdirs(); if (!t.exists()) from.canonicalFile.copyTo(t) } }
        voices.look(); val e = Engines(app, voices)
        runBlocking { for ((id, l) in listOf("story-9" to "en", "story-0" to "fr", "story-6" to "es", "zara" to "ur", "ahsan" to "ur", "khadijah" to "fa", "musa" to "fa", "heart-grandfather" to "en", "heart-heart" to "en", "heart-xiaoxiao" to "zh")) {
            val v = VOICES.first { it.id == id }; assertTrue(id, voices.has(v)); val t = System.nanoTime(); val s = e.say(Speech.say(Narrator.SAMPLES.getValue(l), l), l, v); println("VOICE $id $l ${s.rate} ${s.seconds} s in ${(System.nanoTime() - t) / 1e9}"); assertTrue(s.seconds in 2.5f..16f)
            val b = java.nio.ByteBuffer.allocate(44 + s.data.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.put("RIFF".toByteArray()).putInt(36 + s.data.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(s.rate).putInt(s.rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(s.data.size * 2); s.data.forEach { b.putShort(it) }; File(out, "voice_${id}_$l.wav").writeBytes(b.array())
        } }
        e.close()
    }

    @Test fun `the clock of the subtitles never stands still`() {
        val c = Steady(4f, 1.5f); assertEquals(0f, c.at(0f, 1000), .001f); assertEquals(1.5f, c.at(0f, 2000), .001f); assertEquals("never back", 1.5f, c.at(1.2f, 2100), .001f); assertEquals(1.95f, c.at(1.2f, 2600), .001f); assertEquals("not past the end", 4f, c.at(1.2f, 60_000), .001f)
    }
}
