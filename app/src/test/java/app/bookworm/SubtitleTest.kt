package app.bookworm

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.Captions
import app.bookworm.ui.*
import app.bookworm.voice.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class) @Config(qualifiers = "w412dp-h892dp-port-xhdpi") class SubtitleTest {
    init { android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4)) }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    /** In rooms of every shape each word of a line has its place, inside the room. */
    @Test fun `no word is left out`() {
        val text = listOf("Extraordinarily, she whispered nothing.", "“Unquestionably!” cried the Lieutenant-Commander, thunderstruck.", "It was the best of times, it was the worst of times, it was the age of wisdom.", "Notwithstanding circumstances aforementioned, understandably.")
        val urdu = "ایک دفعہ کا ذکر ہے کہ ایک دور دراز شہر میں ایک بوڑھا آدمی رہتا تھا۔"
        val pics = Pictures(rule.activity); val heard = Heard(); var c by mutableStateOf(Captions(motion = "None")); var w by mutableStateOf(394.dp); var h by mutableStateOf(200.dp); var lang by mutableStateOf("en"); val at = HashMap<Int, Rect>(); var now: Cue? = null; var room = Rect.Zero
        rule.runOnUiThread { rule.activity.setContent { CompositionLocalProvider(LocalPictures provides pics) { Box(Modifier.fillMaxSize(), Alignment.TopStart) { Subtitle(heard, c, lang, Modifier.requiredSize(w, h), placed = { cue, i, r -> if (cue === now) at[i] = r }) } } } }
        var lines = 0; val lost = ArrayList<String>()
        for ((l, t) in text.map { "en" to it } + ("ur" to urdu)) for (size in 0..3) for ((ww, hh) in listOf(394 to 200, 394 to 96, 394 to 60, 250 to 70, 410 to 48)) for (most in listOf(3, 5, 8)) {
            var x = 0f; val cues = Cues.share(Cues.split(t, l).map { (a, g) -> Spoken(a, x, x + .3f, g).also { x += .3f } }, most)
            for (cue in cues) { rule.runOnUiThread { at.clear(); now = cue; lang = l; c = c.copy(size = size); w = ww.dp; h = hh.dp; heard.show(listOf(cue), cue.from) }; rule.waitForIdle(); lines++
                val d = rule.activity.resources.displayMetrics.density; room = Rect(0f, 0f, ww * d, hh * d); val gone = cue.words.indices.filter { at[it].let { r -> r == null || r.width <= 0 || r.right > room.right + 2 || r.left < -2 || r.top < -hh * d * .5f || r.bottom > room.bottom * 1.5f } }; if (gone.isNotEmpty()) lost += "$ww×$hh size $size: ${cue.text} lost ${gone.map { cue.words[it].text }} ${gone.map { at[it] }}" }
        }
        println("AWARD subtitles: $lines lines, ${lost.size} with words missing"); lost.take(12).forEach { println("AWARD   $it") }; assertTrue(lost.firstOrNull(), lost.isEmpty())
    }
}
