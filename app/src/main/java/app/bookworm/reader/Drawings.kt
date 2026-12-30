package app.bookworm.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.bookworm.data.Book
import app.bookworm.data.Format
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.math.min
import kotlin.math.roundToInt

/** The pages of a comic, whether they are pictures in an archive or the pages of a PDF. */
internal class Drawings(book: Book) : Closeable {
    private val zip = if (book.format == Format.CBZ) java.util.zip.ZipFile(book.filePath!!) else null; private val names = zip?.let(app.bookworm.data.Formats::pictures).orEmpty()
    private val fd = if (zip == null) ParcelFileDescriptor.open(File(book.filePath!!), ParcelFileDescriptor.MODE_READ_ONLY) else null; private val pdf = fd?.let(::PdfRenderer)
    private val sizes = java.util.concurrent.ConcurrentHashMap<Int, Pair<Int, Int>>(); private var closed = false
    val count = pdf?.pageCount ?: names.size

    private fun bytes(page: Int): ByteArray? = try { zip!!.getInputStream(zip.getEntry(names[page])).use { it.readBytes() } } catch (_: IllegalStateException) { null } catch (_: IOException) { null }
    private fun <T> leaf(page: Int, f: (PdfRenderer.Page) -> T): T? = synchronized(pdf!!) { if (closed) null else pdf.openPage(page).use(f) }

    /** Its width and height, in measures of its own. */
    fun size(page: Int): Pair<Int, Int>? = sizes[page] ?: (if (pdf != null) leaf(page) { it.width to it.height } else { val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; try { zip!!.getInputStream(zip.getEntry(names[page])).use { BitmapFactory.decodeStream(it, null, o) } } catch (_: IllegalStateException) {} catch (_: IOException) {}; if (o.outWidth > 0) o.outWidth to o.outHeight else null })?.also { sizes[page] = it }

    /** The part of a page between two heights, about [width] wide or somewhat more. */
    fun picture(page: Int, width: Int, from: Float = 0f, to: Float = 1f): Bitmap? {
        val (w, h) = size(page) ?: return null
        if (pdf != null) return leaf(page) { p -> val k = min(width.coerceAtLeast(1) / w.toFloat(), 4096f / h); val b = Bitmap.createBitmap((w * k).roundToInt().coerceAtLeast(1), (h * k * (to - from)).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); p.render(b, null, Matrix().apply { setScale(k, k); postTranslate(0f, -from * h * k) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); b }
        val b = bytes(page) ?: return null; val less = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((w / width.coerceAtLeast(1)).coerceAtLeast(1)) }
        if (from == 0f && to == 1f) return BitmapFactory.decodeByteArray(b, 0, b.size, less)
        val r = Rect(0, (from * h).roundToInt(), w, (to * h).roundToInt().coerceAtLeast(1))
        try { @Suppress("DEPRECATION") val d = BitmapRegionDecoder.newInstance(b, 0, b.size, false); if (d != null) { val x = d.decodeRegion(r, less); d.recycle(); if (x != null) return x } } catch (_: IOException) {} catch (_: RuntimeException) {}
        val all = BitmapFactory.decodeByteArray(b, 0, b.size, less) ?: return null; val y = (from * all.height).toInt(); return Bitmap.createBitmap(all, 0, y, all.width, ((to * all.height).toInt() - y).coerceIn(1, all.height - y)).also { if (it !== all) all.recycle() }
    }
    override fun close() { zip?.close(); if (pdf != null) synchronized(pdf) { if (!closed) { closed = true; pdf.close(); fd?.close() } } }
}
