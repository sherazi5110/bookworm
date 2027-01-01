package app.bookworm.ui

import android.graphics.BlurMaskFilter
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.data.Book
import app.bookworm.data.Format
import app.bookworm.reader.PageSlider
import app.bookworm.reader.PageStyle
import app.bookworm.reader.Pages
import app.bookworm.reader.PaperSound
import kotlinx.coroutines.*
import kotlin.math.roundToInt

/** The pages of the book on the narrator's screen, small ones, a few drawn ahead. [at] is the left-hand page of the open two. */
@Stable
private class Leaves(val pages: Pages, start: Int) {
    val ready = mutableStateMapOf<Int, android.graphics.Bitmap>(); var at by mutableIntStateOf(start); var goal by mutableIntStateOf(start)
    /** The sheet on its way: from which pages to which. */
    var move by mutableStateOf<Pair<Int, Int>?>(null); val way = Animatable(0f)
    operator fun get(i: Int) = ready[i]
    suspend fun need(vararg l: Int) { for (i in l) if (i !in ready && i in 0..pages.count) ready[i] = withContext(Dispatchers.Default) { pages.draw(i) } }
    suspend fun run(sound: PaperSound) {
        need(at, at + 1)
        snapshotFlow { goal }.collect { g ->
            if (g != at) {
                need(g, g + 1); val on = g > at; move = at to g; way.snapTo(if (on) 0f else 1f); var was = way.value; var clock = System.nanoTime()
                way.animateTo(if (on) 1f else 0f, tween(1150, easing = CubicBezierEasing(.45f, .05f, .3f, 1f))) { val n = System.nanoTime(); val dt = ((n - clock) / 1e9f).coerceAtLeast(.008f); sound.move(kotlin.math.abs(value - was) / dt * 1500); was = value; clock = n }
                at = g; move = null; sound.land(.6f)
            }
            need(g + 2, g + 3, g - 2, g - 1); ready.keys.filter { it !in g - 2..g + 3 }.forEach { ready.remove(it) }
        }
    }
}

/** How many letters a narrator says in a second, about. */
private fun rate(lang: String) = when (lang) { "zh" -> 4.2f; "ja" -> 7f; "ko" -> 6.5f; "ur", "ar", "fa", "he" -> 11f; "hi" -> 12f; else -> 14.5f }
private fun left(seconds: Float): String { val m = (seconds / 60).roundToInt(); return if (m < 1) "Nearly over" else if (m < 60) "About $m min left" else (m / 60).let { h -> val r = m % 60 / 10 * 10; "About $h h${if (r > 0 && h < 10) " $r min" else ""} left" } }

/**
 * A book being read aloud, filling the screen: the words on top, the book itself open below them with its pages turning,
 * and everything there is to press at the foot.
 */
@Composable
fun Stage(model: AppModel, book: Book, W: Dp, H: Dp, top: Dp, bottom: Dp, room: Backdrop, onDown: () -> Unit, onPages: () -> Unit) {
    val n = model.narrator; val set = model.memory.settings; val look = LocalLook.current; val night = look.isNight; val dens = LocalDensity.current; val context = LocalContext.current
    val heard = rememberHeard(n, set.captions.words); var open by remember { mutableStateOf<String?>(null) }; BackHandler { if (open != null) open = null else onDown() }
    val lying = H < 520.dp; val wide = W >= 720.dp && !lying; val tone = Color(Pages.tone(false)); val cloth = book.style?.color ?: book.color

    // ---- the book ----
    val bookW = if (lying) W * .44f else if (wide && W > H) minOf(W * .5f, 860.dp) else minOf(W * if (wide) .8f else .97f, 860.dp); val pw = with(dens) { (bookW / 2.1f).roundToPx() }.coerceIn(200, 900); val inside by produceState<Float?>(null, book.id) { if (book.format == app.bookworm.data.Format.PDF) value = withContext(Dispatchers.IO) { app.bookworm.reader.PdfPages.shape(book) } }; val shape = (inside ?: (book.heightMm / book.widthMm.toFloat())).coerceIn(1.0f, 1.9f); val ph = (pw * shape).roundToInt()
    var leaves by remember(book.id) { mutableStateOf<Leaves?>(null) }; val sound = remember { PaperSound() }; LaunchedEffect(set.sound) { sound.on = set.sound }; LaunchedEffect(Unit) { launch(Dispatchers.Default) { sound.prepare() } }; DisposableEffect(Unit) { onDispose { sound.release() } }
    LaunchedEffect(book.id, pw, ph, set.hand, set.type) {
        val d = pw / 420f; val style = PageStyle(pw, ph, d, pw / 25f, false, true, 0, 0, book.rtl, set.hand, type = set.type)
        val p = try { withContext(Dispatchers.Default) { Pages.make(context.applicationContext, book, style) } } catch (e: CancellationException) { throw e } catch (_: Exception) { return@LaunchedEffect }
        try { val s = p.pageAt(n.now?.from?.takeIf { n.now?.page == -1 } ?: n.now?.page ?: model.memory.heard[book.id] ?: model.memory.position[book.id] ?: 0); val l = Leaves(p, s / 2 * 2); leaves = l; l.run(sound) } finally { withContext(NonCancellable + Dispatchers.Default) { p.close() } }
    }
    val now = n.now; LaunchedEffect(now, leaves) {
        val l = leaves ?: return@LaunchedEffect; val s = now ?: return@LaunchedEffect; val from = l.pages.pageOf(s) / 2 * 2; val to = l.pages.pageOf(s, true) / 2 * 2; l.goal = from
        if (to > from) { delay((l.pages.share(s, from + 1) * s.seconds * 1000 / set.pace).toLong()); l.goal = to }
    }
    val rise = remember { Animatable(.9f) }; LaunchedEffect(Unit) { rise.animateTo(1f, spring(.75f, 160f)) }
    // ---- a finger on a word, or on the buttons beside play: read on from there ----
    val feel = androidx.compose.ui.platform.LocalHapticFeedback.current; val scope = rememberCoroutineScope(); var mark by remember { mutableStateOf<Offset?>(null) }; val glow = remember { Animatable(0f) }; var aim by remember { mutableStateOf<Int?>(null) }; LaunchedEffect(now) { if (now != null) aim = null }
    fun touch(q: Offset, wide: Float, spread: Spread) {
        val l = leaves ?: return; if (l.move != null) return; val p = l.pages; val (side, u, v) = spread.find(if (book.rtl) wide - q.x else q.x, q.y) ?: return; val page = l.at + if (side > 0) 1 else 0; if (page !in 0 until p.count) return
        mark = q; feel.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        scope.launch { launch { glow.snapTo(1f); glow.animateTo(0f, tween(900)) }
            val w = withContext(Dispatchers.Default) { p.learn(page); val x = (if (book.rtl) 1 - u else u) * p.style.width; val y = v * p.style.height; val r = p.style.textPx; listOf(0f to 0f, 0f to -r, 0f to r, -r * 1.5f to 0f, r * 1.5f to 0f, 0f to -2 * r, 0f to 2 * r).firstNotNullOfOrNull { (a, b) -> p.wordAt(page, x + a, y + b) } }
            if (w == null) model.message = "Tap a word to read from there." else { aim = page; if (w.from >= 0) n.start(book, w.from, null, app.bookworm.voice.Aim.Word) else n.start(book, p.positionOf(w.page), w.spot.coerceAtLeast(0), app.bookworm.voice.Aim.Word) } }
    }
    fun turnTo(by: Int) { val l = leaves ?: return; val p = l.pages; val here = aim ?: n.now?.let { p.pageOf(it) } ?: l.goal; val to = (here + by).coerceIn(0, p.count - 1); if (to == here && by > 0) return; aim = to; l.goal = to / 2 * 2; n.start(book, p.positionOf(to), null, app.bookworm.voice.Aim.Page) }
    // where the voice is in the book: the sentence softly, the line of it that is being said brightly
    val open0 = leaves?.at; val said by produceState<List<Pair<Int, RectF>>>(emptyList(), now, leaves, open0, set.lit) { val l = leaves; value = if (l == null || now == null || !set.lit) emptyList() else withContext(Dispatchers.Default) { app.bookworm.reader.lines(l.pages, now) } }
    val line by remember(now) { derivedStateOf { app.bookworm.reader.lineAt(said, if (now == null) 0f else heard.at / now.seconds.coerceAtLeast(.1f)) } }
    val scene: @Composable (Modifier) -> Unit = { m ->
        val spread = remember { Spread() }; val blur = remember { BlurMaskFilter(with(dens) { 22.dp.toPx() }, BlurMaskFilter.Blur.NORMAL) }
        Canvas(m.graphicsLayer { scaleX = rise.value; scaleY = rise.value; alpha = ((rise.value - .9f) * 14).coerceIn(0f, 1f) }.pointerInput(book.id) { detectTapGestures { touch(it, size.width.toFloat(), spread) } }.semantics { contentDescription = "${book.title}, open. Tap a word to read from there" }) {
            val l = leaves; val mv = l?.move; val q = if (mv != null) l.way.value else null; val lo = mv?.let { minOf(it.first, it.second) } ?: l?.at ?: 0; val hi = mv?.let { maxOf(it.first, it.second) } ?: l?.at ?: 0; val all = l?.pages?.count ?: 1
            scale(if (book.rtl) -1f else 1f, 1f, center) { spread.draw(drawContext.canvas.nativeCanvas, RectF(0f, 0f, size.width, size.height), shape, (book.thicknessMm / book.widthMm.toFloat()).coerceIn(.05f, .20f), (l?.at ?: 0) / all.coerceAtLeast(1).toFloat(), l?.get(lo), l?.get(hi + 1), q, l?.get(lo + 1), l?.get(hi), cloth, tone.toArgb(), if (night) .93f else 1f, if (night) android.graphics.Color.BLACK else 0xFF3A3F4A.toInt(), blur)
                if (l != null && mv == null) said.forEachIndexed { i, (page, r) -> if (page == l.at || page == l.at + 1) { val s = l.pages.style; val a = r.left / s.width; val b = r.right / s.width; spread.light(drawContext.canvas.nativeCanvas, if (page > l.at) 1 else -1, RectF(if (book.rtl) 1 - b else a, r.top / s.height, if (book.rtl) 1 - a else b, r.bottom / s.height), look.bar1.copy(alpha = if (i == line) .44f else .15f).toArgb()) } } }
            mark?.let { if (glow.value > 0f) { val r = 26.dp.toPx() * (1.25f - glow.value * .45f); drawCircle(Brush.radialGradient(0f to look.bar1.copy(alpha = .55f * glow.value), 1f to Color.Transparent, center = it, radius = r), r, it) } }
        }
    }

    // ---- what it says ----
    val words: @Composable (Modifier) -> Unit = { m ->
        Box(m, Alignment.Center) {
            if (n.waiting || now == null && n.playing) Words(n.waits, 20.sp, weight = FontWeight.SemiBold, color = look.soft)
            else if (now == null) Words(if (n.need != null) "" else "Press play, or tap a word in the book", 20.sp, weight = FontWeight.SemiBold, color = look.soft)
            else if (set.captions.on) Subtitle(heard, set.captions, n.lang, Modifier.fillMaxSize(), if (lying) .72f else if (wide) 1.42f else 1f, set.hand)
        }
    }

    // ---- everything to press ----
    val names: @Composable (Modifier) -> Unit = { m ->
        Row(m, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Cover(book, if (lying) 30.dp else if (wide) 46.dp else 38.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Heading(book.title, if (wide) 20.sp else 18.sp, lines = if (lying) 1 else 2, color = look.text); if (!lying) Words(listOfNotNull(book.author.ifEmpty { null }, n.voice?.takeIf { it.id != app.bookworm.voice.DEVICE }?.name?.let { "read by $it" }).joinToString(", "), 15.sp, color = look.soft, lines = 1) }
        }
    }
    val tile: @Composable (String, String, String, String, Modifier) -> Unit = { name, value, icon, part, m ->
        val j = rememberJelly()
        Row(m.heightIn(min = if (lying) 48.dp else 60.dp).jelly(j, .05f).background(look.panel, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).tap(name) { open = part }.semantics { stateDescription = value }.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(icon, Modifier.jiggle(j), size = 22.dp, width = 2f); Column(Modifier.weight(1f, !lying)) { if (!lying) Words(name, 14.sp, color = look.soft, lines = 1); Words(value, 15.sp, weight = FontWeight.Bold, lines = 1) }; if (wide) Icon(Icons.ahead, size = 15.dp, width = 2.2f)
        }
    }
    val tiles: @Composable (Modifier) -> Unit = { m ->
        val late by produceState(0, n.sleep) { while (true) { value++; delay(20_000) } }; late
        val voice = @Composable { q: Modifier -> tile("Voice", n.voice?.name ?: "Choose one", Icons.person, "Voice", q) }; val speed = @Composable { q: Modifier -> tile("Speed", "${String.format(java.util.Locale.US, "%.2f", set.pace).trimEnd('0').trimEnd('.')}×", Icons.speed, "Speed", q) }
        val sleep = @Composable { q: Modifier -> tile("Sleep timer", n.sleep?.let { if (it < 0) "End of chapter" else "${((it - android.os.SystemClock.elapsedRealtime()) / 60_000f).roundToInt().coerceAtLeast(1)} minutes" } ?: "Off", Icons.clock, "Timer", q) }; val music = @Composable { q: Modifier -> tile("Background sound", tuneName(model, book), Icons.music, "Music", q) }
        if (lying) for (t in listOf(voice, speed, sleep, music)) t(m.widthIn(max = 190.dp))
        else Column(m, Arrangement.spacedBy(8.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { voice(Modifier.weight(1f)); speed(Modifier.weight(1f)) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { sleep(Modifier.weight(1f)); music(Modifier.weight(1f)) } }
    }
    val rest: @Composable () -> Unit = {
        val l = leaves; val marks = model.memory.marks[book.id].orEmpty(); val here = l?.let { it.pages.positionOf(it.at) to if (it.at + 2 < it.pages.count) it.pages.positionOf(it.at + 2) else Int.MAX_VALUE }; val on = here?.let { (a, b) -> marks.firstOrNull { it in a until b } }
            if (book.comic) Flat("Who speaks", icon = Icons.person) { open = "Who speaks" }; Flat("Subtitles", icon = Icons.captions) { open = "Subtitles" }; Flat("Sounds", icon = Icons.bell) { open = "Sounds" }; Flat("Skip", icon = Icons.skip) { open = "Skip" }
            Flat(if (on != null) "Marked" else "Bookmark", icon = Icons.mark, main = on != null) { model.mark(book, on ?: now?.let { if (it.page >= 0) it.page else it.from } ?: here?.first ?: 0) }
    }
    val more: @Composable (Modifier) -> Unit = { m -> Row(m.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (lying) tiles(Modifier); rest() } }
    val along: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            val l = leaves; val p = l?.pages; val at = if (p == null) 0 else (aim ?: now?.let { p.pageOf(it) }?.takeIf { it / 2 * 2 == l.goal } ?: l.goal).coerceIn(0, p.count - 1)
            PageSlider(at, p?.count ?: 1, book.rtl) { i -> if (p != null) { l.goal = i / 2 * 2; aim = i; n.start(book, p.positionOf(i), null, app.bookworm.voice.Aim.Page) } }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Words(if (p == null) "" else "Page ${at + 1} of ${p.count}", 14.sp, weight = FontWeight.Medium, color = look.soft)
                if (p != null) { val seconds = if (book.format == Format.PDF || book.format == Format.CBZ) (p.count - at) * 95f else (p.positionOf(p.count - 1) - p.positionOf(at.coerceAtMost(p.count - 1))) / rate(n.lang); Words(left(seconds / set.pace), 14.sp, weight = FontWeight.Medium, color = look.soft) }
            }
        }
    }
    val player: @Composable (Modifier) -> Unit = { m ->
        Row(m, if (wide || lying) Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally) else Arrangement.SpaceBetween, Alignment.CenterVertically) {
            // a book that opens from the right goes on to the left
            val on = if (book.rtl) -1 else 1; val q = if (lying) 48.dp else 54.dp
            RoundButton(Icons.rewind, "Back a sentence", size = q) { n.skip(-1) }
            RoundButton(Icons.last, if (book.rtl) "Next page" else "Previous page", size = q) { turnTo(-on) }
            BigPlay(n.playing, if (lying) 60.dp else 80.dp) { n.toggle() }
            RoundButton(Icons.following, if (book.rtl) "Previous page" else "Next page", size = q) { turnTo(on) }
            RoundButton(Icons.skip, "On a sentence", size = q) { n.skip(1) }
        }
    }

    Box(Modifier.fillMaxSize().solid().then(if (set.awake) Modifier.keepScreenOn() else Modifier)) {
        val bar = top + 64.dp; val aside = wide && W > H || lying
        Box(Modifier.fillMaxSize().backdrop(room).background(look.wall))
        CompositionLocalProvider(LocalBackdrop provides room) {
            val page: @Composable (Modifier) -> Unit = { m -> scene(m) }
            if (aside) Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = if (lying) top + 52.dp else bar, bottom = bottom + if (lying) 8.dp else 22.dp), Arrangement.spacedBy(if (lying) 18.dp else 34.dp)) {
                page(Modifier.weight(if (lying) .8f else 1.12f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(if (lying) 4.dp else 12.dp)) { words(Modifier.weight(1f).fillMaxWidth()); if (!lying) names(Modifier.fillMaxWidth()); along(Modifier.fillMaxWidth()); player(Modifier.fillMaxWidth()); if (!lying) tiles(Modifier.fillMaxWidth()); more(Modifier.fillMaxWidth()) }
            }
            else Column(Modifier.fillMaxSize().padding(start = if (wide) 40.dp else 18.dp, end = if (wide) 40.dp else 18.dp, top = bar, bottom = bottom + 12.dp), Arrangement.spacedBy(if (wide) 14.dp else 9.dp), Alignment.CenterHorizontally) {
                words(Modifier.weight(if (wide) .5f else .52f).fillMaxWidth()); page(Modifier.weight(1f).fillMaxWidth())
                names(Modifier.fillMaxWidth()); along(Modifier.fillMaxWidth()); player(Modifier.fillMaxWidth()); tiles(Modifier.fillMaxWidth()); more(Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = if (wide) 24.dp else 14.dp, end = if (wide) 24.dp else 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                RoundButton(Icons.back, "Put the narrator’s screen away", onClick = onDown)
                val l = leaves; val name = l?.pages?.nameOf(now?.let { l.pages.pageOf(it) } ?: l.at).orEmpty()
                Words(if (n.waiting) "Getting ready" else if (name.isNotEmpty()) name else if (n.playing) "Reading aloud" else "Paused", 16.sp, Modifier.weight(1f), weight = FontWeight.Bold, lines = 1, align = TextAlign.Center)
                RoundButton(Icons.read, "Show the pages", onClick = onPages); SunMoon(model)
            }
            // ---- one set of choices at a time ----
            var last by remember { mutableStateOf(open) }; if (open != null) last = open
            AnimatedVisibility(open != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                val low = !wide && !lying
                Box(Modifier.fillMaxSize().background(look.scrim).tap("Close") { open = null }.padding(if (low) PaddingValues(top = top + 12.dp) else PaddingValues(start = 12.dp, end = 12.dp, top = top + 12.dp, bottom = bottom + 12.dp)), if (low) Alignment.BottomCenter else Alignment.Center) {
                    Column(Modifier.animateEnterExit(slideInVertically(spring(.9f, 420f)) { it / 5 }, slideOutVertically { it / 8 }).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = (H - top - bottom) * if (lying) .94f else .78f).sheet(28.dp, look.panel, blur = 9.dp, depth = 46.dp).solid().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp + if (low) bottom else 0.dp), Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading(when (last) { "Timer" -> "Sleep timer"; "Music" -> "Background sound"; "Sounds" -> "Sounds of the story"; "Skip" -> "What it leaves out"; else -> last.orEmpty() }, 22.sp, Modifier.weight(1f), color = look.text); RoundButton(Icons.close, "Close", tone = look.chip) { open = null } }
                        ListenPart(model, book, last.orEmpty())
                    }
                }
            }
            NeedCard(model, H - top - bottom) { n.stop() }
        }
    }
}

/** The one button that matters most. */
@Composable
internal fun BigPlay(playing: Boolean, size: Dp, onClick: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly(); val shade = remember { Shade() }
    Box(Modifier.size(size).jelly(j, .16f).drawBehind {
        val r = this.size.minDimension / 2; shade.cast(this, this.size, r, look.shadow.copy(alpha = .5f), 6.dp, 16.dp, (-4).dp); drawCircle(look.button, r)
    }.tap(if (playing) "Pause" else "Read on", onClick), Alignment.Center) { AnimatedContent(playing, transitionSpec = { fadeIn(tween(130)) + scaleIn(tween(160), .7f) togetherWith fadeOut(tween(90)) }, label = "play") { p -> Icon(if (p) Icons.pause else Icons.play, color = Color.White, size = size * .42f, fill = !p, width = if (p) 3.4f else 1.8f) } }
}
