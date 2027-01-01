package app.bookworm.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.bookworm.AppModel
import app.bookworm.data.Book
import app.bookworm.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

private val TEXT = intArrayOf(18, 20, 23, 27)
/** How large the letters in books are. */
internal fun size(set: app.bookworm.data.Settings): Float = (if (set.points > 0) set.points else TEXT[set.textSize]).toFloat()

/** The pages near the open one, drawn ahead of time. */
private class Shown(val pages: Pages) {
    val ready = mutableStateMapOf<Int, ImageBitmap>()
    operator fun get(i: Int) = ready[i]
}

/** Whether two pages fit side by side. */
internal fun both(width: Dp, height: Dp) = width > height && width >= 560.dp || minOf(width, height) >= 600.dp

/** How the pages of a book are set on a screen of this size. */
@Composable
fun pageStyle(model: AppModel, book: Book, width: Dp, height: Dp, top: Dp, bottom: Dp): PageStyle {
    val dens = LocalDensity.current; val set = model.memory.settings; val two = both(width, height) && !set.single
    val W = with(dens) { width.roundToPx() }; val H = with(dens) { height.roundToPx() }
    return PageStyle(if (two) W / 2 else W, H, dens.density, with(dens) { size(set).toInt().sp.toPx() }, set.darkPages, two, with(dens) { top.roundToPx() }, with(dens) { bottom.roundToPx() }, book.rtl, set.hand, Papers.tone(set), (if (set.darkPages) set.inkDark else set.ink) ?: 0, set.strong, set.lead, set.margin, set.trim && (book.format == app.bookworm.data.Format.PDF || book.comic), set.type)
}

@Composable
fun Reader(model: AppModel, book: Book, width: Dp, height: Dp, top: Dp, bottom: Dp, backdrop: Backdrop, onCovering: (Boolean) -> Unit) {
    val dens = LocalDensity.current; val context = LocalContext.current; val scope = rememberCoroutineScope(); val set = model.memory.settings
    // two pages on tablets and on anything held sideways, one on an upright phone
    val both = both(width, height); val two = both && !set.single
    // everything is worked out for a book that opens from the left; one that opens from the right is handled as in a mirror
    val rtl = book.rtl
    val W = with(dens) { width.roundToPx() }; val H = with(dens) { height.roundToPx() }; val pw = if (two) W / 2 else W
    val style = pageStyle(model, book, width, height, top, bottom)
    val tone = Color(style.paper)

    var shown by remember { mutableStateOf<Shown?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var at by remember { mutableIntStateOf(0) }                       // the first page on show
    var place by remember { mutableIntStateOf(model.memory.position[book.id] ?: 0) }
    var turn by remember { mutableStateOf<Turn?>(null) }; var frame by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(false) }; var peek by remember { mutableLongStateOf(0L) }; LaunchedEffect(peek) { if (peek > 0) { delay(6000); peek = 0 } } // the small player, shown for a moment over a comic
    val sound = remember { PaperSound() }
    val open = remember { Animatable(0f) }
    var pick by remember { mutableStateOf<Pick?>(null) }; var picking by remember { mutableStateOf(false) }; var asked by remember { mutableStateOf<String?>(null) }; val feel = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun drop() { pick = null; asked = null; picking = false }
    // printed pages can be brought nearer; a page keeps its size when the next one comes
    val glass = remember(book.id) { Loupe() }; var asking by remember { mutableStateOf(false) }; var part by remember { mutableStateOf("") }; LaunchedEffect(controls) { if (!controls) { delay(200); part = "" } }
    fun drawn() = shown?.pages is DrawnPages
    // a comic can be read panel by panel, or as one long strip
    val comic = book.comic; val guided = comic && set.comic == 1; val long = comic && set.comic == 2; var cells by remember { mutableStateOf<List<Pair<Int, Rect>>>(emptyList()) }; var cell by remember { mutableIntStateOf(0) }; var backwards by remember { mutableStateOf(false) }
    LaunchedEffect(W, H) { glass.size = Size(W.toFloat(), H.toFloat()); glass.reset() }
    val lights = model.memory.highlights[book.id].orEmpty(); val lit by rememberUpdatedState(lights)
    // the voice: what it is saying, where that stands, and whether the reader has turned away from it
    val tell = model.narrator; val telling = tell.book?.id == book.id; val said = tell.now.takeIf { telling }; var strayed by remember { mutableStateOf(false) }; var spoken by remember { mutableStateOf<List<Pair<Int, android.graphics.RectF>>>(emptyList()) }; val heard = rememberHeard(tell, set.captions.words); val lineNow by remember(said) { derivedStateOf { lineAt(spoken, if (said == null) 0f else heard.at / said.seconds.coerceAtLeast(.1f)) } }
    fun alone() = model.narrator.let { it.playing && it.book?.id == book.id }
    /** The narrator has this book, reading or paused: then a tap shows what there is to press, and only a swipe turns the page. */
    fun aloud() = model.narrator.let { it.book?.id == book.id && it.need == null }
    /** While a comic is read aloud nothing lies over its pages: a tap brings the small player for a moment, and that opens the rest. */
    fun touchedAloud() { if (controls) controls = false else if (comic && alone() && !tell.waiting) peek = if (peek > 0) 0 else android.os.SystemClock.elapsedRealtime() else controls = true }
    val view = androidx.compose.ui.platform.LocalView.current; DisposableEffect(set.awake) { view.keepScreenOn = set.awake; onDispose { view.keepScreenOn = false } }
    // the rims of the screen belong to Android's own swipe for "back"
    val edges = remember(view, width, height) { rims(view) }
    var touched by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }

    LaunchedEffect(set.sound) { sound.on = set.sound }
    LaunchedEffect(Unit) { launch(Dispatchers.Default) { sound.prepare() } }
    DisposableEffect(Unit) { onDispose { sound.release() } }

    LaunchedEffect(style, rtl, comic) {
        turn = null; failed = null; drop(); val began = android.os.SystemClock.elapsedRealtime()
        val p = try { withContext(Dispatchers.Default) { Pages.make(context.applicationContext, book, style) } } catch (e: CancellationException) { throw e } catch (e: Exception) { app.bookworm.data.Journal.trouble("Opening «${book.title}» (${book.format})", e); failed = "This book's file could not be read. It may have been damaged or removed."; return@LaunchedEffect }
        val s = Shown(p); at = p.pageAt(place).let { if (two) it / 2 * 2 else it }
        p.highlights = lit; s.ready[at] = withContext(Dispatchers.Default) { p.draw(at).asImageBitmap() }
        shown = s; app.bookworm.data.Learn.speed("book.open", android.os.SystemClock.elapsedRealtime() - began, "kind" to book.format.name, "pages" to p.count)
        // keep the neighbours ready, nearest first, and let go of the rest
        try {
            snapshotFlow { at }.collectLatestPages { a ->
                val want = listOf(0, 1, 2, 3, -1, -2, -3, 4).map { a + it }.filter { it in 0 until p.count + if (two) 1 else 0 }.let { if (two) it else it.filter { i -> i in a - 2..a + 2 } }
                s.ready.keys.filter { it !in want }.forEach { s.ready.remove(it) }
                for (i in want) if (i !in s.ready) s.ready[i] = withContext(Dispatchers.Default) { p.draw(i).asImageBitmap() }
                withContext(Dispatchers.Default) { p.learn(a); if (two) p.learn(a + 1) }
            }
        } finally { withContext(NonCancellable + Dispatchers.Default) { p.close() } }
    }

    // a new highlight is painted onto the pages that are already drawn
    LaunchedEffect(lights, shown) { val s = shown ?: return@LaunchedEffect; if (s.pages.highlights != lights) { s.pages.highlights = lights; for (i in s.ready.keys.sortedBy { abs(it - at) }) { val b = withContext(Dispatchers.Default) { s.pages.draw(i).asImageBitmap() }; if (i in s.ready) s.ready[i] = b } } }

    fun last(p: Int) = shown?.pages?.let { (p + (if (two) 1 else 0)).coerceAtMost(it.count - 1) } ?: 0
    fun settle(p: Int, turned: Boolean) {
        val pages = shown?.pages ?: return
        val read = if (turned && p > at) p - at else 0
        if (p != at) { drop(); backwards = p < at; if (guided) cells = emptyList() else glass.top(rtl) }; at = p; place = pages.positionOf(p)
        model.turnedTo(book, place, (last(p) + 1f) / pages.count, read)
    }
    val stepBy = if (two) 2 else 1
    fun can(forward: Boolean) = shown?.pages?.let { if (forward) at + stepBy < it.count else at > 0 } ?: false
    fun finishNow() { turn?.let { t -> turn = null; if (t.lands) settle(t.to, true); sound.hush() } }
    fun start(forward: Boolean, y: Float): Turn? { finishNow(); if (!can(forward)) return null; return Turn(forward, pw.toFloat(), H.toFloat(), y, at, if (forward) at + stepBy else at - stepBy).also { turn = it } }
    fun flip(forward: Boolean, y: Float = H * .8f) { touched = android.os.SystemClock.elapsedRealtime(); start(forward, y)?.speed = Offset(0f, if (y > H / 2) -H * .9f else H * .9f) }

    /** On to the next panel, and from the last one to the next page. */
    fun step(forward: Boolean, y: Float = H * .8f) { touched = android.os.SystemClock.elapsedRealtime(); val to = cell + if (forward) 1 else -1; if (guided && to in cells.indices) { cell = to; if (alone()) strayed = true } else if (can(forward)) { if (guided) { cells = emptyList(); glass.reset() }; flip(forward, y) } }
    LaunchedEffect(shown, at, guided, rtl) {
        val p = shown?.pages as? ComicPages; if (!guided || p == null) { if (cells.isNotEmpty()) { cells = emptyList(); glass.to(1f, Offset.Zero) }; return@LaunchedEffect }
        val l = withContext(Dispatchers.Default) { (at..last(at)).flatMap { i -> val dx = if (two && (i > at) != rtl) (W - pw).toFloat() else 0f; p.panels(i).map { i to Rect(it.left + dx, it.top, it.right + dx, it.bottom) } } }; cell = if (backwards) (l.size - 1).coerceAtLeast(0) else 0; cells = l
    }
    LaunchedEffect(cells, cell, open.value >= 1f) { if (open.value >= 1f && turn == null) cells.getOrNull(cell)?.let { glass.frame(it.second) } }

    fun goTo(p: Int) { val to = if (two) p / 2 * 2 else p; if (to == at) return; if (model.stage) { finishNow(); settle(to, to == at + stepBy) } else if (to == at + stepBy) flip(true) else if (to == at - stepBy) flip(false) else { finishNow(); settle(to, false) } }

    // a comic does not stay behind for long: when nobody has touched it for a while it goes back to the voice
    LaunchedEffect(strayed, touched, tell.playing) { if (strayed && comic && telling && tell.playing) { delay(12_000); strayed = false } }
    // the book follows the voice, turning the page as the voice comes to the end of it
    LaunchedEffect(said, shown, tell.playing, strayed) {
        val s = said; val p = shown?.pages; if (s == null || p == null) { spoken = emptyList(); return@LaunchedEffect }
        val from = p.pageOf(s); val to = p.pageOf(s, true); spoken = withContext(Dispatchers.Default) { lines(p, s) }
        if (strayed) { if (from in at..last(at)) strayed = false; return@LaunchedEffect }
        if (!set.follow || !tell.playing || open.value < 1f || turn?.held == true) return@LaunchedEffect
        if (from !in at..last(at)) goTo(from); val foot = last(if (two) from / 2 * 2 else from)
        if (to > foot) { delay((p.share(s, foot) * s.seconds * 1000 / set.pace).toLong()); if (turn == null) { if (model.stage) goTo(foot + 1) else flip(true) } }
    }

    // brought nearer, the pages are drawn once more, as sharp as the screen can show them; and the line being read stays in view
    var sharp by remember { mutableStateOf<List<Sharp>>(emptyList()) }
    LaunchedEffect(shown, at, lights, turn == null) {
        sharp = emptyList(); val p = shown?.pages ?: return@LaunchedEffect; if (turn != null) return@LaunchedEffect
        snapshotFlow { Triple(glass.zoom, glass.pan, glass.held) }.collectLatest { (z, pan, held) -> if (z < 1.04f) { sharp = emptyList(); return@collectLatest }; if (held) return@collectLatest; delay(140)
            val view = android.graphics.RectF(-pan.x / z, -pan.y / z, (W - pan.x) / z, (H - pan.y) / z); if (rtl) { val l = view.left; view.left = W - view.right; view.right = W - l }
            sharp = withContext(Dispatchers.Default) { (at..last(at)).mapNotNull { i -> val x = if (two && i > at) (W - pw).toFloat() else 0f; val q = android.graphics.RectF(view).apply { offset(-x, 0f) }; if (!q.intersect(0f, 0f, pw.toFloat(), H.toFloat())) null else Sharp(i, Rect(q.left, q.top, q.right, q.bottom), p.draw(i, q, z).asImageBitmap()) } }
        }
    }
    LaunchedEffect(lineNow, spoken, cells) { if (guided && !strayed) { spoken.getOrNull(lineNow)?.let { (page, r) -> val dx = if (two && (page > at) != rtl) (W - pw).toFloat() else 0f; val c = Offset(r.centerX() + dx, r.centerY()); cells.indexOfFirst { it.first == page && it.second.contains(c) }.takeIf { it >= 0 }?.let { cell = it } }; return@LaunchedEffect }; if (glass.zoom > 1.04f && !strayed) spoken.getOrNull(lineNow)?.let { (page, r) -> if (page in at..last(at)) { val dx = if (two && (page > at) != rtl) (W - pw).toFloat() else 0f; glass.show(Rect(r.left + dx, r.top, r.right + dx, r.bottom)) } } }

    // the paper moves
    LaunchedEffect(turn) {
        val t = turn ?: return@LaunchedEffect; var before = withFrameNanos { it }
        while (isActive && turn === t) {
          if (t.resting) { sound.hush(); val g = t.goal; snapshotFlow { t.held && t.goal == g }.first { !it }; before = withFrameNanos { it } }
          withFrameNanos { now ->
            val dt = ((now - before) / 1e9f).coerceIn(.001f, .05f); before = now; val was = t.at
            val rest = t.step(dt); sound.move((t.at - was).getDistance() / dt / dens.density); frame = now
            if (rest && turn === t) { val lands = t.lands; turn = null; if (lands) settle(t.to, true); sound.land(if (lands) .9f else .45f) }
          }
        }
    }

    // it comes from where it was touched, and goes back to its place among the books being read
    var home by remember { mutableStateOf(false) }; var back by remember { mutableStateOf<Rect?>(null) }
    // open like a hard cover, then the first time the book is on show is a visit worth keeping
    // it comes to the reader at once, whatever its pages are doing; the cover opens as soon as there is a page to see
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (open.value >= 1f) return@LaunchedEffect; onCovering(false); open.animateTo(.40f, tween(640, easing = FastOutSlowInEasing))
        if (shown == null) { val note = launch { delay(500); slow = true }; snapshotFlow { shown }.first { it != null }; note.cancel(); slow = false }
        open.animateTo(1f, tween(880, easing = FastOutSlowInEasing)); onCovering(true); model.away = true; settle(at, false); model.began(book)
    }
    fun close() { if (open.isRunning && open.targetValue == 0f) return; finishNow(); controls = false; onCovering(false); back = model.standing[book.id]?.invoke()?.takeIf { it.width > 20 && it.height > 20 }; home = back != null; if (home) model.away = true; scope.launch { open.animateTo(0f, tween(1100, easing = FastOutSlowInEasing)); model.closeBook() } }
    BackHandler { if (asking) asking = false else if (pick != null) drop() else if (controls && part.isNotEmpty()) part = "" else if (controls) controls = false else close() }

    // the volume buttons turn the pages, unless somebody is reading aloud
    val leaf = rememberUpdatedState { on: Boolean -> if (!set.keys || alone() || model.stage || open.value < 1f || pick != null) false else { step(on); true } }; DisposableEffect(Unit) { val f = { on: Boolean -> leaf.value(on) }; model.leaf = f; onDispose { if (model.leaf === f) model.leaf = null } }

    // time only counts while the app is in front and pages are being turned
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(10_000); if (shown != null && !alone() && android.os.SystemClock.elapsedRealtime() - touched < 300_000) model.readFor(book, 10) } } }

    val k = open.value
    // first half: the closed book comes to the reader; second half: the cover swings open
    val fly = (k / .40f).coerceIn(0f, 1f); val swing = ((k - .40f) / .60f).coerceIn(0f, 1f)
    val from = back.takeIf { home } ?: model.cameFrom ?: Rect(Offset(W * .5f - 60f, H * .5f - 90f), Size(120f, 180f))
    // while there are bars above and below, the page stands between them, and beside a sheet that is open
    val apart by androidx.compose.animation.core.animateFloatAsState(if (controls && failed == null && !comic) 1f else 0f, androidx.compose.animation.core.spring(1f, 420f), label = "apart"); val aside by androidx.compose.animation.core.animateFloatAsState(if (both && controls && part.isNotEmpty() && !comic) 1f else 0f, androidx.compose.animation.core.spring(1f, 420f), label = "aside"); val room = LocalLook.current.at(if (set.darkPages || comic) 1f else 0f); val wall = room.wall
    Box(Modifier.fillMaxSize().drawBehind { drawRect(tone, alpha = swing); if (apart > 0f) drawRect(wall, alpha = minOf(1f, apart * 3)) }) {
        if (controls && !comic) Box(Modifier.fillMaxSize().tap("Put the buttons away") { controls = false })
        val card = with(dens) { val t = (top + 68.dp).toPx(); val b = (bottom + if (both) 66.dp else 88.dp).toPx(); val side = (if (both) 24.dp else 12.dp).toPx(); Rect(side, t, W - side - aside * 368.dp.toPx(), H - b) }; val small = minOf(card.width / W, card.height / H)
        Box(Modifier.fillMaxSize().graphicsLayer { if (apart > 0f) { val z = 1 + (small - 1) * apart; scaleX = z; scaleY = z; translationX = (card.center.x - W / 2f) * apart; translationY = (card.center.y - H / 2f) * apart; shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp * apart); clip = true; shadowElevation = 10.dp.toPx() * apart; ambientShadowColor = room.shadow; spotShadowColor = room.shadow } }.backdrop(backdrop).semantics {
            val p = shown?.pages
            if (p != null) { contentDescription = "Page ${at + 1} of ${p.count}. " + (at..last(at)).joinToString(" ") { p.textOf(it) }
                customActions = listOf(CustomAccessibilityAction("Next page") { step(true); true }, CustomAccessibilityAction("Previous page") { step(false); true }, CustomAccessibilityAction("Reading controls") { controls = true; true }) }
        }.pointerInput(two, W, H, rtl, edges, guided) {
            val slop = viewConfiguration.touchSlop
            fun seen(p: Offset) = glass.under(p).let { if (rtl) Offset(W - it.x, it.y) else it }
            awaitEachGesture {
                val down = awaitFirstDown(); touched = android.os.SystemClock.elapsedRealtime()
                if (open.value < 1f || shown == null) return@awaitEachGesture
                if (pick != null) { drop(); down.consume(); return@awaitEachGesture }
                val v = VelocityTracker(); v.addPointerInputChange(down); var t: Turn? = null; var moved = false; var taken = false; val rim = down.position.x < edges.first || down.position.x > size.width - edges.second; val began = seen(down.position); var end = began; val spine = W - pw
                val here = (if (two && began.x >= spine) at + 1 else at) to (if (two && began.x >= spine) spine.toFloat() else 0f); fun local(x: Float) = (x - here.second).let { if (rtl) pw - it else it }
                val pages = shown!!.pages; var brink = false; var last0 = down.position; var word: Pick? = null; var waiting = turn == null
                while (true) {
                    val e = if (waiting && !moved) withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitPointerEvent() } else awaitPointerEvent()
                    if (e == null) {  // held still: take the word under the finger
                        waiting = false; word = pages.wordAt(here.first, local(began.x), began.y)
                        if (word != null) { controls = false; pick = word; picking = true; feel.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) }
                        else if (pages !is TextPages) model.message = "There are no words to pick here."
                        continue
                    }
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed && c.isConsumed) taken = true // Android wants this finger for a gesture of its own
                    // two fingers bring the page nearer, or make the letters larger
                    if (word == null && t == null && e.changes.count { it.pressed } > 1) {
                        controls = false; moved = true; val big = pages is DrawnPages; var grown = 1f; glass.held = true
                        while (true) { val two2 = awaitPointerEvent(); val on = two2.changes.filter { it.pressed }; two2.changes.forEach { it.consume() }; if (on.size < 2) { if (on.isEmpty()) break; continue }
                            val a = on[0]; val b = on[1]; val was = (a.previousPosition - b.previousPosition).getDistance().coerceAtLeast(1f); val now = (a.position - b.position).getDistance(); val mid = (a.position + b.position) / 2f; val before = (a.previousPosition + b.previousPosition) / 2f
                            grown *= now / was; if (big) glass.pinch(now / was, mid, mid - before) else glass.hint = (grown * model.memory.settings.let { q -> if (q.points > 0) q.points else TEXT[q.textSize] }).roundToInt().coerceIn(12, 48) }
                        glass.held = false; if (!big) { val n = glass.hint; glass.hint = 0; if (n > 0) model.settings { it.copy(points = n) } } else glass.rest()
                        return@awaitEachGesture
                    }
                    val spot = seen(c.position)
                    word?.let { w -> pick = if ((spot - began).getDistance() > slop) pages.stretch(w, local(spot.x), spot.y) else w; c.consume() }
                    if (word != null) { if (!c.pressed) break; continue }
                    v.addPointerInputChange(c); last0 = c.position; end = spot; val d = spot - began
                    if (guided && cells.size > 1) { if ((c.position - down.position).getDistance() > slop) { moved = true; controls = false }; c.consume(); if (!c.pressed) break; continue }
                    if (glass.zoom > 1.04f) {  // nearer than the screen is wide: a finger moves the page about
                        if (!moved && (c.position - down.position).getDistance() > slop) { moved = true; brink = glass.brink(c.position.x - down.position.x); glass.held = true; controls = false; strayed = strayed || alone() }
                        if (moved) { glass.move(c.position - c.previousPosition); c.consume() }; if (!c.pressed) break; continue
                    }
                    if (!moved && d.getDistance() > slop) { moved = true; if (!rim && abs(d.x) > slop * .4f) { controls = false; t = start(d.x < 0, began.y)?.also { it.held = true; if (alone()) strayed = true } } }
                    t?.let { x ->
                        // the paper stays under the finger; one page has no left side, so there a pull back counts double
                        x.goal = when {
                            x.forward -> if (began.x - spine > pw * .6f) Offset(spot.x - spine, spot.y) else Offset(pw + d.x * 1.5f, x.home.y + d.y)
                            two && began.x < pw * .4f -> Offset(spot.x - spine, spot.y)
                            else -> Offset(-pw + d.x * 1.8f, x.home.y + d.y * .5f)
                        }
                        c.consume()
                    }
                    if (!c.pressed) break
                }
                if (word != null) { picking = false; return@awaitEachGesture }
                if (guided && cells.size > 1 && moved) { val far = last0.x - down.position.x; if (!taken && !rim && abs(far) > 36 * density && abs(far) > abs(last0.y - down.position.y)) step((far < 0) != rtl); return@awaitEachGesture }
                if (glass.zoom > 1.04f && moved) {
                    glass.held = false; val q = v.calculateVelocity(); val far = last0.x - down.position.x
                    // already at its side when the finger came down: a push on turns the page
                    if (!taken && !rim && brink && abs(far) > W * .16f && abs(far) > abs(last0.y - down.position.y)) flip((far < 0) != rtl) else scope.launch { glass.glide(Offset(q.x, q.y)) }
                    return@awaitEachGesture
                }
                val vx = v.calculateVelocity().x * if (rtl) -1 else 1; val x = t
                if (x != null) { if (turn === x) { val fling = if (x.forward) -vx else vx; x.held = false; val go = !taken && (fling > 500 * density || x.pulled > (if (two) .3f else .22f) && fling > -350 * density); x.goal = if (go == x.forward) x.over else x.home } }
                else if (taken || rim && moved) Unit else if (!moved && !waiting && turn == null) Unit else if (!moved) { pages.highlightAt(here.first, local(end.x), end.y)?.let { pick = it; picking = false; return@awaitEachGesture }; val z = (if (rtl) W - down.position.x else down.position.x) / W
                    // twice on a printed page: nearer, and back
                    if (pages is DrawnPages && (z in .28f.. .72f || glass.zoom > 1.04f)) { val again = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }; if (again != null) { while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break }; scope.launch { glass.jump(again.position) }; return@awaitEachGesture } }
                    when { controls -> controls = false; aloud() -> touchedAloud(); z > .72f -> step(true, end.y); z < .28f -> step(false, end.y); else -> controls = true } }
            }
        }) {
          Box(Modifier.fillMaxSize().graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = glass.zoom; scaleY = glass.zoom; translationX = glass.pan.x; translationY = glass.pan.y }) {
            val s = shown
            if (k >= 1f && s != null) Canvas(Modifier.fillMaxSize().graphicsLayer { if (rtl) scaleX = -1f }) {
                frame; val t = turn; val w = pw.toFloat(); val h = size.height; val spine = size.width - w
                fun put(i: Int, x: Float) = translate(x, 0f) { s[i]?.let { drawImage(it) } ?: drawRect(tone, size = Size(w, h)); if (t == null) sharp.firstOrNull { it.page == i }?.let { q -> drawImage(q.image, dstOffset = IntOffset(q.at.left.roundToInt(), q.at.top.roundToInt()), dstSize = IntSize(q.at.width.roundToInt(), q.at.height.roundToInt())) } }
                if (two) {
                    put(if (t != null && !t.forward) t.to else at, 0f); put(if (t != null && t.forward) t.to + 1 else at + 1, spine)
                    if (t != null) { val sheet = if (t.forward) at + 1 else t.to + 1; translate(spine, 0f) { Fold(w, h, t.home, t.at).draw(this, s[sheet], s[sheet + 1], tone, false) } }
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .16f), Color.Transparent), spine - 5.dp.toPx(), spine + 5.dp.toPx()), Offset(spine - 5.dp.toPx(), 0f), Size(10.dp.toPx(), h))
                } else {
                    if (t == null) put(at, 0f) else { put(if (t.forward) t.to else at, 0f); val sheet = if (t.forward) at else t.to; Fold(w, h, t.home, t.at).draw(this, s[sheet], s[sheet], tone, true) }
                }
            }
            // the sentence being read aloud, and brighter the line of it that is being said
            if (set.lit && telling && turn == null && swing >= 1f) { val c = LocalLook.current.bar1; Canvas(Modifier.fillMaxSize()) { spoken.forEachIndexed { i, (page, r) -> if (page in at..last(at)) translate(if (two && (page > at) != rtl) size.width - pw else 0f, 0f) { drawRoundRect(c.copy(alpha = if (comic) (if (i == lineNow) .40f else .13f) else (if (set.darkPages) .15f else .10f) + if (i == lineNow) .20f else 0f), Offset(r.left, r.top), Size(r.width(), r.height()), CornerRadius(6.dp.toPx())); if (comic && i == lineNow) drawRoundRect(c, Offset(r.left - 2.dp.toPx(), r.top - 1.dp.toPx()), Size(r.width() + 4.dp.toPx(), r.height() + 2.dp.toPx()), CornerRadius(7.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())) } } } }
            // only one panel is meant: the others step back
            if (guided && k >= 1f && turn == null) cells.getOrNull(cell)?.second?.takeIf { it.width < W * .96f || it.height < H * .96f }?.let { r -> Canvas(Modifier.fillMaxSize()) { val veil = Color.Black.copy(alpha = .62f); drawRect(veil, size = Size(size.width, r.top)); drawRect(veil, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom)); drawRect(veil, Offset(0f, r.top), Size(r.left, r.height)); drawRect(veil, Offset(r.right, r.top), Size(size.width - r.right, r.height)) } }
            // the chosen words, with a soft blue light over them
            pick?.let { w -> val c = LocalLook.current.bar1; Canvas(Modifier.fillMaxSize()) { translate(if (two && (w.page > at) != rtl) size.width - pw else 0f, 0f) { w.rects.forEach { r -> drawRoundRect(c.copy(alpha = if (set.darkPages) .42f else .26f), Offset(r.left, r.top), Size(r.width(), r.height()), CornerRadius(5.dp.toPx())); drawRoundRect(c.copy(alpha = .55f), Offset(r.left, r.top), Size(r.width(), r.height()), CornerRadius(5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) } } } }
            if (k < 1f) {
                // the whole book, from its place on the shelf to the page it opens on
                val to = Rect(Offset(if (rtl) 0f else (W - pw).toFloat(), 0f), Size(pw.toFloat(), H.toFloat())); val (wide, thick) = remember(book.id) { shapeOf(book) }
                val fh = minOf(H * .8f, pw * .8f / wide); val at0 = Offset(W / 2f, H / 2f); val held = Rect(at0 - Offset(fh * wide / 2, fh / 2), Size(fh * wide, fh))
                val ch = fh.roundToInt(); val cw = (fh * wide).roundToInt(); val ct = (fh * thick).roundToInt(); val front = picture("${book.look}c$cw×$ch") { cover(book, cw, ch) } ?: LocalPictures.current.like("${book.look}c")?.asImageBitmap(); val back = picture("${book.look}s$ct×$ch") { cover(book, cw, ch, ct) } ?: LocalPictures.current.like("${book.look}s")?.asImageBitmap(); val solid = remember { Solid(rtl) }; val shade = remember { Shade() }; val show = LocalLook.current
                Canvas(Modifier.fillMaxSize()) {
                    val c = drawContext.canvas.nativeCanvas; fun mix(a: Float, b: Float, q: Float) = a + (b - a) * q
                    if (swing <= 0f) {
                        // carried towards the reader; a book that stood with its cover to the room shows its other sides on the way
                        val f = fly * fly * (3 - 2 * fly); val round = kotlin.math.sin(Math.PI * f).toFloat(); val turned = model.cameTurned && !home; val turn = if (turned) mix(TURNED, 90f, f) else 90 - 30 * round; val tip = if (turned) TIPPED * (1 - f) else TIPPED * round
                        val size = mix(Solid.fit(solid, wide, thick, if (turned) TURNED else 90f, if (turned) TIPPED else 0f, from), fh, f); val spot = Offset(mix(from.center.x, at0.x, f), mix(from.center.y, at0.y, f))
                        solid.pose(size * wide, size, size * thick, turn, tip); Solid.centre(solid, spot).shadow(c, show.shadow.copy(alpha = .5f).toArgb(), 7.dp.toPx() * (1 - f), (10 + 10 * f).dp.toPx(), (24 + 12 * f).dp.toPx(), 3.dp.toPx())
                        solid.draw(c, back?.asAndroidBitmap(), front?.asAndroidBitmap(), book.color, if (show.night > 0f && f < 1f) lerp(lerp(Color.White, show.lit(Color(0xFFCFCFD3)), show.night), Color.White, f).toArgb() else android.graphics.Color.WHITE)
                    } else {
                        val g = swing * swing * (3 - 2 * swing); val r = Rect(mix(held.left, to.left, g), mix(held.top, to.top, g), mix(held.right, to.right, g), mix(held.bottom, to.bottom, g)); val lie = 1 - swing
                        translate(r.left, r.top) { shade.cast(this, r.size, 4f, show.shadow.copy(alpha = .6f * lie), 20.dp, 36.dp, (-4).dp) }
                        solid.open(c, r, swing, front?.asAndroidBitmap(), s?.get(if (two) at + 1 else at)?.asAndroidBitmap(), if (two) s?.get(at)?.asAndroidBitmap() else null, tone.toArgb(), book.color, fh * thick)
                    }
                }
            }
          }
        }
        if (long && k >= 1f) (shown?.pages as? ComicPages)?.let { p -> Box(Modifier.fillMaxSize().background(tone).backdrop(backdrop)) { Strip(p, at, width, height, if (telling && set.lit) said?.boxes.orEmpty() else emptyList(), lineNow, set.follow && !strayed, set.darkPages, { i -> finishNow(); if (alone()) strayed = true; val to = if (two) i / 2 * 2 else i; settle(to, to == at + stepBy) }) { if (aloud()) touchedAloud() else controls = !controls; touched = android.os.SystemClock.elapsedRealtime() } } }
        // the light of the lamp by which the book is read
        val warm = warmth(set); if (set.ruler && !comic && swing >= 1f && !controls) CompositionLocalProvider(LocalLook provides LocalLook.current.at(if (set.darkPages) 1f else 0f)) { Ruler(with(dens) { style.textPx.toDp() } * 1.3f * set.lead) }
        if (warm > 0f) Canvas(Modifier.fillMaxSize()) { drawRect(lerp(Color.White, Color(0xFFFFC68A), warm), alpha = swing, blendMode = BlendMode.Multiply) }
        val dusk = Papers.dusk(set.glow); if (dusk > 0f) Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = dusk * swing) }
        Brightness(set.glow)
        if (glass.hint > 0) Words("Text size ${glass.hint}", 20.sp, Modifier.align(Alignment.Center).sheet(24.dp, depth = 22.dp, blur = 4.dp).padding(horizontal = 24.dp, vertical = 14.dp), weight = FontWeight.SemiBold)
        if (slow && failed == null && k < .5f) Words("Opening…", 17.sp, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 108.dp).sheet(22.dp, depth = 22.dp, blur = 3.dp).padding(horizontal = 20.dp, vertical = 10.dp), weight = FontWeight.SemiBold)
        failed?.let { Column(Modifier.fillMaxSize().background(LocalLook.current.solid).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) { Words(it, 18.sp, align = TextAlign.Center); Spacer(Modifier.height(20.dp)); MainButton("Back to the library") { model.closeBook() } } }

        CompositionLocalProvider(LocalBackdrop provides backdrop, LocalLook provides LocalLook.current.at(if (set.darkPages || comic) 1f else 0f)) {
            // ---- the held word ----
            val clip = androidx.compose.ui.platform.LocalClipboardManager.current; val now = pick.takeIf { !picking }; var kept by remember { mutableStateOf(now) }; var keptAsked by remember { mutableStateOf(asked) }; if (now != null) { kept = now; keptAsked = asked }
            AnimatedVisibility(now != null, Modifier.fillMaxSize(), fadeIn(tween(90)), fadeOut(tween(150))) {
                kept?.takeIf { it.rects.isNotEmpty() }?.let { w -> val dx = if (two && (w.page > at) != rtl) (W - pw).toFloat() else 0f; val box = glass.over(Rect(w.rects.minOf { it.left } + dx, w.rects.minOf { it.top }, w.rects.maxOf { it.right } + dx, w.rects.maxOf { it.bottom }))
                    key(w.page, w.from, w.rects.first()) { WordPop(box, w.text, w.old?.color, w.from >= 0, model.dictionary, keptAsked, { asked = it; model.looked(app.bookworm.data.Dictionary.tidy(it).ifEmpty { it }) },
                        { pen -> model.highlight(book, app.bookworm.data.Highlight(w.old?.from ?: w.from, w.old?.to ?: w.to, pen, w.text, java.time.LocalDate.now().toEpochDay())); drop() }, { w.old?.let { model.unlight(book.id, it) }; drop() },
                        { clip.setText(androidx.compose.ui.text.AnnotatedString(w.text)); if (android.os.Build.VERSION.SDK_INT < 33) model.message = "Copied."; drop() }, ::drop) { drop(); strayed = false; shown?.pages?.let { p -> if (w.from >= 0) tell.start(book, w.from, null, app.bookworm.voice.Aim.Word) else tell.start(book, p.positionOf(w.page), w.spot.coerceAtLeast(0), app.bookworm.voice.Aim.Word) } } } }
            }
            // ---- everything there is to press: a bar above, a bar below, and one sheet at a time ----
            val look = LocalLook.current; val side = if (both) 24.dp else 14.dp; val mine = telling && tell.need == null; val rest = Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }
            fun hear(f: (Pages) -> Unit) { shown?.pages?.let { p -> finishNow(); controls = false; strayed = false; f(p); model.show(book) } }
            fun from() = hear { p -> model.listen(book, p.positionOf(at), if (last(at) + 1 < p.count) p.positionOf(last(at) + 1) else Int.MAX_VALUE) }
            // the narrator may have stopped on another page
            val stop = model.memory.heard[book.id]?.let { h -> shown?.pages?.pageAt(h) }?.takeIf { it !in at..last(at) }
            val listen = { if (mine && !comic) { controls = false; model.stage = true } else if (mine) part = "" else if (stop != null) part = if (part == "Listen") "" else "Listen" else from() }
            AnimatedVisibility(controls && failed == null, Modifier.align(Alignment.TopCenter), fadeIn(tween(160)), fadeOut(tween(160))) {
                CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Row(Modifier.fillMaxWidth().background(look.wall).then(rest).padding(top = top + 8.dp, bottom = 8.dp, start = side, end = side), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        RoundButton(if (rtl) Icons.ahead else Icons.back, "Close the book") { close() }
                        val p = shown?.pages; val name = if (comic) "" else p?.nameOf(if (two && at + 1 < p.count) at + 1 else at).orEmpty().takeIf { !it.equals(book.title, true) }.orEmpty()
                        Column(Modifier.weight(1f).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Words(name.ifEmpty { book.title }, 16.sp, weight = FontWeight.Bold, lines = 1, align = TextAlign.Center)
                            val under = if (comic && p != null) "Page ${at + 1} of ${p.count}" else if (name.isNotEmpty()) book.title else book.author; if (under.isNotEmpty() && (both || comic)) Words(under, 14.sp, color = look.soft, lines = 1, align = TextAlign.Center)
                        }
                        val marks = model.memory.marks[book.id].orEmpty(); val here = p?.positionOf(at) ?: 0; val end = p?.let { if (last(at) + 1 < it.count) it.positionOf(last(at) + 1) else Int.MAX_VALUE } ?: 0; val on = marks.firstOrNull { it in here until end }
                        RoundButton(Icons.mark, if (on != null) "Remove bookmark" else "Bookmark this page", fill = on != null, color = if (on != null) look.bar1 else look.text) { model.mark(book, on ?: here) }
                        if (both || comic) RoundButton(Icons.ears, "Listen", tone = if (mine || part == "Listen") look.chipOn else null) { listen() }
                        RoundButton(Icons.letters, "Reading view", tone = if (part == "Look") look.chipOn else null) { part = if (part == "Look") "" else "Look" }
                    }
                }
            }
            val p = shown?.pages; val count = p?.count ?: 1; fun put(n: Int) { finishNow(); if (mine) strayed = true; settle(if (two) n / 2 * 2 else n, false) }
            val sheets: @Composable ColumnScope.() -> Unit = {
                if (part == "Look") LookPanel(model, book, drawn(), glass, both, { (p as? DrawnPages)?.wide(at, two) }, { asking = true }, model.memory.marks[book.id].orEmpty().sorted().takeIf { it.isNotEmpty() && p != null }?.let { m -> { put(p!!.pageAt(m.firstOrNull { p.pageAt(it) > last(at) } ?: m.first())) } }) { part = "" }
                else if (part == "Listen" && p != null) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading("Listen", 21.sp, Modifier.weight(1f), color = look.text); RoundButton(Icons.close, "Close", tone = look.chip) { part = "" } }
                    MainButton("Listen on from page ${(stop ?: at) + 1}", Modifier.fillMaxWidth(), Icons.ears) { part = ""; hear { model.goOn(book) } }; Flat("Listen from this page", Modifier.fillMaxWidth().height(54.dp), radius = 27.dp) { part = ""; from() }
                }
            }
            // what stands at the foot
            AnimatedVisibility(controls && failed == null && (both || part.isEmpty()), Modifier.align(Alignment.BottomCenter), fadeIn(tween(160)), fadeOut(tween(160))) {
                if (comic) Column(Modifier.padding(start = side, end = side, bottom = bottom + 14.dp).widthIn(max = 1160.dp).fillMaxWidth().heightIn(max = (height - top - bottom - 92.dp).coerceAtLeast(200.dp)).sheet(28.dp, look.panel, blur = 9.dp, depth = 36.dp).then(rest).solid().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { RoundButton(Icons.back, if (rtl) "Next" else "Previous", tone = look.chip) { step(rtl) }; Box(Modifier.weight(1f)) { PageSlider(at, count, rtl) { put(it) } }; RoundButton(Icons.ahead, if (rtl) "Previous" else "Next", tone = look.chip) { step(!rtl) } }
                    if (mine) ListenPanel(model, book, null) { ComicPanel(model, book, glass, width > 900.dp) } else ComicPanel(model, book, glass, width > 900.dp)
                }
                else Row(Modifier.fillMaxWidth().background(look.wall).then(rest).padding(start = side, end = side, top = 6.dp, bottom = bottom + 8.dp), Arrangement.spacedBy(if (both) 24.dp else 14.dp), Alignment.CenterVertically) {
                    val where: @Composable () -> Unit = { Box(Modifier.heightIn(min = if (both) 48.dp else 26.dp).tap("Go to page") { asking = true }, Alignment.Center) { Words("Page ${at + 1} of ${"%,d".format(java.util.Locale.US, count)}", 15.sp, color = look.soft, weight = FontWeight.Medium) } }
                    if (both) { where(); Box(Modifier.weight(1f)) { PageSlider(at, count, rtl) { put(it) } }; Words("${((last(at) + 1f) / count * 100).roundToInt()}% read", 15.sp, color = look.soft, weight = FontWeight.Medium) }
                    else { Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { PageSlider(at, count, rtl) { put(it) }; where() }
                        RoundButton(Icons.ears, "Listen", tone = look.bar1, color = Color.White, size = 54.dp) { listen() } }
                }
            }
            // a sheet stands at the side of a large screen and comes up from the foot of a small one
            val sheet = controls && failed == null && part.isNotEmpty(); var kept2 by remember { mutableStateOf("") }; if (part.isNotEmpty()) kept2 = part
            if (both) AnimatedVisibility(sheet, Modifier.align(Alignment.TopEnd), fadeIn(tween(160)) + androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.spring(.9f, 500f)) { it / 4 }, fadeOut(tween(140))) { Column(Modifier.padding(top = top + 72.dp, end = side, bottom = bottom + 74.dp).width(344.dp).sheet(28.dp, look.panel, blur = 9.dp, depth = 36.dp).then(rest).solid().verticalScroll(key(part) { rememberScrollState() }).padding(20.dp), Arrangement.spacedBy(12.dp), content = sheets) }
            else AnimatedVisibility(sheet, Modifier.align(Alignment.BottomCenter), fadeIn(tween(160)) + slideInVertically(androidx.compose.animation.core.spring(.9f, 500f)) { it / 3 }, fadeOut(tween(140)) + slideOutVertically { it / 3 }) { Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().heightIn(max = (height - top) * .60f).sheet(28.dp, look.panel, blur = 9.dp, depth = 36.dp).then(rest).solid().verticalScroll(key(part) { rememberScrollState() }).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = bottom + 16.dp), Arrangement.spacedBy(12.dp), content = sheets) }
            if (asking) shown?.pages?.let { p -> GoTo(at + 1, p.count, { asking = false }) { n -> asking = false; controls = false; strayed = true; finishNow(); settle((n - 1).let { if (two) it / 2 * 2 else it }, false) } }
            // ---- the voice, while the page is read ----
            AnimatedVisibility(telling && tell.need == null && !(controls && comic) && !model.stage && open.value >= 1f && failed == null && part.isEmpty() && (!comic || peek > 0 || strayed || tell.waiting || !tell.playing), Modifier.align(Alignment.BottomCenter), slideInVertically { it } + fadeIn(), slideOutVertically { it } + fadeOut()) {
                MiniPlayer(model, book, Modifier.padding(start = 12.dp, end = 12.dp, bottom = bottom + if (controls) (if (both) 70.dp else 88.dp) else 3.dp), true, if (strayed) "Go to where the voice is" else null, { strayed = false; tell.now?.let { s -> shown?.pages?.let { goTo(it.pageOf(s)) } } }) { if (comic) { peek = 0; controls = true } else model.stage = true }
            }
            if (telling && !model.stage) NeedCard(model, height - top - bottom) { tell.stop() }
        }
    }
}

private suspend fun kotlinx.coroutines.flow.Flow<Int>.collectLatestPages(f: suspend (Int) -> Unit) = collectLatest { f(it) }

@Composable
internal fun PageSlider(at: Int, count: Int, rtl: Boolean, onPick: (Int) -> Unit) {
    val look = LocalLook.current; var held by remember { mutableStateOf<Float?>(null) }; val pick by rememberUpdatedState(onPick); val n = (count - 1).coerceAtLeast(1)
    Box(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = "Page"; progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..n.toFloat()); setProgress { pick(it.roundToInt()); true } }.pointerInput(count, rtl) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            fun f(x: Float) = (x / size.width).coerceIn(0f, 1f).let { if (rtl) 1 - it else it }
            held = f(d.position.x)
            while (true) { val c = awaitPointerEvent().changes.first(); c.consume(); held = f(c.position.x); if (!c.pressed) break }
            pick((held!! * n).roundToInt()); held = null
        }
    }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { if (rtl) scaleX = -1f }) {
            val q = held ?: (at / n.toFloat()); val y = size.height / 2; val t = 8.dp.toPx(); val r = 12.dp.toPx(); val x = r + q * (size.width - 2 * r)
            drawRoundRect(look.track, Offset(0f, y - t / 2), Size(size.width, t), CornerRadius(t)); drawRoundRect(Brush.horizontalGradient(listOf(look.bar1, look.bar2)), Offset(0f, y - t / 2), Size(x, t), CornerRadius(t))
            drawCircle(Color.Black.copy(alpha = .15f), r + 1.5.dp.toPx(), Offset(x, y + 2.dp.toPx())); drawCircle(Color.White, r, Offset(x, y))
        }
    }
}

/** How wide the strips at the left and right are in which a swipe means "back"; nothing where the device has buttons for that. */
internal fun rims(v: android.view.View): Pair<Int, Int> {
    val i = v.rootWindowInsets; val l: Int; val r: Int
    if (android.os.Build.VERSION.SDK_INT >= 30) i?.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemGestures()).let { l = it?.left ?: 0; r = it?.right ?: 0 } else { @Suppress("DEPRECATION") i?.systemGestureInsets.let { l = it?.left ?: 0; r = it?.right ?: 0 } }
    val swipes = try { android.provider.Settings.Secure.getInt(v.context.contentResolver, "navigation_mode", 0) == 2 } catch (_: Exception) { false }; val least = if (swipes) (32 * v.resources.displayMetrics.density).toInt() else 0
    return maxOf(l, least) to maxOf(r, least)
}
