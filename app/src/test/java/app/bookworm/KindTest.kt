package app.bookworm

import android.app.Application
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import app.bookworm.data.*
import app.bookworm.voice.Noise
import app.bookworm.voice.Panels
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** What kind of book a file is: comics by their names, by what they say about themselves, and by their pages. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = Application::class, shadows = [Printed::class, PrintedPage::class])
class KindTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test fun `names that comics are passed round under`() {
        fun t(name: String, title: String, year: String = "", comic: Boolean = false) = Release.of(name, comic).let { assertEquals(name, title to year, it?.title to it?.year.orEmpty()) }
        t("Venom 019 (2023) (Digital) (Shan-Empire)", "Venom #19", "2023"); t("Venom_019_(2023)_(Digital)_(Shan-Empire).pdf", "Venom #19", "2023"); t("Saga v03 (2014) (digital) (Son of Ultron-Empire)", "Saga, volume 3", "2014")
        t("Watchmen 01 (of 12) (1986) (c2c)", "Watchmen #1", "1986"); t("One Piece v001", "One Piece, volume 1", "", true); t("Batman #404", "Batman #404", "", true)
        for (n in listOf("Nineteen Eighty-Four (1949)", "Fahrenheit 451", "Emma (Penguin Classics) - Jane Austen", "Volume 2 of the Decline and Fall")) assertNull(n, Release.of(n))
    }

    @Test fun `noises that are painted into comics`() {
        for ((t, s) in listOf("CRAAAASH!!" to "crash", "KNOCK KNOCK" to "knock", "BOOM" to "boom", "THWACK" to "punch", "BLAM! BLAM!" to "gun", "Woof!" to "dog", "SPLASH" to "splash", "RING RING" to "phone", "ドーン" to "boom", "ワンワン" to "dog", "TICK TOCK" to "clock")) assertEquals(t, s, Noise.sound(t))
        for (t in listOf("Hello there", "NO", "I have to go now, Tom", "MARVEL", "WHAT")) assertNull(t, Noise.sound(t))
    }

    @Test fun `balloons are read in the order they are meant to be`() {
        fun b(l: Float, t: Float, r: Float, d: Float) = RectF(l, t, r, d)
        val l = listOf(b(.55f, .06f, .95f, .16f), b(.05f, .04f, .4f, .14f), b(.1f, .3f, .4f, .4f), b(.5f, .5f, .9f, .6f)); assertEquals(listOf(1, 0, 2, 3), Panels.talk(l.indices.toList(), false, 1f, { l[it] }, { "Words." })); assertEquals("manga begins on the right", 0, Panels.talk(l.indices.toList(), true, 1f, { l[it] }, { "Words." }).first())
    }

    private fun pdf(name: String, pages: Int = 8, draw: PDPageContentStream.(Int) -> Unit): Book {
        val f = File(app.cacheDir, "$name.pdf"); com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        PDDocument().use { d -> for (i in 0 until pages) { val pg = PDPage(PDRectangle(400f, 600f)); d.addPage(pg); PDPageContentStream(d, pg).use { it.draw(i) } }; d.save(f) }
        return Book(name, name, "", "Mine", 0, Format.PDF, pages, 130, 200, filePath = f.path)
    }

    @Test fun `a PDF is a comic when its pages are made of pictures`() {
        val comic = pdf("strips") { i -> for (y in 0..2) for (x in 0..1) { setNonStrokingColor(60 + 30 * ((x + i) % 3), 90 + 40 * y, 140 - 30 * x); addRect(15f + x * 190, 15f + y * 193, 180f, 183f); fill(); setNonStrokingColor(255, 255, 255); addRect(30f + x * 190, 150f + y * 193, 90f, 30f); fill() } }
        val words = pdf("words") { for (k in 0..34) { beginText(); setFont(PDType1Font.HELVETICA, 11f); newLineAtOffset(40f, 560f - k * 15); showText("It was a quiet morning and nobody had come to the house for days."); endText() } }
        val photos = pdf("photos") { i -> for (k in 0..14) { beginText(); setFont(PDType1Font.HELVETICA, 11f); newLineAtOffset(40f, 560f - k * 15); showText("The church was built in the year of the great fire, they say."); endText() }; if (i % 3 == 0) { setNonStrokingColor(90, 90, 90); addRect(60f, 60f, 280f, 200f); fill() } }
        assertEquals(true, Comics.drawn(app, comic)); assertEquals(false, Comics.drawn(app, words)); assertEquals(false, Comics.drawn(app, photos))
        System.getenv("VENOM")?.let { File(File(it).parentFile, "venom.pdf") }?.takeIf { it.isFile }?.let { f -> assertEquals("a real one", true, Comics.drawn(app, Book("v", "scan", "", "Mine", 0, Format.PDF, 8, 130, 200, filePath = f.path))) }
    }

    @Test fun `a comic says what it is`() {
        val f = File(app.cacheDir, "i.cbz"); java.util.zip.ZipOutputStream(f.outputStream()).use { z -> z.putNextEntry(java.util.zip.ZipEntry("ComicInfo.xml")); z.write("<ComicInfo><Series>Nyoka &amp; Co</Series><Number>7</Number><Year>1949</Year><Writer>Ann Lee, Bob Ray</Writer><Publisher>Fawcett</Publisher><LanguageISO>en</LanguageISO></ComicInfo>".toByteArray()); z.closeEntry() }
        java.util.zip.ZipFile(f).use { Comics.info(it)!! }.let { assertEquals("Nyoka & Co #7", it.title); assertEquals("Ann Lee, Bob Ray", it.author); assertEquals("1949", it.year); assertEquals("Fawcett", it.publisher) }
    }

    @Test fun `a part of a series is found in the catalogue of comics`() = runBlocking {
        val asked = ArrayList<String>(); val c = Catalogue { u -> asked += u; when {
            "comics.org" in u && "/series/" in u -> """{"results":[{"id":5,"name":"Venom","year_began":2003,"language":"en","publisher":"Marvel"},{"id":9,"name":"Venom","year_began":2021,"language":"en","publisher":"Marvel"}]}"""
            "comics.org" in u && "series=9" in u -> """{"results":[{"number":"19","publication_date":"July 2023","cover_url":"https://files1.comics.org/a.jpg"}]}"""
            "comics.org" in u -> """{"results":[]}"""
            else -> throw IOException("HTTP 404") }.toByteArray() }
        val l = c.search(Clue("Venom #19", "", "", comic = Release.of("Venom 019 (2023) (Digital) (Shan-Empire)"))); val m = l.first()
        assertEquals("Venom #19", m.facts.title); assertEquals("2023", m.facts.year); assertEquals("Marvel", m.facts.publisher); assertEquals(1, m.art.size); assertTrue(asked.none { "Shan" in it || "Digital" in it })
    }
}
