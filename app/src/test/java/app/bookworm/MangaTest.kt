package app.bookworm

import android.app.Application
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import app.bookworm.voice.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

/** Manga: the side they are read from, their noises, and what an AI adds. */
@RunWith(AndroidJUnit4::class)
class MangaTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manga = System.getenv("MANGA")?.let(::File)?.takeIf { it.isDirectory }
    private val eyes = System.getProperty("packs")?.let { File(it, "comic") }?.takeIf { File(it, "finder.onnx").isFile }
    private fun box(a: Int, b: Int, c: Int, d: Int) = RectF(a / 100f, b / 100f, c / 100f, d / 100f)

    @Test fun `painted noises of manga have sounds`() {
        for ((t, s) in listOf("RRROARRR" to "growl", "SHUNK" to "snap", "CHUNK" to "snap", "HAR HAR HAR" to "laugh-evil", "GRRR" to "growl", "GLUG GLUG" to "gulp", "FSSST" to "steam", "THUMP" to "thud", "STEP" to "steps", "MURMUR" to "whispers", "WHOOSH" to "whoosh", "GUH" to "groan", "VROOM" to "car", "SWOOSH" to "whoosh", "FWOOOOH" to "whoosh", "CLACK" to "snap", "THRCK" to "punch", "KRCK" to "punch", "FWWSSH" to "whoosh",
            "ぼたぼた" to "drip", "あははは" to "laugh-man", "ガオー" to "growl", "ガガガ" to "rumble", "ガシャン" to "glass", "カタカタ" to "keyboard", "ガタンゴトン" to "train-pass", "カチカチ" to "snap", "ガリッ" to "scratching", "ギシギシ" to "door-creak", "キャア" to "scream", "ニャンニャン" to "cat", "バキッ" to "punch", "ぱくぱく" to "chew", "バタン" to "door-slam", "パチパチ" to "applause", "ハックション" to "sneeze", "ピコピコ" to "beep", "ヒヒーン" to "neigh", "ドキドキ" to "heart",
            "GOGOGO" to "rumble", "DOKAN" to "boom", "GACHA" to "snap", "BAKI" to "punch", "DOKI DOKI" to "heart")) assertEquals(t, s, Noise.sound(t))
        val have = app.assets.list("scenes")!!.map { it.removeSuffix(".ogg") }.toSet(); assertEquals("every noise has its file", emptySet<String>(), Noise.NEEDS - have)
        for (w in listOf("PRISON", "THANK YOU", "HERE", "CHAPTER")) assertNull(w, Noise.sound(w))
    }
    @Test fun `words divided at the end of a line are put together`() {
        val c = setOf("pessimistic", "whatever", "what", "ever", "well", "known", "misunderstand"); assertEquals("DON'T BE SO PESSIMISTIC.", Script2.join("DON'T BE SO PESSI- MISTIC.", c)); assertEquals("WHATEVER it is", Script2.join("WHAT- EVER it is", c)); assertEquals("a well-known man", Script2.join("a well- known man", c)); assertEquals("GROG! GROG! in 10 years", Script2.join("6R06! 6R0G! in I0 years", c)); assertEquals("60 of 1960", Script2.join("60 of 1960", c)); assertEquals("MISUNDERSTAND", Script2.join("MISUNDER- STAND", c))
    }
    @Test fun `balloons that go on tell the side`() {
        val l = listOf(box(55, 5, 95, 20) to "And the treasure was…", box(5, 5, 45, 20) to "…never found again."); assertEquals(1, Panels.beside(l, { it.first }) { it.second }.sum()); assertEquals(-1, Panels.beside(l.map { (r, t) -> RectF(1 - r.right, r.top, 1 - r.left, r.bottom) to t }, { it.first }) { it.second }.sum())
        for (n in listOf("One Piece 001", "one-punch man", "My Manga")) assertTrue(n, Panels.MANGA.containsMatchIn(n)); for (n in listOf("Venom #3", "The Walking Dead 12", "Monster of Frankenstein")) assertFalse(n, Panels.MANGA.containsMatchIn(n))
    }
    @Test fun `an AI finds what was missed and hears what is painted`() {
        val c = Cast(File(app.cacheDir, "cast3").apply { deleteRecursively() }); val face = FloatArray(8).also { it[1] = 1f }; val old = c.meet(face, -.05f, emptySet())!!; val l = listOf(Bubble("CMON CAPN", box(60, 5, 90, 15), old.id), Bubble("Lets take the lad", box(30, 5, 55, 15), UNSEEN), Bubble("THUMF", box(5, 60, 40, 80), SIGN))
        val said = """{"direction":"rtl","people":[{"name":"Shanks","before":"the man in the hat","look":"red hair, scar","age":"adult"},{"name":"Luffy","before":"","look":"straw hat","age":"child"}],"items":[{"n":1,"text":"C'MON, CAP'N...","kind":"speech","who":"Lucky Roo","sex":"m"},{"n":2,"text":"LET'S TAKE THE LAD WITH US.","kind":"speech","who":"the man in the hat","sex":"m"},
            {"n":0,"box":[5,20,20,30],"text":"AYE!","kind":"speech","who":"Luffy","sex":"m"},{"n":0,"box":[61,6,89,14],"text":"C'MON","kind":"speech","who":"x"},{"n":3,"text":"THUMP","kind":"sound"}],"sounds":[{"text":"THUMP","sound":"thud","box":[5,60,40,80]},{"text":"X","sound":"no-such-sound","box":[1,1,9,9]}],"place":"tavern"}"""
        val t = ComicTale.hear(said, l, c, 4)!!; assertEquals(listOf("C'mon, cap'n...", "Let's take the lad with us.", "Aye!", "Thump"), t.l.map { it.text }); assertEquals("one was new, the other was there already", 1, t.missed); assertEquals(true, t.right); assertEquals("tavern", t.bed); assertEquals(listOf("thud"), t.noises!!.map { it.text }); assertEquals(SIGN, t.l[3].who)
        assertEquals("who was only a face has a name now", "Lucky Roo", c.roles.first { it.id == old.id }.name); assertEquals(old.id, t.l[0].who); assertEquals("described before, named now", "Shanks", c.roles.first { it.id == t.l[1].who }.name); val kid = c.roles.first { it.name == "Luffy" }; assertEquals("child", kid.age)
        val story = VOICES.filter { it.pack == "story" }; assertTrue("a child sounds like one", c.voice(kid.id, story[0], story).second > 1.05f); c.save(); assertEquals("child", Cast(File(app.cacheDir, "cast3")).roles.first { it.name == "Luffy" }.age)
        val q = ComicTale.ask(l, "en", true, listOf("Luffy (straw hat, child)"), listOf("Shanks" to "You're too young, kid.")); for (w in listOf("right to left", "Luffy (straw hat", "too young", "thud", "tavern")) assertTrue(w, w in q)
        assertNull(ComicTale.hear("{\"items\":[]}", l, c)); assertNull(ComicTale.hear("I am sorry.", l, c))
    }

    /** Real pages, which are no part of the project: every balloon is drawn into the picture in the order it is read. */
    @Test fun `manga in English is read from the right`() {
        if (manga == null || eyes == null || System.getenv("VOICE_JNI") == null) return
        for (f in manga.listFiles { x -> x.name.endsWith(".cbz") }!!.sorted()) { val b = Book(f.name, f.nameWithoutExtension, "", "Comics", 0, Format.CBZ, 4, 170, 250, filePath = f.path); var told: Boolean? = null; val began = System.nanoTime()
            ComicTale(app, b) { n -> File(eyes, n).takeIf { it.isFile } }.use { t -> t.lang = "en"; t.turned = { told = it }
                ZipFile(f).use { z -> for (p in 0 until t.parts) { val text = t.text(p).text; val m = BitmapFactory.decodeStream(z.getInputStream(z.getEntry("p$p.jpg"))).copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(m); var at = 0; val pen = Paint(1).apply { textSize = 64f; strokeWidth = 7f; typeface = Typeface.DEFAULT_BOLD }; pen.color = Color.GREEN; pen.style = Paint.Style.STROKE; Panels.find(m, true).forEach { r -> c.drawRect(r.left * m.width, r.top * m.height, r.right * m.width, r.bottom * m.height, pen) }
                    text.split('\n').forEachIndexed { i, s -> if (s.isNotEmpty()) { val who = t.role(p, at); val r = t.boxes(p, at, at + s.length).let { l -> RectF(l.minOf { it.second.left }, l.minOf { it.second.top }, l.maxOf { it.second.right }, l.maxOf { it.second.bottom }) }; println("AWARD ${f.nameWithoutExtension} $p.$i [$who] $s"); pen.color = if (who == NARRATOR) Color.BLUE else Color.RED; pen.style = Paint.Style.STROKE; c.drawRect(r.left * m.width, r.top * m.height, r.right * m.width, r.bottom * m.height, pen); pen.style = Paint.Style.FILL; c.drawText("$i:$who", r.left * m.width, r.top * m.height - 4, pen) }; at += s.length + 1 }
                    val s = t.stage(p, 0, 9999); println("AWARD ${f.nameWithoutExtension} $p sounds ${ComicTale.known(app, b, p)!!.filter { it.who <= SIGN }.map { it.text }} bed ${s.bed}"); System.getProperty("shots")?.let { d -> File(d, "manga-${f.name.take(3)}$p.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } } } }
                println("AWARD ${f.name} right=${t.right} told=$told ${(System.nanoTime() - began) / 1_000_000} ms"); assertEquals("told", true, told) }
        }
    }
    @Test fun `probe`() {
        if (manga == null || eyes == null || System.getenv("PROBE") == null) return
        ComicEye({ n -> app.assets.open("voice/$n").use { it.readBytes() } }) { File(eyes, it) }.use { e -> for (f in manga.listFiles { x -> x.name.endsWith(".cbz") }!!.sorted()) ZipFile(f).use { z -> for (p in 0..5) { val b = BitmapFactory.decodeStream(z.getInputStream(z.getEntry("p$p.jpg") ?: continue)).copy(Bitmap.Config.ARGB_8888, true)
            val k = e.find(b).map { it.box }; val hs = e.heads(b); val v = hs.map { e.face(b, it).first }; val m = b.copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(m); val pen = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 9f; color = Color.GREEN }; hs.forEach { c.drawRect(it, pen) }; pen.color = Color.MAGENTA; e.trace = { println("AWARD trace $it") }; val noisy = e.painted(b, k, true); noisy.forEach { c.drawRect(it, pen) }
            println("AWARD ${f.name.take(4)} $p heads ${hs.size} painted ${noisy.size} ${noisy.map { e.noise(b, it, emptySet(), true) }} alike ${v.indices.flatMap { i -> (0 until i).map { j -> "%.2f".format(v[i].indices.sumOf { (v[i][it] * v[j][it]).toDouble() }) } }.take(28)}"); File(System.getProperty("shots")!!, "probe-${f.name.take(3)}$p.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } } } }
    }
}
