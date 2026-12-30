package app.bookworm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import app.bookworm.data.Book
import app.bookworm.data.Format
import app.bookworm.reader.*
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import org.robolectric.annotation.Config
import java.io.File

/** Android's own PDF reader is missing on this machine; another one stands in for it, with the same questions and answers. */
@Implements(PdfRenderer::class)
class Printed {
    lateinit var doc: PDDocument; var open = false
    @Implementation fun __constructor__(fd: ParcelFileDescriptor) { doc = PDDocument.load(java.io.FileInputStream(fd.fileDescriptor).readBytes()) }
    @Implementation fun getPageCount() = doc.numberOfPages
    @Implementation fun openPage(i: Int): PdfRenderer.Page { check(!open) { "one page at a time" }; open = true; val p = org.robolectric.shadow.api.Shadow.newInstanceOf(PdfRenderer.Page::class.java); org.robolectric.shadow.api.Shadow.extract<PrintedPage>(p).also { it.home = this; it.i = i }; return p }
    @Implementation fun close() { doc.close() }
}
@Implements(PdfRenderer.Page::class)
class PrintedPage {
    lateinit var home: Printed; var i = 0; private val box get() = home.doc.getPage(i).cropBox
    @Implementation fun getWidth() = box.width.toInt()
    @Implementation fun getHeight() = box.height.toInt()
    @Implementation fun close() { home.open = false }
    @Implementation fun render(b: Bitmap, clip: Rect?, m: Matrix?, mode: Int) { val c = Canvas(b); if (m != null) c.concat(m) else c.scale(b.width / box.width, b.height / box.height); PDFRenderer(home.doc).renderPageToGraphics(i, android.graphics.Paint().apply { color = -1 }, c, 1f) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = Application::class, shadows = [Printed::class, PrintedPage::class])
class PdfTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    /** Pages with one black block each, so that where it lands can be measured. */
    private fun book(): Book { val f = File(app.cacheDir, "p.pdf"); com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        PDDocument().use { d -> for (i in 0 until 10) { val pg = com.tom_roush.pdfbox.pdmodel.PDPage(com.tom_roush.pdfbox.pdmodel.common.PDRectangle(400f, 600f)); d.addPage(pg); com.tom_roush.pdfbox.pdmodel.PDPageContentStream(d, pg).use { c -> if (i != 2) c.addRect(100f, 150f, 200f, 300f) else c.addRect(40f, 150f, 260f, 300f); c.fill() } }; d.save(f) }
        return Book("p1", "Printed", "", "Mine", 0, Format.PDF, 10, 130, 200, filePath = f.path) }
    private fun dark(b: Bitmap, x: Float, y: Float) = android.graphics.Color.luminance(b.getPixel((x * b.width).toInt().coerceIn(0, b.width - 1), (y * b.height).toInt().coerceIn(0, b.height - 1))) < .2f

    @Test fun `a part of a page looks like the same part of the whole`() {
        val b = book(); for (rtl in listOf(false, true)) for (two in listOf(false, true)) for (trim in listOf(false, true)) kotlinx.coroutines.runBlocking { Pages.make(app, b, PageStyle(500, 800, 1f, 20f, false, two, 0, 0, rtl, trim = trim)) }.use { p ->
            for (page in 0..3) { val whole = p.draw(page); for (r in listOf(RectF(0f, 0f, 250f, 400f), RectF(100f, 250f, 400f, 650f), RectF(300f, 500f, 500f, 800f))) { val near = p.draw(page, r, 2.5f); assertEquals((r.width() * 2.5f).toInt(), near.width); var off = 0
                for (i in 1 until 20) for (j in 1 until 20) { val x = (r.left + r.width() * i / 20) / 500; val y = (r.top + r.height() * j / 20) / 800; if (dark(whole, x, y) != dark(near, i / 20f, j / 20f)) off++ }; assertTrue("rtl $rtl two $two trim $trim page $page $r: $off", off <= 20) } } }
    }

    @Test fun `without its white edges the print fills the page, and nothing is lost`() {
        val b = book()
        fun wide(trim: Boolean, page: Int) = kotlinx.coroutines.runBlocking { Pages.make(app, b, PageStyle(500, 800, 1f, 20f, false, false, 0, 0, trim = trim)) }.use { p -> val x = p.draw(page); val on = (0 until 500).filter { dark(x, it / 500f, .5f) }; on.first() to on.last() }
        assertEquals(125f, wide(false, 0).first.toFloat(), 3f); assertEquals(375f, wide(false, 0).second.toFloat(), 3f); val (l, r) = wide(true, 0); assertTrue("$l $r", l in 1..60 && r in 440..498); val (l2, r2) = wide(true, 2); assertTrue("$l2 $r2", l2 in 1..60 && r2 in 440..498)
    }

    @Test fun `inks and papers`() {
        val b = book()
        fun at(s: PageStyle, x: Float) = kotlinx.coroutines.runBlocking { Pages.make(app, b, s) }.use { it.draw(0).let { d -> d.getPixel((d.width * x).toInt(), d.height / 2) } }
        fun near(a: Int, c: Int) = assertTrue("%08x %08x".format(a, c), listOf(16, 8, 0).all { kotlin.math.abs((a shr it and 255) - (c shr it and 255)) < 26 })
        val s = PageStyle(500, 800, 1f, 20f, false, false, 0, 0); near(at(s, .5f), 0xFF000000.toInt()); near(at(s.copy(ink = 0xFF1F3A7A.toInt()), .5f), 0xFF1F3A7A.toInt()); near(at(s.copy(tone = 0xFFE9D7B5.toInt()), .9f), 0xFFE9D7B5.toInt())
        val n = s.copy(dark = true, tone = 0xFF000000.toInt()); assertEquals(0xFF000000.toInt(), at(n, .9f)); near(at(n.copy(ink = 0xFFE5B06A.toInt(), strong = 1f), .5f), 0xFFE5B06A.toInt()); assertEquals("a stronger ink leaves the paper alone", 0xFF000000.toInt(), at(n.copy(strong = 1f), .9f))
    }
}
