package app.bookworm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import app.bookworm.AppModel
import app.bookworm.Held
import app.bookworm.Section
import app.bookworm.Tab
import app.bookworm.data.Award
import app.bookworm.data.Book
import app.bookworm.data.Thing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass

// All lengths on a shelf are in shelf units; a tall book is about 165 of them.
private const val TALL = 188f  // room for the tallest book
private const val FOOT = 50f   // the glass and its brackets, below the books
private const val SIDE = 24f
private const val FLAT = .78f   // a book lying in a pile is drawn a little smaller, so that a pile holds more
private const val LINE = 6      // the air above the tallest book, in dp
private const val ARMS = 300f
private const val SLOW = 900
private const val COVERED = 1560L // after this long an opened book hides the shelves
private const val SINK = 3.2f // the foot of an ornament is round: its front edge stands a little way in from the edge of the glass
private const val BACK = 2f // books stand a little way in too, so the front edge of the glass hides their very foot
private val LocalShelf = androidx.compose.runtime.compositionLocalOf { 1f }

/** Something standing on a shelf, [w] wide and [h] tall. */
sealed class Stands(val key: String, val w: Float, val h: Float, val count: Int = 1) {
    class Volume(val book: Book, w: Float, h: Float) : Stands("b" + book.id, w, h)
    /** Books lying on one another, the largest at the bottom. [left] and [foot] say where each one lies, from the pile's own corner. */
    class Pile(val books: List<Volume>) : Stands("p" + books.first().key, books.maxOf { it.h } * FLAT + 6, books.fold(0f) { h, b -> h + b.w * FLAT }, books.size) {
        val left = books.map { (it.book.id.hashCode() and 63) / 63f * 6 }; val foot = books.runningFold(0f) { h, b -> h + b.w * FLAT }
    }
    class Opened(val book: Book, w: Float, h: Float) : Stands("c" + book.id, w, h)
    class Prize(val award: Award, val got: Boolean) : Stands("a${award.n}", 116f, 134f)
    /** Room for a book that hangs above the shelf. */
    class Slot(w: Float, h: Float) : Stands("slot", w, h)
    class Start(val words: String, val w0: Float) : Stands("start", w0, 118f)
    class Piece(val thing: Thing, val it: Ornament) : Stands("t${thing.id}", it.w, it.h)
}

fun thick(b: Book) = .92f * (25 + b.pages.coerceAtMost(1400) * .034f)
fun tall(b: Book) = (165f * b.heightMm / 234f).coerceIn(92f, 184f)

/** Where everything on one shelf stands, from the left. Ornaments stand after as many books as they ask for, and never inside a pile. */
class Lineup(val fixed: List<Stands>, val things: List<Thing>) {
    val at = LinkedHashMap<String, Float>(); val all = ArrayList<Stands>(); val end: Float
    /** How many books stand before each place. */
    val before = fixed.runningFold(0) { n, s -> n + s.count }
    fun place(at: Int) = before.indexOfFirst { it >= at }.let { if (it < 0) fixed.size else it }
    init {
        var x = SIDE; val n = fixed.size; val by = things.groupBy { place(it.at) }
        for (i in 0..n) {
            by[i]?.forEach { t -> THINGS[t.kind]?.let { o -> val p = Stands.Piece(t, o); x += t.gap + if (x > SIDE) 9f else 0f; at[p.key] = x; all += p; x += o.w + if (i < n) 9f else 0f } }
            fixed.getOrNull(i)?.let { s -> at[s.key] = x; all += s; x += s.w + if (s is Stands.Volume) (if (fixed.getOrNull(i + 1) is Stands.Pile) 8f else 1f) else if (s is Stands.Pile) 6f else 14f }
        }
        end = x
    }

    companion object {
        /**
         * One shelf [view] long. Books come first: an ornament that finds no room steps aside, and comes back when there is room again.
         * Ornaments that nobody has placed ([Thing.AUTO]) share out the empty part of the shelf.
         */
        fun fit(fixed: List<Stands>, things: List<Thing>, view: Float): Lineup {
            var room = view - SIDE - Lineup(fixed, emptyList()).end
            val keep = things.filter { t -> val need = (THINGS[t.kind] ?: return@filter false).w + 18; (need <= room).also { if (it) room -= need } }
            for (t in keep) if (t.gap > 0) room -= t.gap
            val all = fixed.sumOf { it.count }; val free = keep.count { it.gap < 0 && it.at >= all }; val share = if (free > 0) (room / (free + 1)).coerceAtLeast(0f) else 0f; var over = -room
            return Lineup(fixed, keep.map { t -> if (t.gap < 0) t.copy(gap = if (t.at >= all) share else 0f) else if (over > 0) { val g = (t.gap - over).coerceAtLeast(0f); over -= t.gap - g; t.copy(gap = g) } else t })
        }
    }

    /** The things once ornament [id] has been taken away: the others stay where they are. */
    fun without(id: Int): List<Thing> { val l = things.filter { it.id != id }; val n = fixed.size; val tight = Lineup(fixed, l.map { it.copy(gap = 0f) }); var shift = 0f
        return l.map { t -> if (place(t.at) < n || THINGS[t.kind] == null) t.copy(gap = 0f) else { val gap = (at.getValue("t${t.id}") - tight.at.getValue("t${t.id}") - shift).coerceAtLeast(0f); shift += gap; t.copy(at = before[n], gap = gap) } } }
    /** The same shelf with one ornament more, after everything else. */
    fun with(t: Thing) = Lineup(fixed, things + t.copy(at = before.last(), gap = 0f))
    /** Whether something [w] wide still finds room on a shelf [view] long, if the ornaments move up. */
    fun holds(w: Float, view: Float) = Lineup(fixed, things.map { it.copy(gap = 0f) }).end + w + 9f <= view - 8

    /** The things once ornament [id] is put down with its left side at [x]: the others keep their places as far as they can. */
    fun moved(id: Int, x: Float): List<Thing> {
        val me = things.first { it.id == id }; val n = fixed.size
        val rest = Lineup(fixed, things.filter { it.id != id })
        // the gap between two books nearest to where it is held
        val spot = (0..n).minBy { i -> kotlin.math.abs((if (i < n) rest.at.getValue(fixed[i].key) else fixed.lastOrNull()?.let { rest.at.getValue(it.key) + it.w } ?: SIDE) - x) }; val pull = me.copy(at = before[spot], gap = 0f)
        fun left(t: Thing) = if (t.id == id) x else (if (place(me.at) >= n) at else rest.at)["t${t.id}"] ?: 0f
        val sorted = (rest.things + pull).sortedWith(compareBy({ place(it.at) }, { left(it) + (THINGS[it.kind]?.w ?: 0f) / 2 }))
        // past the last book there is room to stand anywhere
        val tight = Lineup(fixed, sorted.map { it.copy(gap = 0f) }); var shift = 0f
        return sorted.map { t -> if (place(t.at) < n || THINGS[t.kind] == null) t.copy(gap = 0f) else { val gap = (left(t) - tight.at.getValue("t${t.id}") - shift).coerceAtLeast(0f); shift += gap; t.copy(at = before[n], gap = gap) } }
    }
}

/**
 * Lays some of the [books] on their sides when they would not all fit in [room]: as few piles as will do, spread along the shelf with
 * standing books between them. A shelf that [likes] piles has one even when there is room.
 */
fun piled(books: List<Stands.Volume>, room: Float, likes: Boolean): List<Stands> {
    fun lay(piles: Int): List<Stands>? {
        val out = ArrayList<Stands>()
        for (i in 0 until piles) {
            val part = books.subList(books.size * i / piles, books.size * (i + 1) / piles); var h = 0f
            val flat = part.takeLastWhile { h += it.w * FLAT; h <= TALL - 8 }; if (flat.size < 3 || part.size - flat.size < 2) return null
            out += part.dropLast(flat.size); out += Stands.Pile(flat.sortedByDescending { it.h * 4 + it.w })
        }
        return out
    }
    fun long(l: List<Stands>) = Lineup(l, emptyList()).end - SIDE
    if (long(books) <= room) return (if (likes && books.size >= 7) lay(1) else null) ?: books
    var best: List<Stands> = books
    for (n in 1..books.size / 5) { val l = lay(n) ?: break; if (long(l) < long(best)) best = l; if (long(l) <= room) break }
    return best
}

/** What stands on a shelf before any ornament does. */
fun standing(model: AppModel, s: Section, view: Float): List<Stands> = when {
    s.key == "Continue" -> s.books.map(::opened)
    s.key == "Awards" -> model.memory.earned.keys.map { model.awards.all[it] }.sortedWith(compareByDescending { it.goal }).distinctBy { it.set }.take(12).map { Stands.Prize(it, true) }.ifEmpty { listOf(0, 400, 200, 500, 300, 850).map { Stands.Prize(model.awards.all[it], false) } }
    s.books.isNotEmpty() -> piled(s.books.map { Stands.Volume(it, thick(it), tall(it)) }, view - SIDE * 2, s.key.hashCode() and 1 == 0)
    s.key == "Mine" -> if (model.books.isNotEmpty()) emptyList() else listOf(Stands.Start("Your books will stand here. Bring in the first ones with “Add books”.", (view - SIDE * 2).coerceAtMost(560f)))
    else -> emptyList()
}

/**
 * The library: glass shelves on a wall that stays where it is, as many as the screen has room for, up to four. Nothing goes up or
 * down; the whole wall slides sideways under the finger and stops wherever it is left. Each shelf runs on without a break, its sections one after the other.
 */
/** How far along the wall the reader is, in pixels. */
class Along(from: Float) {
    var at by mutableFloatStateOf(from); var end by mutableFloatStateOf(0f)
    /** Where a push from the program is going. */
    var aim by mutableStateOf<Float?>(null)
    fun by(d: Float): Float { val old = at; at = (at + d).coerceIn(0f, maxOf(end, 0f)); return at - old }
    val state = androidx.compose.foundation.gestures.ScrollableState { -by(-it) }
    suspend fun go(x: Float) { val to = x.coerceIn(0f, end); aim = to; try { state.scroll { androidx.compose.animation.core.animate(at, to, animationSpec = tween((260 + abs(to - at) * .22f).toInt().coerceAtMost(850), easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> at = v } } } finally { aim = null } }
}

@Composable
fun Library(model: AppModel, wide: Boolean, low: Boolean, width: Dp, height: Dp, top: Dp, bottom: Dp) {
    val scope = rememberCoroutineScope(); val sections = model.sections; val dens = LocalDensity.current
    val head = if (wide) top + (if (low) 4.dp else 22.dp) + 56.dp else top + 6.dp + 110.dp
    val room = height - head - bottom - 14.dp; val rows = (room / 92.dp).toInt().coerceIn(1, 4); val rowH = room / rows; val S = ((rowH.value - LINE) / (TALL + FOOT)).coerceIn(.2f, 1.7f); val view = width.value / S
    val shelves = remember(sections.map { Triple(it.key, it.name, it.books) }, model.memory.things, model.memory.order, rows, view) { model.shelve(rows, view) }
    val u = S * dens.density; val got = model.memory.earned
    // each section begins where the one before it on the same shelf ends
    val long = remember(shelves, view, got) { shelves.map { maxOf(view, Lineup.fit(standing(model, it, view), it.things, view).end + SIDE) } }
    val starts = remember(long, rows) { FloatArray(long.size).also { x -> for (i in rows until long.size) x[i] = x[i - rows] + long[i - rows] } }
    val wall = remember { Along(model.along * u) }; val end = ((long.indices.maxOfOrNull { starts[it] + long[it] } ?: view) - view) * u; Steady(wall.state)
    SideEffect { wall.end = end; if (wall.at > end) wall.at = end }; LaunchedEffect(u) { snapshotFlow { wall.at }.collect { model.along = it / u } }
    fun shelfOf(section: Int) = shelves.indexOfFirst { it.key == sections[section].key }.coerceAtLeast(0)
    // the section last asked for stays marked while it is on the screen; otherwise the first one there
    val carry = remember { Carry(scope) }  // a book or an ornament in the hand
    var asked by remember { mutableIntStateOf(0) }; var called by remember { mutableStateOf("" to 0) }; val now by remember(shelves, sections.size, starts, u) { derivedStateOf { val at = (wall.aim ?: wall.at) / u; fun seen(i: Int) = shelfOf(i).let { starts[it] < at + view * .6f && starts[it] + long[it] > at + view * .15f }
        if (asked < sections.size && seen(asked)) asked else sections.indices.firstOrNull(::seen) ?: 0 } }
    // a book that has just been read moves to the front of the first shelf: that shelf comes back into view
    val newest = model.memory.recent.firstOrNull(); var known by remember { mutableStateOf(newest) }
    LaunchedEffect(newest) { if (newest != known && model.carried) { known = newest; model.carried = false } else if (newest != known) { known = newest; asked = 0; wall.at = 0f } }
    LaunchedEffect(Unit) { delay(1800); model.sortNew() }
    val far = with(dens) { width.toPx() }; var popped by remember { mutableStateOf<String?>(null) }; BackHandler(popped != null) { popped = null }
    LaunchedEffect(Unit) { var from = 0f; snapshotFlow { popped to wall.at }.collect { (p, x) -> if (p == null) from = x else if (abs(x - from) > far * .5f) popped = null } }
    // a book that is out of its row, and those being read, get their pages ready before they are opened
    val cut = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(); val soon = remember(popped, model.memory.recent) { (listOfNotNull(popped?.substringAfter('|')) + model.memory.recent.take(3)).distinct().mapNotNull(model::book) }
    val styles = soon.map { it to app.bookworm.reader.pageStyle(model, it, width, height, cut, 0.dp) }; LaunchedEffect(styles.map { it.first.id to it.second }, model.reading == null) { if (model.reading == null) model.prepare(styles, if (popped != null) 0 else 2500) }
    LaunchedEffect(model.reading) { if (model.reading != null) { if (model.away) delay(COVERED) else snapshotFlow { model.away }.first { it }; popped = null } }  // a book that was opened goes back to its place while nobody sees it
    // ---- held against the side of the screen, the wall slides along ----
    val zone = with(dens) { 40.dp.toPx() }
    LaunchedEffect(carry.load) { if (carry.load != null) { popped = null; snapshotFlow { if (carry.fell) 0 else if (carry.at.x < zone) -1 else if (carry.at.x > far - zone) 1 else 0 }.collectLatest { d -> if (d != 0) { delay(260)
        while (wall.by(d * zone * .16f) != 0f) { withFrameNanos { }; carry.look() } } } } }
    Box(Modifier.fillMaxSize().carries(carry)) {
    Column(Modifier.fillMaxSize()) {
        val chips: @Composable (Modifier) -> Unit = { m -> Chips(sections.map { it.name }, now, m, if (wide) 0.dp else 20.dp) { i -> asked = i; called = sections[i].key to called.second + 1; scope.launch { wall.go(starts[shelfOf(i)] * u) } } }
        if (wide) Row(Modifier.padding(start = 34.dp, end = 26.dp, top = top + if (low) 4.dp else 22.dp).height(56.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Heading("My library", if (low) 26.sp else 36.sp); chips(Modifier.weight(1f)); NightSwitch(model.memory.settings.night, "Dark theme") { model.setNight(it) }
        } else Column(Modifier.padding(top = top + 6.dp).height(110.dp)) {
            Row(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading("My library", if (width < 400.dp) 27.sp else 31.sp, Modifier.weight(1f), lines = 1); NightSwitch(model.memory.settings.night, "Dark theme") { model.setNight(it) } }
            chips(Modifier)
        }
        // the wall reaches to the foot of the screen, so that the light under the lowest shelf can fade there
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.fillMaxSize().graphicsLayer { clip = true; shape = Tower }.scrollable(wall.state, Orientation.Horizontal, enabled = carry.load == null)) {
                for (r in 0 until rows) key(r) { Box(Modifier.fillMaxWidth().height(rowH)) {
                    CompositionLocalProvider(LocalLook provides LocalLook.current.shelf(r)) { ShelfGlass(S, width, rowH, r == 0) }
                    for (i in r until shelves.size step rows) key(shelves[i].key) { CompositionLocalProvider(LocalLook provides LocalLook.current.shelf(r)) { ShelfRow(model, shelves[i], S, width, rowH, if (shelves[i].key.substringBefore('#') == called.first) called.second else 0, r == 0, wall, starts[i], long[i], popped, carry) { popped = it } } }
                } }
            }
            // where on the wall this is
            if (end > 1f) { val look = LocalLook.current; Canvas(Modifier.offset(y = room).fillMaxWidth().height(12.dp).semantics { contentDescription = "Place along the shelves"; horizontalScrollAxisRange = ScrollAxisRange({ wall.at }, { wall.end }) }) {
                val w = 72.dp.toPx(); val h = 4.dp.toPx(); val x = (size.width - w) / 2; val y = (size.height - h) / 2; val on = (w * size.width / (size.width + wall.end)).coerceAtLeast(14.dp.toPx()); val c = androidx.compose.ui.geometry.CornerRadius(h / 2)
                drawRoundRect(look.text.copy(alpha = .16f), Offset(x, y), Size(w, h), c); drawRoundRect(look.text.copy(alpha = .7f), Offset(x + (w - on) * (wall.at / wall.end.coerceAtLeast(1f)).coerceIn(0f, 1f), y), Size(on, h), c)
            } }
        }
    }
    InHand(carry, S)
    }
}

/** As wide as the screen, but open above and below: a book drawn out of the top shelf is taller than its shelf. */
private val Tower = androidx.compose.foundation.shape.GenericShape { size, _ -> addRect(Rect(0f, -size.height, size.width, size.height * 2)) }

/** The glass of one shelf, with its strip of light. It looks the same all along, so it stays where it is while everything on it slides by. */
@Composable
private fun ShelfGlass(S: Float, width: Dp, rowH: Dp, top: Boolean) {
    val look = LocalLook.current; val light = LocalLight.current; val u = S * LocalDensity.current.density; val view = width.value / S; val GLASS = rowH.value / S - FOOT
    val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }; val blurs = remember(S) { HashMap<Int, android.graphics.BlurMaskFilter>() }
    if (top && look.melts && look.night > 0f) Canvas(Modifier.offset(y = (-34).dp).wrapContentSize(Alignment.TopStart, true).size(width, (GLASS * S).dp + 34.dp)) { roomLight(look) }
    Canvas(Modifier.offset(y = ((GLASS - 90) * S).dp).wrapContentSize(Alignment.TopStart, true).size(width, (90f * S).dp + rowH).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { drawContext.canvas.save(); drawContext.canvas.translate(-14 * u, 0f); shelf(90f, u, look, light.x, p, blurs, view + 28, -70f, rowH.value / S - 17f); drawContext.canvas.restore() }
}

@Composable
private fun ShelfRow(model: AppModel, s: Section, S: Float, width: Dp, rowH: Dp, call: Int, top: Boolean, wall: Along, start: Float, long: Float, popped: String?, carry: Carry, onPop: (String?) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val dens = LocalDensity.current; val u = S * dens.density; val view = width.value / S; val GLASS = rowH.value / S - FOOT
    fun d(n: Float) = (n * S).dp
    val got = model.memory.earned; val fixed = remember(s.books, got, s.key, view) { standing(model, s, view) }
    val glow = remember { Animatable(0f) }; var heard by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(call) { if (call > heard) { heard = call; glow.animateTo(1f, tween(320)); glow.animateTo(0f, tween(1100, 200)) } }
    fun off() = wall.at - start * u
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun along(x: Float) = (x - (here[0]?.takeIf { it.isAttached }?.localToRoot(Offset.Zero)?.x ?: 0f) + off()) / u
    // ---- something in the hand: while it is over this shelf the others make room; what came from here is gone ----
    val load = carry.load; val held = load?.takeIf { !carry.fell }; val hover = held != null && carry.over == s.key; val own = held?.from == s.key
    val lone = if (own) held?.book?.id?.takeIf { id -> fixed.any { it is Stands.Volume && it.book.id == id || it is Stands.Opened && it.book.id == id } } else null  // in a pile it leaves a gap instead
    val bare = remember(fixed, lone) { if (lone == null) fixed else fixed.filter { !(it is Stands.Volume && it.book.id == lone || it is Stands.Opened && it.book.id == lone) } }
    val loose = remember(s.things, s.books, lone) { val i = s.books.indexOfFirst { it.id == lone }; if (i < 0) s.things else s.things.map { if (it.at > i) it.copy(at = it.at - 1) else it } }
    val spot by remember(bare, loose, held, hover, view) { derivedStateOf { if (hover && held?.book != null) spotAt(bare, loose, view, along(carry.at.x)) else null } }
    val fresh = (s.things.maxOfOrNull { it.id } ?: -1) + 1
    fun left(l: Load, x: Float): Float { val w = THINGS.getValue(l.thing!!.kind).w; return (along(x + l.off.x) - w / 2).coerceIn(SIDE - 10, (view - w - 8).coerceAtLeast(SIDE)) }
    val order by remember(fixed, s.things, held, hover, own, view) { derivedStateOf { val t = held?.thing; if (!hover || t == null) null else { val r = Lineup.fit(fixed, s.things, view); val x = (left(held, carry.at.x) / 5).roundToInt() * 5f; if (own) r.moved(t.id, x) else r.with(t.copy(id = fresh)).moved(fresh, x) } } }
    // the ornament that is not to be seen, because it is in the hand or still on its way
    val unseen = when { load?.thing == null -> null; held == null -> carry.stands.takeIf { carry.landed == s.key }; own -> load.thing.id; hover -> fresh; else -> null }
    val row = remember(bare, loose, spot, order, view) {
        val o = order; val p = spot; val b = held?.book
        if (o != null) Lineup(fixed, o) else if (p != null && b != null) Lineup.fit(bare.take(p.i) + (if (s.key == "Continue") opened(b).let { Stands.Slot(it.w, it.h) } else Stands.Slot(thick(b), tall(b))) + bare.drop(p.i), p.after(loose), view) else Lineup.fit(bare, loose, view)
    }
    val berth = rememberUpdatedState(object : Berth {
        override fun rect() = here[0]?.takeIf { it.isAttached }?.let { Rect(it.localToRoot(Offset.Zero) - Offset(off(), 0f), Size(long * u, it.size.height.toFloat())) }
        override fun takes(l: Load) = if (l.book != null) s.key != "Awards" else l.from == s.key || Lineup.fit(fixed, s.things, view).holds(THINGS.getValue(l.thing!!.kind).w, view)
        override fun without(id: Int) = Lineup.fit(fixed, s.things, view).let { r -> val l = r.without(id); l + s.things.filter { t -> t.id != id && l.none { it.id == t.id } } }
        override fun put(l: Load, x: Float): Boolean {
            val b = l.book; val t = l.thing
            if (b != null) {
                if (s.key == "Awards") { model.message = "This shelf is for your awards."; return false }
                if (s.name.isEmpty()) { model.held = Held.Fresh(b.id, s.key, l.from); return false }
                val p = spotAt(bare, loose, view, along(x)); val others = s.books.filter { it.id != b.id }; val i = s.books.indexOfFirst { it.id == b.id }; val n = Lineup(bare, emptyList()).before[p.i].let { if (lone == null && i in 0 until it) it - 1 else it }
                model.putBook(b.id, l.from, s.key, others.getOrNull(n - 1)?.id, others.getOrNull(n)?.id, if (lone == null && i >= 0) null else p.after(loose)); carry.landed = s.key; return true
            }
            if (t == null) return false; val r = Lineup.fit(fixed, s.things, view)
            if (l.from == s.key) { if (r.things.none { it.id == t.id }) return false; val m = r.moved(t.id, left(l, x)); model.arrange(s.key, m + s.things.filter { o -> m.none { it.id == o.id } }); return true }
            if (!takes(l)) { model.message = "There is no room for it on this shelf."; return false }
            val m = r.with(t.copy(id = fresh)).moved(fresh, left(l, x)); model.putThing(l.from, s.key, carry.rows[l.from]?.without(t.id) ?: model.things(l.from).filter { it.id != t.id }, m + s.things.filter { o -> m.none { it.id == o.id } })
            carry.landed = s.key; carry.stands = fresh; return true
        }
    })
    DisposableEffect(s.key) { val it = object : Berth { override fun rect() = berth.value.rect(); override fun takes(l: Load) = berth.value.takes(l); override fun put(l: Load, x: Float) = berth.value.put(l, x); override fun without(id: Int) = berth.value.without(id) }; carry.rows[s.key] = it; onDispose { if (carry.rows[s.key] === it) carry.rows.remove(s.key) } }
    val under by animateFloatAsState(if (hover) .42f else 0f, tween(180), label = "under")
    // what is in view, in steps, so that sliding does not rebuild the shelf on every frame
    val from by remember(u, start) { derivedStateOf { kotlin.math.floor(off() / u / 240) * 240f - 300f } }; val to = from + view + 840f


    // nothing of it is on the screen or near it
    val gone by remember(u, start, long, view) { derivedStateOf { val a = off() / u; a + view < -400 || a > long + 400 } }
    Box(Modifier.fillMaxWidth().height(rowH).zIndex(if (popped?.startsWith(s.key + "|") == true) 1f else 0f).onGloballyPositioned { here[0] = it }) {
        // ---- everything that slides ----
        if (!gone) Box(Modifier.graphicsLayer { translationX = -off() }.wrapContentSize(Alignment.TopStart, true).size(d(long), rowH).semantics { if (s.name.isNotEmpty()) { heading(); contentDescription = "${s.name}, ${s.note}" } }
            .pointerInput(s.key, u) { val spot = { p: Offset -> val x = p.x / u; val r = currentRow(model, s.key, fixed, view); r.before[r.fixed.count { f -> r.at.getValue(f.key) + f.w / 2 < x }] }; detectTapGestures(onLongPress = { if (currentRow(model, s.key, fixed, view).end + 60 > view - SIDE) model.message = "This shelf is full. Ornaments come back when there is room." else model.held = Held.Space(s.key, spot(it)) }) { onPop(null) } }) {
            // ---- called by its name at the top of the page: the light along the glass swells for a moment ----
            if (glow.value > 0f || under > 0f) Canvas(Modifier.zIndex(-1f).fillMaxSize()) {
                val y = GLASS * u; val g = maxOf(glow.value, under); val c = look.pool; val up = 120 * u; val low = 40 * u
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.copy(alpha = .5f * g)), y - up, y), Offset(0f, y - up), Size(size.width, up)); drawRect(Brush.verticalGradient(listOf(c.copy(alpha = .62f * g), Color.Transparent), y, y + low), Offset(0f, y), Size(size.width, low))
                drawRect(Color.White.copy(alpha = .8f * g), Offset(0f, y - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
            }
            val arms = ((from - 150) / ARMS).toInt().coerceAtLeast(0)..minOf(to, long - 60).let { ((it - 150) / ARMS).toInt() }
            for (front in listOf(false, true)) for (i in arms) key("arm", i, front) {
                Box(Modifier.zIndex(if (front) 1f else -.5f).offset(d(150 + i * ARMS - 40), d(GLASS - 12)).size(d(80f), d(96f)).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { Brackets(12f, listOf(40f), S, front, { (i and 3) * .16f - .24f }, Modifier.fillMaxSize(), i) }
            }
            // the glass's front edge passes in front of everything that stands on it; only a book drawn out comes before it
            Box(Modifier.zIndex(.5f).offset(y = d(GLASS)).size(d(long), d(6f)).graphicsLayer { clip = true }) { Canvas(Modifier.graphicsLayer { translationX = off() }.wrapContentSize(Alignment.TopStart, true).size(width, d(6f))) { drawContext.canvas.save(); drawContext.canvas.translate(-14 * u, 0f); shelfEdge(0f, u, look, light.x, view + 28); drawContext.canvas.restore() } }
            // always built in the same order: an ornament that changed places here while it is held would slip from under the finger
            val still = remember(row) { row.all.filter { it !is Stands.Piece } + row.all.filterIsInstance<Stands.Piece>().sortedBy { it.thing.id } }
            still.forEach { e ->
                val x = row.at.getValue(e.key); val mine = e is Stands.Piece && e.thing.id == unseen
                if (mine || x + e.w > from && x < to) key(e.key) {
                    val go by animateFloatAsState(x, spring(1f, 420f, .5f), label = "place")
                    fun Modifier.stand() = this.graphicsLayer { translationX = (if (mine) x else go) * u }.offset(y = d(GLASS - e.h + if (e is Stands.Piece) SINK else if (e is Stands.Volume || e is Stands.Opened) BACK else 0f)).size(d(e.w), d(e.h))
                    when (e) {
                        is Stands.Slot -> {}
                        is Stands.Volume -> { val id = s.key + "|" + e.book.id; val on = popped == id; val k = animateFloatAsState(if (on) 1f else 0f, tween(SLOW, easing = LinearEasing), label = "pop")
                            val near by remember { derivedStateOf { k.value > 0f } }
                            Box(Modifier.zIndex(if (on) 5f else if (near) 4f else 0f).stand().seated(carry, carry.has(e.book, s.key))) { ShelfBook(e.book, d(e.w), d((e.h * e.book.widthMm / e.book.heightMm).coerceAtMost(200f)), d(e.h), (.98f / S).coerceIn(1.16f, 1.7f), on, near, { k.value }, { half -> val lo = off() + 14 * u + half - go * u; val hi = off() + (view - 14) * u - half - go * u; if (lo > hi) (lo + hi) / 2 else (e.w * u / 2).coerceIn(lo, hi) }, { onPop(null); model.held = Held.Volume(e.book.id) }, { o, f -> carry.take(if (on) Load(e.book, null, s.key, o, TURNED, TIPPED) else Load(e.book, null, s.key, o), f); onPop(null) }, gone = on && model.reading?.id == e.book.id, roof = if (top) (GLASS - e.h) * u else Float.MAX_VALUE) { r -> if (on) model.open(e.book, r, true) else onPop(id) } } }
                        is Stands.Pile -> {
                            // how far each of its books has been drawn out: one that is away throws no shade here
                            val outs = remember { mutableStateMapOf<String, State<Float>>() }; val away = { outs[e.books[0].key]?.value ?: 0f }; val gone = { i: Int -> part(outs[e.books[i].key]?.value ?: 0f, 0f, .3f) }
                            Canvas(Modifier.zIndex(-.4f).graphicsLayer { translationX = go * u }.offset(y = d(GLASS - e.h + BACK)).size(d(e.w), d(e.h))) { pileOnWall(e, u, look, gone) }
                            PileInGlass(e, u, Modifier.offset(y = d(GLASS + BACK) + 2.dp).graphicsLayer { translationX = go * u; alpha = (1 - away() * 4).coerceIn(0f, 1f) * .62f; compositingStrategy = CompositingStrategy.Offscreen }.size(d(e.w), 17.dp))
                            Canvas(Modifier.zIndex(.2f).graphicsLayer { translationX = go * u }.offset(y = d(GLASS - e.h + BACK)).size(d(e.w), d(e.h))) { pileBeside(e, u, look, gone) }
                            e.books.forEachIndexed { i, v -> key(v.key) {
                            val id = s.key + "|" + v.book.id; val on = popped == id; val k = animateFloatAsState(if (on) 1f else 0f, tween(SLOW, easing = LinearEasing), label = "pop"); val near by remember { derivedStateOf { k.value > 0f } }
                            SideEffect { outs[v.key] = k }
                            val lw = v.h * FLAT; val lh = v.w * FLAT; val lx = e.left[i]; val foot = e.foot[i]; val own = lx + (lw - v.w) / 2  // its left side once it stands up
                            Box(Modifier.graphicsLayer { translationX = (go + lx) * u }.offset(y = d(GLASS - foot - lh + BACK)).size(d(lw), d(lh)).lies(look, e.books.getOrNull(i + 1)?.let { a -> (e.left[i + 1] - lx) * u to (e.left[i + 1] + a.h * FLAT - lx) * u }) { if (carry.has(v.book, s.key)) 1f else if (near) part(k.value, 0f, .46f) else 0f })
                            Box(Modifier.zIndex(if (on) 5f else if (near) 4f else 0f).offset(y = d(GLASS - v.h + BACK)).graphicsLayer {
                                // drawn out first, then stood up; the turn to the cover follows
                                val up = part(k.value, .2f, .62f); translationX = (go + own) * u; translationY = (v.h / 2 - foot - lh / 2) * u * (1 - up); rotationZ = (if (hangs(v.book)) 90 else -90) * (1 - up); scaleX = FLAT + (1 - FLAT) * up; scaleY = scaleX
                            }.size(d(v.w), d(v.h)).seated(carry, carry.has(v.book, s.key), if (hangs(v.book)) -1 else 1)) {
                                ShelfBook(v.book, d(v.w), d((v.h * v.book.widthMm / v.book.heightMm).coerceAtMost(200f)), d(v.h), (.98f / S).coerceIn(1.16f, 1.7f), on, near, { k.value }, { half -> val me = (go + own) * u; val lo = off() + 14 * u + half - me; val hi = off() + (view - 14) * u - half - me; if (lo > hi) (lo + hi) / 2 else (v.w * u / 2).coerceIn(lo, hi) }, { onPop(null); model.held = Held.Volume(v.book.id) }, { o, f -> carry.take(if (on) Load(v.book, null, s.key, o, TURNED, TIPPED) else Load(v.book, null, s.key, o, lying = if (hangs(v.book)) -1 else 1), f); onPop(null) }, i, on && model.reading?.id == v.book.id, if (top) (GLASS - v.h) * u else Float.MAX_VALUE) { r -> if (on) model.open(v.book, r, true) else onPop(id) }
                            }
                            } }
                        }
                        is Stands.Opened -> Box(Modifier.stand().seated(carry, carry.has(e.book, s.key), front = true)) { Opened(model, e, S, { model.held = Held.Volume(e.book.id) }) { o, f -> carry.take(Load(e.book, null, s.key, o, 90f), f) } }
                        is Stands.Prize -> Box(Modifier.stand()) { Trophy(e.award, e.got, d(112f)) { model.tab = Tab.Awards } }
                        is Stands.Start -> Row(Modifier.stand(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Words(e.words, 17.sp, Modifier.weight(1f), lines = 3) }
                        is Stands.Piece -> {
                            val on by animateFloatAsState(if (e.thing.lit && e.it.lights) 1f else 0f, tween(420), label = "lamp")
                            if (on > 0f && !mine) for (over in listOf(false, true)) {
                                val reach = if (e.it.bulb != null) 156f else 145f
                                Canvas(Modifier.zIndex(if (over) 2f else -1f).stand()) { lampLight(Offset(size.width * e.it.source.x, size.height * e.it.source.y), reach * u, on, look, over) }
                            }
                            Box(Modifier.stand().seated(carry, mine)) {
                                androidx.compose.runtime.CompositionLocalProvider(LocalShelf provides S) { PieceOnShelf(e, on, { model.changeThing(s.key, e.thing.id) { it.copy(lit = !it.lit) } }, { model.held = Held.Piece(s.key, e.thing.id) }) { o, f -> carry.take(Load(null, e.thing, s.key, o), f) } }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun currentRow(model: AppModel, key: String, fixed: List<Stands>, view: Float) = Lineup.fit(fixed, model.things(key), view)

/** A place between things on a shelf: before the [i]th of them, with the ornaments [right] of it. */
private data class Spot(val i: Int, val n: Int, val right: Set<Int>) {
    /** The ornaments once a book stands there. */
    fun after(l: List<Thing>) = l.map { if (it.at > n || it.id in right) it.copy(at = it.at + 1) else it }
}
private fun spotAt(fixed: List<Stands>, things: List<Thing>, view: Float, x: Float): Spot {
    val r = Lineup.fit(fixed, things, view); val i = fixed.count { f -> r.at.getValue(f.key) + f.w / 2 < x }; val n = r.before[i]
    return Spot(i, n, things.filter { t -> t.at == n && (r.at["t${t.id}"] ?: 0f) + (THINGS[t.kind]?.w ?: 0f) / 2 >= x || t.at > n && i == fixed.size }.map { it.id }.toSet())
}
private fun opened(b: Book): Stands.Opened { val h = tall(b); val w = h * b.widthMm / b.heightMm; val k = (150f / w).coerceAtMost(1f); return Stands.Opened(b, w * k, h * k) }

/** Tap to switch a light, hold for the list of ornaments, hold and move to stand it somewhere else. */
@Composable
private fun PieceOnShelf(e: Stands.Piece, on: Float, onTap: () -> Unit, onHold: () -> Unit, onTake: (Offset, Offset) -> Unit) {
    val look = LocalLook.current; val tap by rememberUpdatedState(onTap); val hold by rememberUpdatedState(onHold); val lights = e.it.lights; var held by remember { mutableStateOf(false) }; val up by animateFloatAsState(if (held) 1f else 0f, spring(1f, 500f), label = "lift")
    Box(Modifier.fillMaxSize().holds(e.key to lights, if (lights) onTap else null, onHold, { held = it }, onTake).semantics {
        role = Role.Image; contentDescription = e.it.name; if (lights) { stateDescription = if (e.thing.lit) "Lit" else "Off"; onClick(if (e.thing.lit) "Switch off" else "Light") { tap(); true } }
        onLongClick("Change or move") { hold(); true }
    }.graphicsLayer { translationY = -7.dp.toPx() * up; scaleX = 1 + .05f * up; scaleY = 1 + .05f * up; transformOrigin = TransformOrigin(.5f, 1f) }.drawBehind {
        // where it touches the glass: narrow and dark while it stands, wide and pale while it is held up
        val y = size.height - 1.5f.dp.toPx() + 7.dp.toPx() * up; val r = size.width * (.42f + .10f * up); val flat = (3.dp.toPx() + 3.dp.toPx() * up) / r
        scale(1f, flat, Offset(size.width / 2, y)) { drawCircle(Brush.radialGradient(0f to look.shadow.copy(alpha = .85f - .45f * up), .7f to look.shadow.copy(alpha = .5f - .3f * up), 1f to Color.Transparent, center = Offset(size.width / 2, y), radius = r), r, Offset(size.width / 2, y)) }
    }) { picture(e.it.art) { ornament(e.it, 640) }?.let { Mirrored(it, (e.it.h * LocalShelf.current).dp, up) }; Figure(e.it, on, Modifier.fillMaxSize()) }
}

/** What the glass shows of the thing that stands on it: its foot, upside down, fading. [h] is how tall the thing is drawn. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Mirrored(img: ImageBitmap, h: Dp, up: Float = 0f) {
    val deep = 17.dp
    Canvas(Modifier.align(Alignment.BottomStart).offset(y = deep + 1.dp).fillMaxWidth().height(deep).graphicsLayer { alpha = .5f * (1 - up); compositingStrategy = CompositingStrategy.Offscreen }) {
        val part = (img.height * size.height / h.toPx()).toInt().coerceIn(1, img.height); scale(1f, -1f) { drawImage(img, IntOffset(0, img.height - part), IntSize(img.width, part), dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)), blendMode = BlendMode.DstIn)
    }
}

/** The dark gap a book leaves in its pile while it is [out]: only under the book that lies [over] it, from side to side. From the top of the pile it leaves nothing. */
private fun Modifier.lies(look: Look, over: Pair<Float, Float>?, out: () -> Float) = drawBehind { val o = out(); val c = look.shadow; if (o > 0 && over != null) { val l = over.first.coerceAtLeast(0f); val r = over.second.coerceAtMost(size.width); if (r > l) drawRect(Brush.verticalGradient(listOf(c.copy(alpha = .62f * o), c.copy(alpha = .30f * o))), Offset(l, 0f), Size(r - l, size.height)) } }

/** The shadow of a pile on the wall behind it: book by book, so that it has the pile's own steps, falling to the right and down. */
private fun DrawScope.pileOnWall(e: Stands.Pile, u: Float, look: Look, gone: (Int) -> Float) {
    for (n in 0 until 7) { val g = (n * 2.2f).dp.toPx(); e.books.forEachIndexed { i, v -> val y = size.height - (e.foot[i] + v.w * FLAT) * u
        val c = look.shadow.copy(alpha = .085f * (1 - gone(i))); if (c.alpha > 0) drawRoundRect(c, Offset(e.left[i] * u + 9.dp.toPx() - g * .5f, y + 5.dp.toPx() - g * .5f), Size(v.h * FLAT * u + g, (v.w * FLAT * u + g).coerceAtMost(size.height - y - 5.dp.toPx() + g * .5f)), androidx.compose.ui.geometry.CornerRadius(g * .6f + 2f)) } }
}

/** The shade a pile throws on whatever stands to the right of it, deepest down by the glass. */
private fun DrawScope.pileBeside(e: Stands.Pile, u: Float, look: Look, gone: (Int) -> Float) {
    e.books.forEachIndexed { i, v -> val here = 1 - gone(i); if (here <= 0) return@forEachIndexed
        val x = (e.left[i] + v.h * FLAT) * u; val h = v.w * FLAT * u; val y = size.height - e.foot[i] * u - h; val low = 1 - i / e.books.size.toFloat(); val s = (9 + 7 * low).dp.toPx(); val c = look.shadow
        drawRect(Brush.horizontalGradient(0f to c.copy(alpha = (.42f + .2f * low) * here), .35f to c.copy(alpha = (.2f + .1f * low) * here), 1f to Color.Transparent, startX = x, endX = x + s), Offset(x, y), Size(s, h))
        // where this book is shorter than the one under it, its shade lies along the lower one's back
        val under = e.books.getOrNull(i - 1); if (under != null) { val x1 = (e.left[i - 1] + under.h * FLAT) * u; if (x1 > x) drawRect(Brush.verticalGradient(listOf(c.copy(alpha = .3f * here), Color.Transparent), y + h, y + h + 3.dp.toPx()), Offset(x, y + h), Size((s * .7f).coerceAtMost(x1 - x), 3.dp.toPx())) }
    }
}

/** Arabic letters run up a spine, others down it: a book lies on the side that leaves its title the right way up. */
private fun hangs(b: Book) = app.bookworm.data.Script.arabic(b.title)

/** What the glass shows of a pile: its lowest books upside down, fading, with the pile's own shade around them. */
@Composable
private fun PileInGlass(e: Stands.Pile, u: Float, modifier: Modifier) {
    val look = LocalLook.current; val low = e.books.take(3).map { v ->
        val hp = (v.h * u).roundToInt(); val tp = (v.w * u).roundToInt(); val cp = ((v.h * v.book.widthMm / v.book.heightMm).coerceAtMost(200f) * u).roundToInt(); picture("${v.book.look}s$tp×$hp") { cover(v.book, cp, hp, tp) } }
    Canvas(modifier) {
        clipRect { low.forEachIndexed { i, img -> if (img != null) { val v = e.books[i]
            // a spine on its side and then upside down: its rows and columns change places
            val long = v.h * FLAT * u; val high = v.w * FLAT * u; val way = if (hangs(v.book)) -1 else 1; val end = if (way < 0) 1 else 0
            val m = android.graphics.Matrix().apply { setValues(floatArrayOf(0f, way * long / img.height, e.left[i] * u + end * long, way * high / img.width, 0f, e.foot[i] * u + end * high, 0f, 0f, 1f)) }
            drawContext.canvas.nativeCanvas.drawBitmap(img.asAndroidBitmap(), m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            drawRect(Color.Black.copy(alpha = .45f), Offset(e.left[i] * u, e.foot[i] * u - .8f.dp.toPx()), Size(v.h * FLAT * u, 1.6f.dp.toPx()))
        } } }
        drawRect(look.shadow.copy(alpha = .3f), blendMode = BlendMode.SrcAtop)
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)), blendMode = BlendMode.DstIn)
    }
}

private fun part(k: Float, a: Float, b: Float): Float { val t = ((k - a) / (b - a)).coerceIn(0f, 1f); return t * t * t * (t * (t * 6 - 15) + 10) }

/**
 * A book on the shelf. A tap draws it straight out towards the reader; then, clear of its neighbours, it turns to show its cover.
 * [k] runs from 0, in the row, to 1. The place it stood in stays open. [middle] gives where its middle may be, so that it stays on the screen.
 * [roof] is how far it may reach above its place.
 * [lying] is its place in a pile, from the bottom, or -1.
 */
@Composable
private fun ShelfBook(b: Book, th: Dp, cw: Dp, h: Dp, big: Float, on: Boolean, near: Boolean, k: () -> Float, middle: (half: Float) -> Float, onHold: () -> Unit, onTake: (Offset, Offset) -> Unit, lying: Int = -1, gone: Boolean = false, roof: Float = Float.MAX_VALUE, onTap: (Rect?) -> Unit) {
    val look = LocalLook.current; val dens = LocalDensity.current; val where = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val hp = with(dens) { h.roundToPx() }; val tp = with(dens) { th.roundToPx() }; val cp = with(dens) { cw.roundToPx() }
    val spine = picture("${b.look}s$tp×$hp") { cover(b, cp, hp, tp) }
    val front = if (near || on) picture("${b.look}c${(cp * big).roundToInt()}×${(hp * big).roundToInt()}") { cover(b, (cp * big).roundToInt(), (hp * big).roundToInt()) } else null
    // drawn afresh at the size it has once it is out, so that its letters stay sharp
    val bw = (cp * big).roundToInt(); val bh = (hp * big).roundToInt(); val bt = (tp * big).roundToInt(); val clear = if (near || on) picture("${b.look}s$bt×$bh") { cover(b, bw, bh, bt) } else null
    val solid = remember(b.rtl) { Solid(b.rtl) }; val warm = if (look.night > 0f) lerp(Color.White, look.washed(look.lit(Color(0xFFCFCFD3)), .22f), look.night) else Color.White
    fun out() = part(k(), 0f, .46f)
    /** The book as it is held at this moment. It is drawn straight out first; then it turns, and leans so that the tops of its pages show. */
    fun held(k: Float): Solid {
        val o = part(k, 0f, .46f); val z = 1 + (big - 1) * o; val s = solid.pose(cp.toFloat(), hp.toFloat(), tp.toFloat(), TURNED * part(k, .36f, 1f), TIPPED * part(k, .22f, .86f), z); val q = s.bounds()
        val mid = tp / 2f + (middle(q.width / 2) - tp / 2f) * part(k, .3f, 1f); val y = hp - hp / 2f * z + with(dens) { 9.dp.toPx() } * o + (-roof - (hp - hp / 2f * z + with(dens) { 9.dp.toPx() } * o + q.top)).coerceAtLeast(0f)  // out of the top shelf it comes a little lower, clear of the title
        return s.move(mid - q.center.x, y)
    }
    var raised by remember { mutableStateOf(false) }; val up by animateFloatAsState(if (raised) 1f else 0f, spring(1f, 500f), label = "lift"); val tap = { onTap(where[0]?.takeIf { it.isAttached }?.boundsInRoot()) }
    val press = Modifier.holds(b.id, tap, onHold, { raised = it }, onTake).semantics(mergeDescendants = true) { role = Role.Button; onClick { tap(); true }; onLongClick("Change or move") { onHold(); true } }

    // ---- the glass it stands on shows it upside down, fading, and takes some of its colour ----
    if (spine != null && lying < 0) Canvas(Modifier.offset(y = h + 3.dp).size(th, 15.dp).graphicsLayer { alpha = (1 - k() * 4).coerceIn(0f, 1f) * .55f; compositingStrategy = CompositingStrategy.Offscreen }) {
        val part = (spine.height * size.height / h.toPx()).toInt().coerceIn(1, spine.height); scale(1f, -1f) { drawImage(spine, IntOffset(0, spine.height - part), IntSize(spine.width, part), dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)), blendMode = BlendMode.DstIn)
    }
    Box((if (on) Modifier.clearAndSetSemantics {} else Modifier.semantics { contentDescription = "Pull out ${b.title}" }).then(press).size(th, h)) {
        if (!near) Box(Modifier.graphicsLayer { translationY = -5.dp.toPx() * up }) { Face(spine, th, h, b, warm, lying < 0) }
        if (look.night > 0f) Box(Modifier.size(th, h).graphicsLayer { alpha = 1 - out(); translationY = -5.dp.toPx() * up }.drawBehind { if (lying < 0) fromAbove(look, BlendMode.SrcOver) else drawRect(Color.Black.copy(alpha = .16f * look.night)) })
        if (lying >= 0) Box(Modifier.size(th, h).graphicsLayer { alpha = 1 - out(); if (hangs(b)) scaleX = -1f }.background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = .62f), .10f to Color.Black.copy(alpha = .30f), .38f to Color.Black.copy(alpha = .07f), .56f to Color.Transparent, .84f to Color.Transparent, 1f to Color.Black.copy(alpha = .26f))))  // where it meets its neighbours
    }
    if (near && !gone) Canvas(Modifier.zIndex(-.1f).size(th, h)) {
        val now = k(); val o = part(now, 0f, .46f); val s = held(now)
        // its shadow on the row behind, which grows and softens as it comes forward
        if (o > 0f) s.shadow(drawContext.canvas.nativeCanvas, look.shadow.copy(alpha = .50f * o).toArgb(), 7.dp.toPx() * o, 10.dp.toPx() * o, (6 + 18 * o).dp.toPx(), 3.dp.toPx())
        s.draw(drawContext.canvas.nativeCanvas, (clear ?: spine)?.asAndroidBitmap(), front?.asAndroidBitmap(), b.color, warm.toArgb())
    }
    // what can be touched while it is out: all that the book covers on the screen
    if (near) Box(Modifier.wrapContentSize(Alignment.TopStart, true).then(if (on) Modifier.semantics { contentDescription = "Open ${b.title}" }.then(press) else Modifier.clearAndSetSemantics {}).size(cw, h).onGloballyPositioned { where[0] = it }.graphicsLayer {
        val q = held(k()).bounds(); transformOrigin = TransformOrigin(0f, 0f); scaleX = q.width / size.width; scaleY = q.height / size.height; translationX = q.left; translationY = q.top
    })
}

/** The back of a book in its row. It throws a little shade on the next one. */
@Composable
private fun Face(img: ImageBitmap?, w: Dp, h: Dp, b: Book, warm: Color, shade: Boolean) {
    val look = LocalLook.current
    Box(Modifier.size(w, h).drawBehind { if (shade) drawRect(Brush.horizontalGradient(listOf(look.shadow.copy(alpha = .45f), Color.Transparent), size.width, size.width + 9.dp.toPx()), Offset(size.width, size.height * .05f), Size(9.dp.toPx(), size.height * .95f)) }) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = if (warm == Color.White) null else ColorFilter.tint(warm, BlendMode.Modulate)) else Box(Modifier.fillMaxSize().background(Color(b.color)))
    }
}

/** A book that is being read, its cover to the room, with how far it has got. */
@Composable
private fun Opened(model: AppModel, e: Stands.Opened, S: Float, onHold: () -> Unit, onTake: (Offset, Offset) -> Unit) {
    val b = e.book; val look = LocalLook.current; val dens = LocalDensity.current; val hp = with(dens) { (e.h * S).dp.roundToPx() }; val wp = with(dens) { (e.w * S).dp.roundToPx() }
    val img = picture("${b.look}c$wp×$hp") { cover(b, wp, hp) }; val done = model.memory.progress[b.id] ?: 0f; val where = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // the reader sends the book back to this place, and it stays empty until the book is here
    DisposableEffect(b.id) { val at = { where[0]?.takeIf { it.isAttached }?.boundsInRoot() }; model.standing[b.id] = at; onDispose { if (model.standing[b.id] === at) model.standing.remove(b.id) } }
    var raised by remember { mutableStateOf(false) }; val up by animateFloatAsState(if (raised) 1f else 0f, spring(1f, 500f), label = "lift"); val tap = { model.open(b, where[0]?.takeIf { it.isAttached }?.boundsInRoot()) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (model.away && model.reading?.id == b.id) 0f else 1f }.onGloballyPositioned { where[0] = it }.holds(b.id, tap, onHold, { raised = it }, onTake).semantics(mergeDescendants = true) { role = Role.Button; onClick { tap(); true }; onLongClick("Change or move") { onHold(); true } }.graphicsLayer { translationY = -5.dp.toPx() * up }
        .drawBehind { softShadow(4.dp.toPx(), look.shadow, 12.dp.toPx(), 6.dp.toPx(), .5f) }) {
        if (img != null) Image(img, b.title, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = if (look.night > 0) ColorFilter.tint(lerp(Color.White, look.washed(look.lit(Color(0xFFE0BC98)), .22f), look.night), BlendMode.Modulate) else null)
        else Box(Modifier.fillMaxSize().background(Color(b.color)).semantics { contentDescription = b.title })
        if (look.night > 0f) Canvas(Modifier.fillMaxSize()) { fromAbove(look, BlendMode.SrcOver, .7f) }
        if (img != null) Mirrored(img, (e.h * S).dp)
        // a slip across the foot of the cover
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding((5 * S).dp).background(Color(0xD9101018), androidx.compose.foundation.shape.RoundedCornerShape((9 * S).dp)).padding(horizontal = (7 * S).dp, vertical = (5 * S).dp).semantics(mergeDescendants = true) { contentDescription = done(b, done) }, Arrangement.spacedBy((3 * S).dp)) {
            Words(if (done >= 1f) "Finished" else if (done <= 0f) "New" else "${(done * 100).roundToInt().coerceIn(1, 99)}%", (12 * S).coerceAtLeast(12f).sp, lines = 1, weight = FontWeight.SemiBold, color = Color.White)
            Canvas(Modifier.fillMaxWidth().height(4.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2); drawRoundRect(Color(0x40FFFFFF), cornerRadius = r); if (done > 0f) drawRoundRect(Brush.horizontalGradient(listOf(look.bar1, look.bar2)), size = Size(size.width * done.coerceIn(.06f, 1f), size.height), cornerRadius = r) }
        }
    }
}
