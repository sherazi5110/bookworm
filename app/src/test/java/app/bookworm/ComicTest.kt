package app.bookworm

import android.app.Application
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import app.bookworm.voice.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

/** Comics: panels, balloons, who speaks, and the files they come in. */
@RunWith(AndroidJUnit4::class)
class ComicTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    /** A comic to try on, which is not part of the project, and what reads comics. */
    private val comics = System.getenv("COMICS")?.let(::File)?.takeIf { it.isDirectory }
    private val eyes = System.getProperty("packs")?.let { File(it, "comic") }?.takeIf { File(it, "finder.onnx").isFile }
    private fun book(rtl: Boolean = false, id: String = "comic") = Book(id, "Nyoka", "", "Comics", 0, Format.CBZ, 4, 170, 250, filePath = File(comics, "Nyoka comic.cbz").path, rtl = rtl)
    private fun box(a: Int, b: Int, c: Int, d: Int) = RectF(a / 100f, b / 100f, c / 100f, d / 100f)

    @Test fun `panels are found and read in order`() {
        val b = Bitmap.createBitmap(800, 1200, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.WHITE); val p = Paint(); val want = listOf(Rect(20, 20, 390, 400), Rect(410, 20, 780, 400), Rect(20, 420, 780, 780), Rect(20, 800, 250, 1180), Rect(270, 800, 780, 1180))
        for ((i, r) in want.withIndex()) { p.color = Color.rgb(200 - 30 * i, 90, 60 + 30 * i); c.drawRect(r, p); p.color = Color.WHITE; c.drawOval(r.left + 40f, r.top + 40f, r.left + 180f, r.top + 120f, p) }
        val l = Panels.order(Panels.find(b).shuffled(kotlin.random.Random(3)), false) { it }; assertEquals(5, l.size)
        l.zip(want).forEach { (a, r) -> assertEquals(r.left / 800f, a.left, .01f); assertEquals(r.top / 1200f, a.top, .01f); assertEquals(r.right / 800f, a.right, .01f); assertEquals(r.bottom / 1200f, a.bottom, .01f) }
        val manga = Panels.order(l, true) { it }.map { l.indexOf(it) }; assertEquals(listOf(1, 0, 2, 4, 3), manga)
        b.eraseColor(Color.WHITE); assertEquals("an empty page is one panel", 1, Panels.find(b).size)
    }
    @Test fun `two balloons belong to two heads`() {
        val panel = RectF(0f, 0f, 400f, 300f); val heads = listOf(RectF(40f, 150f, 110f, 220f), RectF(280f, 150f, 350f, 220f))
        assertEquals(listOf(0, 1), ComicEye.speakers(listOf(RectF(20f, 10f, 160f, 80f), RectF(220f, 20f, 380f, 90f)), heads, panel)); assertEquals(listOf(-1), ComicEye.speakers(listOf(RectF(20f, 10f, 160f, 80f)), emptyList(), panel))
        // both hang over the middle, yet two people talk
        assertEquals(setOf(0, 1), ComicEye.speakers(listOf(RectF(60f, 10f, 200f, 60f), RectF(120f, 70f, 260f, 120f)), heads, panel).toSet())
    }
    @Test fun `hand lettering becomes ordinary writing`() {
        assertEquals("I thought you'd come! Where is Vultura, TV man?", Script2.tidy("I THOUGHT YOU'D COME ! WHERE IS VULTURA, TV MAN?").replace("vultura", "Vultura")); assertEquals("Meanwhile — at the gate...", Script2.tidy("MEANWHILE -- AT THE GATE....."))
        assertEquals("Hello there.", Script2.tidy("Hello there. I")); assertEquals("It is I.", Script2.tidy("IT IS I.")); assertEquals("He's coming at me!", Script2.tidy("HE'S COMING AT ME Y.")); assertEquals("No!", Script2.tidy("NO!")); assertEquals("今日は", Script2.tidy("今日は")); assertEquals("Go on", Script2.clean("GO/ ON".map { it.toString() to .9f }))
    }
    @Test fun `everyone keeps a voice of their own`() {
        val dir = File(app.cacheDir, "cast").apply { deleteRecursively() }; val c = Cast(dir); fun face(i: Int) = FloatArray(8).also { it[i] = 1f }
        val story = VOICES.filter { it.pack == "story" }; val teller = story.first { it.name == "Henry" }
        val a = c.meet(face(0), .05f, emptySet())!!; val b = c.meet(face(1), -.05f, setOf(a.id))!!; val d = c.meet(face(2), -.05f, setOf(a.id, b.id))!!; assertEquals(a.id, c.meet(face(0), .04f, emptySet())!!.id); assertNotEquals("not twice in one picture", a.id, c.meet(face(0), .04f, setOf(a.id))!!.id)
        val va = c.voice(a.id, teller, story); val vb = c.voice(b.id, teller, story); val vd = c.voice(d.id, teller, story); assertTrue(va.first.woman); assertFalse(vb.first.woman); assertNotEquals(vb.first.id, vd.first.id); assertEquals(teller, c.voice(NARRATOR, teller, story).first); assertTrue(listOf(va, vb, vd, c.voice(UNSEEN, teller, story)).none { it.first == teller })
        c.choose(b.id, "story-5"); val again = Cast(dir); assertEquals("story-5", again.voice(b.id, teller, story).first.id); assertEquals(c.roles.size, again.roles.size); assertEquals("known by the face after a restart", a.id, again.meet(face(0), .05f, emptySet())!!.id)
        // Urdu has one woman and one man in a pack; Persian has a single voice
        val ur = VOICES.filter { it.pack == "nawa" }; assertEquals("Kamal", c.voice(b.id, ur[0], ur).first.name); val (w, k) = c.voice(b.id, ur[1], ur.take(0)); assertEquals(ur[1], w); assertNotEquals(1f, k)
        val s = Sound(ShortArray(20000) { (kotlin.math.sin(it * .1) * 9000).toInt().toShort() }, 20000); assertEquals(16000, Cast.tint(s, 1.25f).data.size)
    }
    @Test fun `an AI says who is who`() {
        val c = Cast(File(app.cacheDir, "cast2").apply { deleteRecursively() }); val l = listOf(Bubble("Later", box(5, 5, 30, 10), NARRATOR), Bubble("STOPP HIM", box(5, 20, 40, 30), 0), Bubble("NEVER", box(50, 20, 90, 30), 1))
        val r = ComicTale.answer("Here you are:\n```json\n[{\"n\":1,\"text\":\"LATER...\",\"kind\":\"caption\",\"who\":\"\"},{\"n\":3,\"text\":\"NEVER!\",\"kind\":\"speech\",\"who\":\"Vultura\",\"sex\":\"f\"},{\"n\":2,\"text\":\"STOP HIM!\",\"kind\":\"speech\",\"who\":\"Larry\",\"sex\":\"m\"},{\"n\":9,\"text\":\"x\"}]\n```", l, c)!!
        assertEquals(listOf("Later...", "Never!", "Stop him!"), r.map { it.text }); assertEquals(NARRATOR, r[0].who); assertEquals("Vultura", c.roles.first { it.id == r[1].who }.name); assertTrue(c.roles.first { it.id == r[1].who }.isWoman); assertFalse(c.roles.first { it.id == r[2].who }.isWoman); assertEquals(c.roles.size, 2)
        assertNull(ComicTale.answer("I cannot do that.", l, c)); assertNull(ComicTale.answer("[]", l, c)); assertTrue("right to left" in ComicTale.ask(l, "ja", true, listOf("Vultura")))
    }

    @Test fun `comics in RAR and 7Z files open`() {
        val out = File(app.cacheDir, "o.zip"); fun raw(n: String) = File(app.cacheDir, "$n.rar").apply { writeBytes(object {}.javaClass.getResourceAsStream("/rar/$n.rar")!!.readBytes()) }
        fun head(f: File) = f.inputStream().use { i -> ByteArray(1024).also { i.read(it) } }
        for (n in listOf("rar3-solid", "rar5-solid")) { val f = raw(n); assertTrue(Formats.repack(f, head(f), out) { true }); ZipFile(out).use { z -> val l = z.entries().toList(); println("AWARD $n ${l.map { it.name to it.size }}"); assertTrue(l.size > 1); assertTrue(l.all { it.size > 0 }) }; assertEquals("There are no pictures in that file.", assertThrows(ImportProblem::class.java) { Formats.repack(f, head(f), out) }.message) }
        val locked = raw("rar5-hpsw"); assertEquals("That comic is locked with a password.", assertThrows(ImportProblem::class.java) { Formats.repack(locked, head(locked), out) }.message)
        val part = raw("rar3-vols.part1"); assertEquals("That comic is split into several files. Join them into one first.", assertThrows(ImportProblem::class.java) { Formats.repack(part, head(part), out) }.message)
        for ((n, names) in listOf("rar2-unix-owner" to setOf("file.txt"), "unicode2" to setOf("уииоотивл.txt", "𝐀𝐁𝐁𝐂.txt"))) { val f = raw(n); assertTrue(Formats.repack(f, head(f), out) { true }); ZipFile(out).use { z -> assertEquals(names, z.entries().toList().map { it.name }.toSet()) } }
        // a comic cut off half way, and one with a changed byte inside, are damaged: they never crash the app
        val whole = raw("rar3-solid").readBytes(); for (b in listOf(whole.copyOf(whole.size / 2), whole.copyOf().also { it[whole.size / 2] = (it[whole.size / 2] + 1).toByte() })) { val f = File(app.cacheDir, "cut.rar").apply { writeBytes(b) }; assertEquals("That comic is damaged or not finished downloading.", assertThrows(ImportProblem::class.java) { Formats.repack(f, head(f), out) { true } }.message) }
        val pics = (1..3).map { i -> val b = Bitmap.createBitmap(60, 90, Bitmap.Config.ARGB_8888); b.eraseColor(Color.rgb(60 * i, 20, 90)); java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }
        val seven = File(app.cacheDir, "a.cb7"); org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(seven).use { z -> for ((i, p) in pics.withIndex()) { z.putArchiveEntry(org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry().apply { name = "My manga/0${i + 1}.png"; size = p.size.toLong() } as org.apache.commons.compress.archivers.ArchiveEntry); z.write(p); z.closeArchiveEntry() }
            val x = "<ComicInfo><Manga>YesAndRightToLeft</Manga></ComicInfo>".toByteArray(); z.putArchiveEntry(org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry().apply { name = "ComicInfo.xml"; size = x.size.toLong() } as org.apache.commons.compress.archivers.ArchiveEntry); z.write(x); z.closeArchiveEntry() }
        val b = seven.inputStream().use { Importer(app).import(it, "My manga.cb7") }; assertEquals(Format.CBZ, b.format); assertEquals(3, b.pages); assertTrue(b.rtl); assertEquals("Comics", Sorter.section(b.title, "", Facts(), "", b.format, b.rtl))
        assertThrows(ImportProblem::class.java) { Importer(app).import((byteArrayOf(0x52, 0x61, 0x72, 0x21) + ByteArray(3000) { it.toByte() }).inputStream(), "broken.cbr") }
    }

    private fun tale(b: Book, lang: String = "en") = ComicTale(app, b) { n -> File(eyes, n).takeIf { it.isFile } }.also { it.lang = lang }
    /** The real eye on real pages: every balloon is drawn into the picture with who says it. */
    @Test fun `a comic is read balloon by balloon`() {
        if (comics == null || eyes == null || System.getenv("VOICE_JNI") == null) return; val b = book(); val truth = JSONArray(File(comics, "truth.json").readText()); val began = System.nanoTime(); var n = 0
        tale(b).use { t ->
            assertFalse("its words tell the language", t.pictures); assertEquals("en", Speech.language(t.sample())); ZipFile(b.filePath!!).use { z -> for (p in 0 until t.parts) {
                val text = t.text(p).text; val m = BitmapFactory.decodeStream(z.getInputStream(z.getEntry("p$p.jpg"))).copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(m); val want = truth.getJSONObject(p).getJSONArray("panels"); val l = Panels.order(Panels.find(m), false) { it }; assertEquals("panels of page $p", want.length(), l.size)
                for (i in l.indices) { val w = want.getJSONArray(i); assertEquals("panel $i of page $p", w.getDouble(0) / m.width, l[i].left.toDouble(), .03); assertEquals("panel $i of page $p", w.getDouble(1) / m.height, l[i].top.toDouble(), .03) }
                var at = 0; val pen = Paint(1).apply { textSize = 44f; strokeWidth = 7f; typeface = Typeface.DEFAULT_BOLD }
                text.split('\n').forEachIndexed { i, s -> if (s.isNotEmpty()) { n++; val who = t.role(p, at); val (_, r) = t.boxes(p, at, at + 1).single(); println("AWARD $p.$i [$who${t.cast.roles.firstOrNull { it.id == who }?.let { if (it.isWoman) " f" else " m" }.orEmpty()}] $s"); pen.style = Paint.Style.STROKE; pen.color = if (who == NARRATOR) Color.BLUE else Color.RED; c.drawRect(r.left * m.width, r.top * m.height, r.right * m.width, r.bottom * m.height, pen); pen.style = Paint.Style.FILL; c.drawText("$i:$who", r.left * m.width, r.top * m.height + 40, pen) }; at += s.length + 1 }
                System.getProperty("shots")?.let { d -> File(d, "comic$p.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            } }
        }
        println("AWARD $n balloons, ${(System.nanoTime() - began) / 1_000_000} ms"); assertTrue(n > 20)
        // the second time nothing has to be looked at
        ComicTale(app, b) { null }.use { t -> t.lang = "en"; assertTrue(t.text(0).text.length > 40); assertEquals(t.text(0).text, ComicTale.join(ComicTale.known(app, b, 0)!!)) }
        // the same comic from the other side
        ComicTale(app, book(true)) { null }.use { t -> t.lang = "en"; assertNotEquals(ComicTale.join(ComicTale.known(app, b, 0)!!), t.text(0).text) }
    }

    @Test fun `each balloon gets its own voice`() {
        if (comics == null) return; val b = book(id = "voices"); val dir = Cast.home(app, b).apply { mkdirs() }
        for (p in 0..3) File(dir, "comic-$p.json").writeText("""{"by":"eye4","rtl":false,"panels":[[0,0,1,1]],"bubbles":[{"text":"Later that night, page $p.","box":[0.1,0.05,0.4,0.1],"who":-1},{"text":"Who goes there?","box":[0.1,0.2,0.4,0.3],"who":0},{"text":"It is only me.","box":[0.1,0.5,0.4,0.6],"who":1}]}""")
        Cast(dir).apply { roles += Role(0, "Ann", .05f, 1); roles += Role(1, "Tom", -.05f, 1); save() }
        val said = java.util.Collections.synchronizedList(ArrayList<Pair<String, String>>()); val scope = CoroutineScope(Dispatchers.Main); val voices = Voices(app, scope); for (k in PACKS.filter { it.id == "story" } + COMIC) for (p in k.parts) voices.file(k, p).let { f -> f.parentFile!!.mkdirs(); java.io.RandomAccessFile(f, "rw").use { it.setLength(p.bytes) } }; voices.look(); assertTrue(COMIC.id in voices.here)
        class Out : Outlet { @Volatile var n = 0L; override fun open(rate: Int) { n = 0 }; override fun write(b: ShortArray, from: Int, n: Int): Int { this.n += n; return n }; override val heard get() = n; override fun pause() {}; override fun play() {}; override fun empty() {}; override fun close() { n = 0 }; override fun pace(speed: Float, tone: Float) {} }
        val n = Narrator(app, voices, scope, { Settings(voices = mapOf("en" to "story-9"), music = Narrator.NONE, scenes = false, skim = false) }, object : Engine { override suspend fun say(text: String, lang: String, voice: Voice): Sound { said += voice.name to text; return Sound(ShortArray(4000) { 5000 }, 20000) }; override fun close() {} }, Out()); var ended = false; val heard = ArrayList<Saying>()
        n.tongue = { "en" }; n.listener = object : Listener { override fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int) { heard += n.now!! }; override fun listened(book: Book, seconds: Int) {}; override fun ended(book: Book) { ended = true } }
        n.start(b, 0); val until = System.nanoTime() + 20_000_000_000; while (!ended && n.problem == null && n.need == null && System.nanoTime() < until) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        println("AWARD voices ${said.take(4)} need ${n.need} ${n.problem}"); assertTrue(ended); assertEquals(12, said.size); assertEquals(listOf("Henry", said[1].first, said[2].first), said.take(3).map { it.first }); assertEquals(3, said.take(3).map { it.first }.toSet().size); assertTrue(VOICES.first { it.name == said[1].first }.woman); assertFalse(VOICES.first { it.name == said[2].first }.woman); assertEquals(said.take(3).map { it.first }, said.takeLast(3).map { it.first })
        assertEquals(.2f, heard[1].boxes.single().second.top, .001f); scope.cancel(); for (k in PACKS.filter { it.id == "story" } + COMIC) for (p in k.parts) voices.file(k, p).delete()
    }
}
