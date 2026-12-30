package app.bookworm.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.R
import app.bookworm.data.Captions
import app.bookworm.data.Script
import app.bookworm.voice.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max

/** The few words on show, which of them is being said, and how far the voice is into the sentence. */
@Stable
class Heard { var line by mutableStateOf<Line?>(null); var word by mutableIntStateOf(-1); var at by mutableFloatStateOf(0f); internal var n = 0L
    data class Line(val id: Long, val cue: Cue)
    /** Shows what belongs to [t] seconds into a sentence of [cues]. */
    fun show(cues: List<Cue>, t: Float) { val c = Cues.at(cues, t); if (c !== line?.cue) line = c?.let { Line(++n, it) }; at = t; word = c?.words?.indexOfLast { it.from <= t + .03f } ?: -1 }
}

/** Seconds into a sentence [long] seconds in length, from what the loudspeaker [says][at] and, while that stands still, from the time that goes by. */
class Steady(private val long: Float, private val pace: Float) { private var said = -1f; private var since = 0L; private var last = 0f
    fun at(said: Float, ms: Long): Float { if (said > this.said + .001f) { this.said = said; since = ms }; last = maxOf(last, minOf(this.said + (ms - since) / 1000f * pace, maxOf(long, said))); return last } }

/** The words of a line in as many rows as they need. Each one always gets its place, also when the room is too small for all of them. */
@Composable
private fun Rows(modifier: Modifier, rtl: Boolean, content: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(content, modifier) { all, room ->
    val l = all.map { it.measure(Constraints()) }; val rows = ArrayList<ArrayList<androidx.compose.ui.layout.Placeable>>(); var x = 0
    for (p in l) { if (rows.isEmpty() || x + p.width > room.maxWidth + 2) { rows.add(ArrayList()); x = 0 }; rows.last().add(p); x += p.width }
    val wide = rows.maxOfOrNull { r -> r.sumOf { it.width } } ?: 0; val highs = rows.map { r -> r.maxOf { it.height } }; val W = room.constrainWidth(wide); val H = highs.sum()
    layout(W, room.constrainHeight(H)) { var y = (room.constrainHeight(H) - H) / 2; rows.forEachIndexed { i, r -> var q = (W - r.sumOf { it.width }) / 2; for (p in if (rtl) r.asReversed() else r) { p.place(q, y + (highs[i] - p.height) / 2); q += p.width }; y += highs[i] } }
}

/** Follows the narrator. */
@Composable
fun rememberHeard(n: Narrator, most: Int): Heard {
    val h = remember(n) { Heard() }; val now = n.now; val playing = n.playing
    LaunchedEffect(now, most, playing) {
        val cues = Cues.share(now?.words.orEmpty(), most); if (now == null) { if (!n.waiting) h.line = null; return@LaunchedEffect }
        // some devices tell only now and then how much has been heard, and some stop telling: in between this counts on by itself
        val clock = Steady(now.seconds, n.rate); do { h.show(cues, if (playing) clock.at(n.spot, android.os.SystemClock.uptimeMillis()) else n.spot); delay(45) } while (playing)
    }
    return h
}

/** The ways in which subtitles come and go, with what each is like. */
val MOTIONS = listOf("Rise", "Fade", "Slide", "Drop", "Zoom", "Blur", "Bounce", "Flip", "Word by word", "Typewriter", "Mix", "None")
/** Colours for subtitles; the first follows the theme. */
val LETTERING = listOf("Theme" to null, "White" to Color.White, "Cream" to Color(0xFFFFEBC4), "Gold" to Color(0xFFFFC95C), "Sky" to Color(0xFF9CCBFF), "Mint" to Color(0xFFA4F0CB), "Rose" to Color(0xFFFFB3C7), "Lilac" to Color(0xFFD3BEFF))
private val SIZES = listOf(24, 31, 38, 46)
val SIZE_NAMES = listOf("Small", "Medium", "Large", "Largest")

private fun ease(q: Float): Float { val v = 1 - q.coerceIn(0f, 1f); return 1 - v * v * v }
private fun spring(q: Float): Float { val v = q.coerceIn(0f, 1f) - 1; return 1 + 2.70158f * v * v * v + 1.70158f * v * v }

/** A line of the book, a few words at a time. [text] is anything in the book's language, to choose the letters by. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Subtitle(heard: Heard, c: Captions, lang: String, modifier: Modifier = Modifier, scale: Float = 1f, hand: Int = 0, placed: ((Cue, Int, Rect) -> Unit)? = null) {
    val look = LocalLook.current; val context = LocalContext.current; val pics = LocalPictures.current; val line = heard.line
    BoxWithConstraints(modifier.semantics { line?.let { contentDescription = it.cue.text }; liveRegion = LiveRegionMode.Polite }, Alignment.Center) {
        val room = constraints; val dens = LocalDensity.current; val measure = rememberTextMeasurer()
        AnimatedContent(line, Modifier.fillMaxSize(), transitionSpec = { EnterTransition.None togetherWith fadeOut(tween(if (c.motion == "None") 1 else if (c.motion == "Word by word" || c.motion == "Typewriter") 90 else 150)) using SizeTransform(false) { _, _ -> snap() } }, contentAlignment = Alignment.Center, contentKey = { it?.id }, label = "subtitle") { l ->
            if (l == null) { Box(Modifier.fillMaxSize()); return@AnimatedContent }
            val words = l.cue.words; val text = l.cue.text; val arabic = Script.arabic(text); val rtl = arabic || Script.rtl(text)
            val face = remember(c.font, arabic, lang, hand) { if (arabic) { if (c.font.isNotEmpty() && pics.fonts.writes(c.font, text)) FontFamily(pics.fonts.face(c.font)) else FontFamily(Hands.face(context, R.font.crimson_bold, if (lang == "ur") "ہے ٹ $text" else text, true, hand)) } else if (c.font.isEmpty()) Type.head else FontFamily(pics.fonts.face(c.font)) }
            val lead = if (arabic) (if (lang == "ur" && hand == 0 || hand > 1) 1.95f else 1.5f) else 1.22f; val ink = LETTERING.getOrNull(c.color)?.second ?: look.text
            val style = TextStyle(fontFamily = face, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content, lineHeight = lead.em, letterSpacing = if (arabic || c.font.isNotEmpty()) TextUnit.Unspecified else (-.02).em)
            // as large as asked for, but never larger than the room it has
            val size = remember(l.id, room, style, c.size, scale) {
                val want = SIZES[c.size.coerceIn(SIZES.indices)] * scale * if (arabic) 1.08f else 1f; val px = with(dens) { want.sp.toPx() }
                val wide = words.map { measure.measure(it.text, style.copy(fontSize = want.sp), softWrap = false, maxLines = 1).size.width + if (it.gap) px * .28f else 0f }; var k = 1f
                while (k > .3f) { var lines = 1; var x = 0f; for (w in wide) { val v = w * k + 2; if (x > 0 && x + v > room.maxWidth) { lines++; x = 0f }; x += v }; if (wide.max() * k <= room.maxWidth && lines * px * k * lead <= room.maxHeight) break; k -= .05f }; want * k
            }
            val how = if (c.motion == "Mix") MOTIONS[(abs(l.id * 7 + 3) % (MOTIONS.size - 2)).toInt()] else c.motion
            val step = when (how) { "Rise", "Drop" -> 55f; "Bounce", "Flip" -> 75f; else -> 0f }; val long = when (how) { "Bounce" -> 460f; "Blur", "Zoom" -> 420f; else -> 340f }; val all = long + step * words.size
            val t = remember { Animatable(0f) }; LaunchedEffect(Unit) { if (how == "None") t.snapTo(all) else t.animateTo(all, tween(all.toInt(), easing = LinearEasing)) }
            val away by transition.animateFloat({ tween(190) }, label = "away") { if (it == EnterExitState.PostExit) 1f else 0f }; val way = if (rtl) -1f else 1f
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Rows(Modifier.graphicsLayer {
                        when (how) { "Rise" -> translationY = -away * 16.dp.toPx(); "Drop" -> translationY = away * 16.dp.toPx(); "Slide" -> { val e = ease(t.value / long); translationX = way * ((1 - e) * 90.dp.toPx() - away * 70.dp.toPx()); alpha = e }
                            "Zoom" -> { val e = ease(t.value / long); val s = .72f + .28f * e + away * .14f; scaleX = s; scaleY = s; alpha = e }; "Fade" -> alpha = (t.value / long).coerceIn(0f, 1f)
                            "Blur" -> { val e = ease(t.value / long); alpha = e; if (android.os.Build.VERSION.SDK_INT >= 31) { val r = ((1 - e) + away) * 13.dp.toPx(); renderEffect = if (r > .6f) BlurEffect(r, r, TileMode.Decal) else null } } }
                    }.clearAndSetSemantics {}, rtl) {
                        words.forEachIndexed { i, w ->
                            val now = heard.word.takeIf { heard.line?.id == l.id } ?: words.size
                            val tone by animateColorAsState(if (!c.spoken || i < now) ink else if (i == now) (if (c.color == 0) look.button else ink) else ink.copy(alpha = .46f), tween(150), label = "tone")
                            BasicText(w.text, (if (placed == null) Modifier else Modifier.onGloballyPositioned { placed(l.cue, i, Rect(it.positionInRoot(), it.size.toSize())) }).padding(horizontal = with(dens) { if (w.gap) (size * .14f).sp.toDp() else 0.dp }).then(when (how) {
                                // the words to come wait faintly in their places, so that a line never looks as if it had ended
                                "Word by word" -> { val e by animateFloatAsState(if (i <= now) 1f else 0f, tween(200), label = "word"); Modifier.graphicsLayer { alpha = (.26f + .74f * e) * ((t.value - 60) / 120).coerceIn(0f, 1f); translationY = (1 - e) * 5.dp.toPx() } }
                                // uncovered from the side it is read from, so that joined letters are never torn apart
                                "Typewriter" -> Modifier.drawWithContent { val q = if (heard.line?.id != l.id) 1f else ((heard.at + .06f - w.from) / (w.to - w.from).coerceAtLeast(.05f)).coerceIn(0f, 1f); val n = w.text.length; val part = kotlin.math.ceil(q * n) / n * this.size.width; if (q >= 1f) drawContent() else if (q > 0f) { if (rtl) clipRect(this.size.width - part, -this.size.height, this.size.width, this.size.height * 2) { this@drawWithContent.drawContent() } else clipRect(0f, -this.size.height, part, this.size.height * 2) { this@drawWithContent.drawContent() } } }
                                "Rise", "Drop" -> Modifier.graphicsLayer { val e = ease((t.value - i * step) / long); alpha = e; translationY = (1 - e) * (if (how == "Rise") 26 else -26).dp.toPx() }
                                "Bounce" -> Modifier.graphicsLayer { val q = (t.value - i * step) / long; val s = max(0f, spring(q)); alpha = (q * 3).coerceIn(0f, 1f); scaleX = s; scaleY = s }
                                "Flip" -> Modifier.graphicsLayer { val e = ease((t.value - i * step) / long); alpha = e; rotationX = (1 - e) * 88; cameraDistance = 14 * density }
                                else -> Modifier
                            }), style.copy(color = tone, fontSize = size.sp, shadow = Shadow(if (look.isNight || c.color > 0) Color.Black.copy(alpha = .35f) else Color.White.copy(alpha = .5f), androidx.compose.ui.geometry.Offset(0f, 2f), 10f)), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

/** One sentence over and over, to see what the choices do. */
@Composable
fun SubtitlePreview(model: AppModel, lang: String, modifier: Modifier = Modifier) {
    val c = model.memory.settings.captions; val heard = remember { Heard() }; val text = Narrator.SAMPLES[lang] ?: Narrator.SAMPLES.getValue("en")
    LaunchedEffect(lang, c.words, c.motion) {
        val words = ArrayList<Spoken>(); var t = .1f; for ((w, gap) in Cues.split(text, lang)) { val s = .16f + .055f * w.length; words += Spoken(w, t, t + s, gap); t += s + if (w.last() in ".,،۔。、;:") .35f else .03f }
        val cues = Cues.share(words, c.words); while (true) { var at = 0f; while (at < t + .8f) { heard.show(cues, at); delay(45); at += .045f } }
    }
    Subtitle(heard, c, lang, modifier, .8f, model.memory.settings.hand)
}

/** Everything about the words on the narrator's screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleChoices(model: AppModel, lang: String, preview: Boolean = true) {
    val c = model.memory.settings.captions; val look = LocalLook.current; fun set(f: (Captions) -> Captions) = model.settings { it.copy(captions = f(it.captions)) }
    if (preview) CompositionLocalProvider(LocalLook provides look.at(1f)) { Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp)).background(Brush.verticalGradient(listOf(Color(0xFF33265A), Color(0xFF0C0A12)))).padding(18.dp), Alignment.Center) { if (c.on) SubtitlePreview(model, lang, Modifier.fillMaxSize()) else Words("Subtitles are off", 16.sp) } }
    Choice("Subtitles", "The words being read, a few at a time", c.on) { on -> set { it.copy(on = on) } }
    if (!c.on) return
    Slide("Words at a time", c.words.toFloat(), 2f..8f, 6, { "%d".format(it.toInt()) }) { v -> set { it.copy(words = v.toInt()) } }
    Words("How they appear", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { MOTIONS.forEach { m -> Flat(m, main = c.motion == m) { set { it.copy(motion = m) } } } }
    Words("Size", 17.sp, weight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { SIZE_NAMES.forEachIndexed { i, n -> Flat(n, Modifier.weight(1f), pad = 2.dp, main = c.size == i, radius = 24.dp) { set { it.copy(size = i) } } } }
    Words("Colour: ${LETTERING.getOrElse(c.color) { LETTERING[0] }.first}", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        LETTERING.forEachIndexed { i, (n, k) -> val j = rememberJelly()
            Canvas(Modifier.size(50.dp).jelly(j, .2f).tap("$n subtitles") { set { it.copy(color = i) } }.semantics { selected = c.color == i }) { val r = this.size.minDimension / 2 - 6.dp.toPx(); drawCircle(look.shadow.copy(alpha = .3f), r + .8.dp.toPx())
                if (k == null) drawCircle(Brush.linearGradient(listOf(Color.White, look.button)), r) else drawCircle(k, r); if (c.color == i) drawCircle(look.text, r + 4.dp.toPx(), style = Stroke(2.2.dp.toPx())) } }
    }
    Choice("Follow the voice", "The word being said lights up", c.spoken) { on -> set { it.copy(spoken = on) } }
    val fonts = LocalPictures.current.fonts; val list = remember { listOf(CoverFont("", "Automatic")) + model.fonts.all() }
    Words("Font: ${list.firstOrNull { it.id == c.font }?.name ?: "Automatic"}", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        list.forEach { f -> val j = rememberJelly(); val on = f.id == c.font; val face = remember(f.id) { if (f.id.isEmpty()) Type.head else FontFamily(fonts.face(f.id)) }; val gone = remember(f.id) { if (f.id.isEmpty()) emptySet() else fonts.missing(f.id) }
            Box(Modifier.heightIn(min = 48.dp).jelly(j, .12f).clip(RoundedCornerShape(22.dp)).background(if (on) look.bar1.copy(alpha = if (look.isNight) .30f else .20f) else look.chip).tap("${f.name} font") { set { it.copy(font = f.id) } }.semantics { selected = on }.padding(horizontal = 16.dp), Alignment.Center) { Words(f.name, 18.sp, font = if (f.name.any { it in gone }) Type.figtree else face, lines = 1) } }
    }
}
