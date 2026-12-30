package app.bookworm

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.ui.LocalPictures
import app.bookworm.ui.Pictures
import app.bookworm.ui.picture
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A place on a shelf that is given to another book must show that book, whether its cover is ready or still has to be made. */
@RunWith(AndroidJUnit4::class)
class PictureTest {
    @get:Rule val rule = createComposeRule()
    @Test fun `covers follow their books`() {
        val p = Pictures(ApplicationProvider.getApplicationContext()); var id by mutableStateOf("a"); var seen: ImageBitmap? = null; val sizes = mapOf("a" to 10, "b" to 20, "c" to 30)
        rule.setContent { CompositionLocalProvider(LocalPictures provides p) { val k = id; seen = picture("$k~c") { Thread.sleep(40); Bitmap.createBitmap(sizes.getValue(k), 5, Bitmap.Config.ARGB_8888) } } }
        for (next in listOf("a", "b", "a", "c", "b", "a", "c")) {
            id = next; repeat(20) { rule.waitForIdle(); seen?.let { assertEquals(sizes[next], it.width) }; Thread.sleep(10) }; rule.waitUntil(3000) { seen?.width == sizes[next] }
        }
    }

    /** The open book of the narrator's screen, with a sheet on its way over. */
    @Test fun `an open book turns its page`() {
        val W = 620; val H = 470; val b = android.graphics.Bitmap.createBitmap(W * 4, H * 2, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(0xFF24324A.toInt()); val s = app.bookworm.ui.Spread()
        fun page(n: Int) = android.graphics.Bitmap.createBitmap(400, 580, android.graphics.Bitmap.Config.ARGB_8888).also { x -> val k = android.graphics.Canvas(x); k.drawColor(0xFFFFFEFB.toInt()); val p = android.graphics.Paint(1).apply { textSize = 26f }; for (i in 0..15) k.drawText("page $n, line $i, words", 44f, 70f + i * 31, p) }
        val l = List(4) { page(it + 1) }; listOf(null, .12f, .3f, .45f, .55f, .7f, .88f, null).forEachIndexed { i, q -> val done = i == 7; c.save(); c.translate(i % 4 * W.toFloat(), i / 4 * H.toFloat())
            s.draw(c, android.graphics.RectF(16f, 24f, W - 16f, H - 24f), 1.45f, .13f, i / 8f, if (done) l[2] else l[0], if (q == null && !done) l[1] else l[3], q, l[1], l[2], 0xFF7A2F2B.toInt(), 0xFFFFFEFB.toInt(), .95f, android.graphics.Color.BLACK, android.graphics.BlurMaskFilter(24f, android.graphics.BlurMaskFilter.Blur.NORMAL)); c.restore() }
        System.getProperty("shots")?.let { d -> java.io.File(d, "openbook.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
