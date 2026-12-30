package app.bookworm.ui

import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.bookworm.data.Dictionary
import app.bookworm.data.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/** The four pens. */
val PENS = listOf("Yellow" to Color(0xFFFFD84D), "Green" to Color(0xFF7FDD8B), "Blue" to Color(0xFF79BBFF), "Pink" to Color(0xFFFF9AC4))

/**
 * The glass that grows out of a held word. First it is a small menu; asking for the meaning makes the same piece of glass
 * swell into a dictionary card, so there is only ever one sheet over the page and nothing is stacked on it.
 */
@Composable
fun WordPop(word: Rect, text: String, pen: Int?, canMark: Boolean, dictionary: Dictionary, look: String?, onLook: (String) -> Unit, onPen: (Int) -> Unit, onRemove: () -> Unit, onCopy: () -> Unit, onClose: () -> Unit, onTell: (() -> Unit)? = null) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = LocalDensity.current; val W = with(d) { maxWidth.toPx() }; val H = with(d) { maxHeight.toPx() }; val dp = d.density; val gap = 14 * dp; val card = look != null
    val w = (if (card) minOf(W - 24 * dp, 460 * dp) else minOf(W - 24 * dp, 330 * dp)); val h = if (card) minOf(H * .60f, 470 * dp) else ((if (canMark) 128 else 72) + (if (onTell != null) 56 else 0)) * dp
    val fits = word.top - gap - h >= 24 * dp || word.bottom + gap + h <= H - 24 * dp
    // a card too tall for above or below stands at the word's side, on a screen wide enough for that
    val aside = if (fits) null else if (word.right + gap + w <= W - 12 * dp) word.right + gap else if (word.left - gap - w >= 12 * dp) word.left - gap - w else null
    val x = aside ?: (word.center.x - w / 2).coerceIn(12 * dp, (W - 12 * dp - w).coerceAtLeast(12 * dp))
    // beside the word, never on it: above when there is room, otherwise below
    val up = word.top - gap - h; val down = word.bottom + gap; val y = if (aside != null) (word.center.y - h / 2).coerceIn(24 * dp, (H - 24 * dp - h).coerceAtLeast(24 * dp)) else if (up >= 24 * dp) up else if (down + h <= H - 24 * dp) down else if (word.center.y > H / 2) 24 * dp else H - 24 * dp - h
    val goal = Rect(Offset(x, y), Size(w, h)); val at = remember { Animatable(Rect(word.center, word.center).inflate(24 * dp), Rect.VectorConverter) }; val calm = !android.animation.ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(goal) { if (calm) at.snapTo(goal) else at.animateTo(goal, spring(1f, 520f, Rect(.5f, .5f, .5f, .5f))) }
    val r = at.value; val radius = 32.dp
    Box(Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }.size(with(d) { r.width.coerceAtLeast(1f).toDp() }, with(d) { r.height.coerceAtLeast(1f).toDp() })
        .glass(radius, LocalLook.current.panel.copy(alpha = if (card) .64f else .56f), blur = if (card) 5.dp else 4.5.dp, depth = if (card) 46.dp else 30.dp).solid().clip(RoundedCornerShape(radius))) {
        AnimatedContent(look, Modifier.wrapContentSize(Alignment.TopCenter, true), transitionSpec = { fadeIn(tween(220, 90)) togetherWith fadeOut(tween(90)) }, label = "word") { l ->
            val size = Modifier.requiredSize(with(d) { w.toDp() }, with(d) { h.toDp() })
            if (l == null) Menu(size, pen, canMark, { onLook(text) }, onPen, onRemove, onCopy, onTell) else Meanings(l, dictionary, size, onLook, onClose)
        }
    }
}

/** Something to press on a sheet of glass: a tint rather than more glass, rounded to follow the sheet's own corners. */
@Composable
fun Flat(text: String, modifier: Modifier = Modifier, icon: String? = null, radius: Dp = 22.dp, main: Boolean = false, pad: Dp = 14.dp, onClick: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly()
    Row(modifier.heightIn(min = 48.dp).jelly(j, .12f).clip(RoundedCornerShape(radius)).background(if (main) look.bar1.copy(alpha = if (look.isNight) .30f else .20f) else look.chip).tap(text, onClick).padding(horizontal = pad), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, Modifier.jiggle(j), size = 20.dp); Spacer(Modifier.width(8.dp)) }
        Words(text, 15.sp, Modifier.clearAndSetSemantics {}, weight = FontWeight.SemiBold, lines = 1)
    }
}

@Composable
private fun Menu(modifier: Modifier, pen: Int?, canMark: Boolean, onLook: () -> Unit, onPen: (Int) -> Unit, onRemove: () -> Unit, onCopy: () -> Unit, onTell: (() -> Unit)?) = Column(modifier.padding(10.dp), Arrangement.SpaceBetween) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Flat("Dictionary", Modifier.weight(1.35f).height(52.dp), Icons.book, main = true, onClick = onLook); Flat("Copy", Modifier.weight(1f).height(52.dp), Icons.copy, onClick = onCopy) }
    if (onTell != null) Flat("Read aloud from here", Modifier.fillMaxWidth().height(48.dp), Icons.speak, onClick = onTell)
    if (canMark) Row(Modifier.fillMaxWidth().height(50.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        PENS.forEachIndexed { i, (name, c) ->
            val j = rememberJelly(); val look = LocalLook.current
            Box(Modifier.size(50.dp).jelly(j, .3f).tap(if (pen == i) "$name highlight, chosen" else "Highlight in ${name.lowercase()}") { onPen(i) }, Alignment.Center) {
                Canvas(Modifier.size(34.dp)) {
                    drawCircle(c.copy(alpha = .5f), this.size.width * .5f, Offset(this.size.width / 2, this.size.height * .56f)); drawCircle(Brush.verticalGradient(listOf(lerp(c, Color.White, .35f), c, lerp(c, Color.Black, .12f)))); drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = 0f)), 0f, this.size.height * .45f), Offset(this.size.width * .2f, this.size.height * .05f), Size(this.size.width * .6f, this.size.height * .38f))
                    if (pen == i) drawCircle(look.text, this.size.width * .5f + 3.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
            }
        }
        val j = rememberJelly(); Box(Modifier.size(50.dp).jelly(j, .26f).then(if (pen != null) Modifier.tap("Remove the highlight", onRemove) else Modifier.semantics { invisibleToUser() }), Alignment.Center) { Icon(Icons.bin, Modifier.jiggle(j), LocalLook.current.text.copy(alpha = if (pen != null) 1f else .3f), 22.dp) }
    }
}

/** The dictionary itself, for a card in the reader or in the history. */
@Composable
fun Meanings(word: String, dictionary: Dictionary, modifier: Modifier, onLook: (String) -> Unit, onClose: () -> Unit) {
    val look = LocalLook.current; var found by remember(word) { mutableStateOf<List<Entry>?>(null) }; val context = LocalContext.current; val speaker = remember { Speaker(context.applicationContext) }; DisposableEffect(Unit) { onDispose { speaker.close() } }
    LaunchedEffect(word) { found = withContext(Dispatchers.IO) { dictionary.look(word) } }
    val list = found; val first = list?.firstOrNull(); val shown = first?.let { it.asked ?: it.word } ?: Dictionary.tidy(word).ifEmpty { word }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) { Words(shown, if (shown.length > 16) 21.sp else 29.sp, weight = FontWeight.Bold, font = Type.serif, lines = 2, height = 1.1.em, modifier = Modifier.semantics { heading() }) }
            RoundButton(Icons.speak, "Hear “$shown”", Modifier.background(look.chip, CircleShape), onGlass = false) { speaker.say(shown) }; Spacer(Modifier.width(8.dp))
            RoundButton(Icons.close, "Close the dictionary", Modifier.background(look.chip, CircleShape), onGlass = false, onClick = onClose)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 22.dp), Arrangement.spacedBy(10.dp)) {
            if (list != null && list.isEmpty()) Words(if (shown.any(app.bookworm.data.Script::rtl)) "The dictionary only covers English so far. You can still highlight or copy this word." else "This word is not in the dictionary. It may be a name, or in another language.", 17.sp, Modifier.padding(top = 6.dp))
            list?.forEachIndexed { n, e ->
                if (n > 0) Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(look.track))
                if (e.asked != null) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Words(if (n == 0) "A form of" else "Also a form of", 15.sp, color = look.soft); Words(e.word, 19.sp, weight = FontWeight.Bold, font = Type.serif) }
                if (e.sound.isNotEmpty()) Words("/${e.sound}/", 16.sp, color = look.soft)
                var no = 0; var kind = ""
                e.meanings.forEach { m ->
                    if (m.kind != kind) { kind = m.kind; no = 0; Words(kind.replaceFirstChar { it.uppercase() }, 15.sp, Modifier.padding(top = 4.dp), look.bar1, FontWeight.Bold) }; no++; val many = e.meanings.count { it.kind == m.kind } > 1
                    Row(Modifier.fillMaxWidth()) {
                        if (many) Words("$no", 16.sp, Modifier.width(24.dp), look.soft, FontWeight.SemiBold)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                            Words(m.text.replaceFirstChar { it.uppercase() }, 17.sp); if (m.example.isNotEmpty()) Words("“${m.example}”", 17.sp, color = look.soft, font = Type.serif)
                            if (m.same.isNotEmpty()) Links("Similar", m.same, onLook); if (m.opposite.isNotEmpty()) Links("Opposite", m.opposite, onLook)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Links(name: String, words: List<String>, onLook: (String) -> Unit) {
    val look = LocalLook.current
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Words("$name:", 15.sp, Modifier.padding(end = 4.dp), look.soft)
        words.take(5).forEach { w -> Box(Modifier.heightIn(min = 40.dp).tap("Look up $w") { onLook(w) }.padding(horizontal = 5.dp), Alignment.Center) { Words(w, 15.sp, weight = FontWeight.SemiBold, color = look.bar1) } }
    }
}

/** The phone's own voice; it is only started the first time a word is played. */
private class Speaker(private val context: android.content.Context) {
    private var voice: TextToSpeech? = null; private var ready = false; private var next: String? = null
    fun say(word: String) {
        if (voice == null) voice = TextToSpeech(context) { if (it == TextToSpeech.SUCCESS) { ready = true; voice?.language = Locale.US; next?.let(::say); next = null } }
        if (ready) voice?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word") else next = word
    }
    fun close() { voice?.shutdown(); voice = null; ready = false }
}
