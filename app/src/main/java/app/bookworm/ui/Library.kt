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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
private const val SIDE = 10f
private const val FLAT = .78f   // a book lying in a pile is drawn a little smaller, so that a pile holds more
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
    /** A book with its cover to the room, [cw] wide: one that is being read ([reading]), with how far it has got under it, or any other. */
    class Opened(val book: Book, w: Float, h: Float, val cw: Float, val reading: Boolean) : Stands("c" + book.id, w, h)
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
    s.key == "Continue" -> s.books.map { opened(it, s.note.toFloatOrNull() ?: 0f) }
    s.key == "Awards" -> { val n = ((view - if (view > 900) 330f else 20f) / 130).toInt().coerceIn(2, 12); model.memory.earned.keys.map { model.awards.all[it] }.sortedWith(compareByDescending { it.goal }).distinctBy { it.set }.take(n).map { Stands.Prize(it, true) }.ifEmpty { listOf(0, 400, 200, 500, 300, 850).take(n).map { Stands.Prize(model.awards.all[it], false) } } }
    s.books.isEmpty() -> if (model.books.isNotEmpty()) emptyList() else listOf(Stands.Start("Your books will stand here. Bring in the first ones with “Add books”.", (view - SIDE * 2).coerceAtMost(560f)))
    s.covers -> s.books.map { faced(it) }
    else -> piled(s.books.map { Stands.Volume(it, thick(it), tall(it)) }, view - SIDE * 2, s.books.size >= 9)
}
/** How much of a shelf a book needs. */
fun takes(b: Book, covers: Boolean) = if (covers) faced(b).w + 14 else (thick(b) + 1) * .88f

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
    val scope = rememberCoroutineScope(); val dens = LocalDensity.current; val set = model.memory.settings; val side = if (wide) 32.dp else 20.dp; val room = width - side * 2
    val first = (if (low) 118f else if (wide) 160f else 148f) / FACE; val S = (if (low) 104f else if (wide) 142f else if (set.spines) 134f else 108f) / FACE; val view = room.value / S
    val choices = model.choices; val key = model.choice.takeIf { k -> choices.any { it.first == k } } ?: "All"; val covers = !set.spines
    val rows = remember(model.memory, model.books.size, key, view, covers) { model.shelve(key, view, covers) { takes(it, covers) } }; val most = if (wide) 3 else 5; val some = if (model.full || rows.size <= most + 1) rows else rows.take(most)
    val recent = remember(model.memory, model.books.size) { model.sections.find { it.key == "Continue" } }; val prizes = remember(model.memory, view) { model.sections.first { it.key == "Awards" } }
    val list = rememberLazyListState(model.down.first, model.down.second); LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { model.down = it } }; Steady(list)
    // ---- the books being read, which slide sideways ----
    val u1 = first * dens.density; val cell = if (wide) 140f else 118f; val open = remember(recent, first, cell) { recent?.let { Section(it.key, it.name, "${cell / first}", it.books, it.things.takeIf { model.memory.things.containsKey("Continue") }.orEmpty()) } }
    val card = set.today && (recent != null || model.memory.days.isNotEmpty()); val beside = card && wide && recent != null && room > 760.dp; val w1 = if (beside) room - 252.dp else if (wide) room else width; val lead = if (wide) 0f else 12f / first; val view1 = w1.value / first
    val long = remember(open, view1) { open?.let { maxOf(view1 - lead * 2, Lineup.fit(standing(model, it, view1), it.things, view1).end + SIDE) } ?: 0f }
    val wall = remember { Along(model.along * u1) }; val end = (long + lead * 2 - view1) * u1; Steady(wall.state); SideEffect { wall.end = end; if (wall.at > end) wall.at = maxOf(end, 0f) }; LaunchedEffect(u1) { snapshotFlow { wall.at }.collect { model.along = it / u1 } }; val still = remember { Along(0f) }
    val carry = remember { Carry(scope) }  // a book or an ornament in the hand
    // a book that has just been read moves to the front of the first shelf: that shelf comes back into view
    val newest = model.memory.recent.firstOrNull(); var known by remember { mutableStateOf(newest) }
    LaunchedEffect(newest) { if (newest != known && model.carried) { known = newest; model.carried = false } else if (newest != known) { known = newest; wall.at = 0f; list.scrollToItem(0) } }
    LaunchedEffect(Unit) { delay(1800); model.sortNew() }
    var popped by remember { mutableStateOf<String?>(null) }; BackHandler(popped != null) { popped = null }; val far = with(dens) { height.toPx() }; fun depth() = list.firstVisibleItemIndex * 200f * dens.density + list.firstVisibleItemScrollOffset
    LaunchedEffect(Unit) { var from = 0f; snapshotFlow { popped to depth() }.collect { (p, x) -> if (p == null) from = x else if (abs(x - from) > far * .6f) popped = null } }
    // a book that is out of its row, and those being read, get their pages ready before they are opened
    val cut = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(); val soon = remember(popped, model.held, model.memory.recent) { (listOfNotNull(popped?.substringAfter('|'), (model.held as? Held.Volume)?.id) + model.memory.recent.take(3)).distinct().mapNotNull(model::book) }
    val styles = soon.map { it to app.bookworm.reader.pageStyle(model, it, width, height, cut, 0.dp) }; LaunchedEffect(styles.map { it.first.id to it.second }, model.reading == null) { if (model.reading == null) model.prepare(styles, if (popped != null || model.held != null) 0 else 2500) }
    LaunchedEffect(model.reading) { if (model.reading != null) { if (model.away) delay(COVERED) else snapshotFlow { model.away }.first { it }; popped = null } }  // a book that was opened goes back to its place while nobody sees it
    // ---- held against the edge of the screen, the library moves along ----
    val zone = with(dens) { 84.dp.toPx() }; val head = with(dens) { top.toPx() }; val foot = with(dens) { bottom.toPx() }
    LaunchedEffect(carry.load) { if (carry.load != null) { popped = null; snapshotFlow { if (carry.fell) 0 else if (carry.at.y < head + zone * .6f) -1 else if (carry.at.y > far - foot - zone * .6f) 1 else 0 }.collectLatest { d -> if (d != 0) { delay(260); while (true) { if (list.scrollBy(d * zone * .11f) == 0f) break; withFrameNanos { }; carry.look() } } } } }
    val places = remember { HashMap<String, LayoutCoordinates>() }; val begin = carry.load?.book != null && !carry.fell; val offers = if (begin) choices + ("+" to "New section") else choices
    SideEffect { carry.rows.keys.removeAll { it.startsWith("chip:") }; if (begin) offers.forEach { (k, _) -> if (k != "All" && k != "Done") carry.rows["chip:$k"] = object : Berth {
        override fun rect() = places[k]?.takeIf { it.isAttached }?.let { Rect(it.localToRoot(Offset.Zero), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        override fun takes(l: Load) = l.book != null; override fun without(id: Int) = emptyList<Thing>()
        override fun put(l: Load, x: Float): Boolean { val b = l.book ?: return false; model.carried = true; if (k == "+") model.held = Held.Fresh(b.id, "new", l.from) else if (k != b.genre) model.moveTo(b, k); return true }
    } } }
    fun rowHigh(foot: Dp, S: Float, tall: Float = TALL) = (tall * S).dp + foot
    val FOOT = if (low) 34.dp else 44.dp; val tallest = if (covers) FACE + 9 else TALL; val rowH = rowHigh(FOOT, S, tallest)
    Box(Modifier.fillMaxSize().carries(carry)) {
        LazyColumn(Modifier.fillMaxSize().padding(top = top), list, PaddingValues(bottom = bottom + 16.dp), userScrollEnabled = carry.load == null) {
            if (open != null) item("Continue") {
                Part("Continue reading", Modifier.padding(horizontal = side).padding(top = if (wide) 6.dp else 12.dp, bottom = 10.dp))
                Row(Modifier.padding(horizontal = if (wide) side else 0.dp), Arrangement.spacedBy(26.dp), Alignment.Top) {
                    val footed = 76.dp; val high = (FACE * first).dp + 6.dp + footed
                    Box(Modifier.width(w1).height(high).graphicsLayer { clip = true; shape = Tower }.scrollable(wall.state, Orientation.Horizontal, enabled = carry.load == null)) {
                        ShelfGlass(first, w1, high, footed.value / first, !wide)
                        ShelfRow(model, open, first, w1, high, footed.value / first, wall, lead, long, popped, carry) { popped = it }
                    }
                    if (beside) Today(model, false, Modifier.width(226.dp).padding(top = 4.dp))
                }
            }
            if (card && !beside) item("Today") { Today(model, true, Modifier.padding(horizontal = side).padding(top = if (open == null) 12.dp else 4.dp, bottom = 6.dp).fillMaxWidth()) }
            item("Head") {
                val look = LocalLook.current; val names = offers.map { it.second }; val now = offers.indexOfFirst { it.first == key }
                val chips: @Composable (Modifier, Dp) -> Unit = { m, pad -> Chips(names, now, m, pad, { i -> val k = offers[i].first; val on = carry.over == "chip:$k"; Modifier.onGloballyPositioned { places[k] = it }.graphicsLayer { scaleX = if (on) 1.1f else 1f; scaleY = scaleX }.drawBehind { if (on) drawRoundRect(look.button, Offset(-3.dp.toPx(), -3.dp.toPx()), Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(size.height)) } }) { i -> if (offers[i].first != "+") { model.choice = offers[i].first; model.full = false } } }
                val views: @Composable () -> Unit = { Segments(listOf("Show covers", "Show spines"), if (covers) 0 else 1, Modifier.width(104.dp), icons = listOf(Icons.covers, Icons.spines)) { i -> popped = null; model.settings { it.copy(spines = i == 1) } } }
                Column(Modifier.padding(top = if (wide) 2.dp else 10.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.padding(horizontal = side).fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Part("All books"); if (wide) chips(Modifier.weight(1f), 0.dp) else Spacer(Modifier.weight(1f)); if (model.books.isNotEmpty()) views() }
                    if (!wide && choices.size > 2 || !wide && begin) chips(Modifier, side)
                }
            }
            items(some.size, { some[it].key }) { i -> val s = some[i]
                Box(Modifier.zIndex(if (popped?.startsWith(s.key + "|") == true) 1f else 0f).padding(horizontal = side).height(rowH)) { ShelfGlass(S, room, rowH, FOOT.value / S, false); ShelfRow(model, s, S, room, rowH, FOOT.value / S, still, 0f, view, popped, carry) { popped = it } }
            }
            if (some.size < rows.size) item("More") { Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), Alignment.Center) { PillButton("Show all ${model.chosen(key).size} books", main = false, high = 46.dp) { model.full = true } } }
            item("Prizes") {
                Row(Modifier.padding(horizontal = side).fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Part("Your awards"); Words("${model.memory.earned.size} of 1,000" + if (wide) " won" else "", 15.sp, Modifier.weight(1f), LocalLook.current.soft, lines = 1)
                    Row(Modifier.heightIn(min = 44.dp).tap("See all awards") { model.tab = Tab.Awards }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Words("See all", 15.sp, color = LocalLook.current.title, weight = FontWeight.Bold, lines = 1); Icon(Icons.ahead, color = LocalLook.current.title, size = 16.dp, width = 2.2f) }
                }
                val A = if (wide) .80f else .66f; val va = room.value / A; val high = rowHigh(FOOT, A, 146f)
                Box(Modifier.padding(horizontal = side).height(high)) { ShelfGlass(A, room, high, FOOT.value / A, false); ShelfRow(model, Section(prizes.key, prizes.name, prizes.note, emptyList(), if (set.plants == 2) emptyList() else prizes.things), A, room, high, FOOT.value / A, still, 0f, va, popped, carry) { popped = it } }
            }
        }
        InHand(carry, if (carry.load?.from == "Continue") first else if (carry.load?.from == "Awards") (if (wide) .80f else .66f) else S)
    }
}

/** How long was read today, and how long it takes to reach the goal or the next award. */
@Composable
fun Today(model: AppModel, slim: Boolean, modifier: Modifier = Modifier) {
    val m = model.memory; val look = LocalLook.current; val day = (m.days[java.time.LocalDate.now().toEpochDay()]?.seconds ?: 0) / 60; val own = m.settings.goal; val goal = if (own > 0) own else model.awards.inSet(0).firstOrNull { it.n !in m.earned }?.goal ?: 60; val left = goal - day; val part = day / goal.toFloat()
    val note = if (left <= 0) "You have reached your goal for today." else if (own > 0) "$left more ${if (left == 1) "minute" else "minutes"} to your goal for today." else "$left more ${if (left == 1) "minute wins" else "minutes win"} your next award."
    if (slim) Column(modifier.sheet(26.dp).padding(20.dp, 15.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) { Heading("$day", 28.sp, color = look.text); Words("of $goal min today", 15.sp, Modifier.weight(1f).padding(start = 8.dp, bottom = 3.dp), look.soft); Words(if (left <= 0) "Done" else "$left to go", 15.sp, Modifier.padding(bottom = 3.dp), weight = FontWeight.Bold) }; Bar(part)
    } else Column(modifier.sheet(30.dp).padding(22.dp, 20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.target, size = 20.dp, width = 2f); Words("Today", 15.sp, weight = FontWeight.Bold) }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) { Heading("$day", 40.sp, color = look.text); Words(" of $goal min", 17.sp, Modifier.padding(bottom = 5.dp), look.soft, FontWeight.SemiBold, lines = 1) }
        Box(Modifier.padding(top = 14.dp, bottom = 12.dp)) { Bar(part) }; Words(note, 14.sp, color = look.soft)
    }
}

/** As wide as the screen, but open above and below: a book drawn out of the top shelf is taller than its shelf. */
private val Tower = androidx.compose.foundation.shape.GenericShape { size, _ -> addRect(Rect(0f, -size.height, size.width, size.height * 2)) }

/** The glass of one shelf. It looks the same all along, so it stays where it is while everything on it slides by. */
@Composable
private fun ShelfGlass(S: Float, width: Dp, rowH: Dp, foot: Float, over: Boolean) {
    val look = LocalLook.current; val u = S * LocalDensity.current.density; val glass = rowH - (foot * S).dp; val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }; val up = 80.dp
    Canvas(Modifier.offset(y = glass - up).wrapContentSize(Alignment.TopStart, true).size(width, up + 120.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { thinShelf(up.toPx(), u, look, p, size.width / u, if (over) -10f else 0f, 88.dp.toPx() / u) }
}

@Composable
private fun ShelfRow(model: AppModel, s: Section, S: Float, width: Dp, rowH: Dp, foot: Float, wall: Along, start: Float, long: Float, popped: String?, carry: Carry, onPop: (String?) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val dens = LocalDensity.current; val u = S * dens.density; val view = width.value / S; val GLASS = rowH.value / S - foot
    fun d(n: Float) = (n * S).dp
    val got = model.memory.earned; val fixed = remember(s.books, s.covers, s.note, model.books.isEmpty(), got, s.key, view) { standing(model, s, view) }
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
        if (o != null) Lineup(fixed, o) else if (p != null && b != null) Lineup.fit(bare.take(p.i) + (if (s.key == "Continue") opened(b, s.note.toFloatOrNull() ?: 0f).let { Stands.Slot(it.w, it.h) } else if (s.covers) faced(b).let { Stands.Slot(it.w, it.h) } else Stands.Slot(thick(b), tall(b))) + bare.drop(p.i), p.after(loose), view) else Lineup.fit(bare, loose, view)
    }
    val berth = rememberUpdatedState(object : Berth {
        override fun rect() = here[0]?.takeIf { it.isAttached }?.let { Rect(it.localToRoot(Offset.Zero) - Offset(off(), 0f), Size(long * u, it.size.height.toFloat())) }
        override fun takes(l: Load) = if (l.book != null) s.key != "Awards" && s.books.isNotEmpty() else l.from == s.key || Lineup.fit(fixed, s.things, view).holds(THINGS.getValue(l.thing!!.kind).w, view)
        override fun without(id: Int) = Lineup.fit(fixed, s.things, view).let { r -> val l = r.without(id); l + s.things.filter { t -> t.id != id && l.none { it.id == t.id } } }
        override fun put(l: Load, x: Float): Boolean {
            val b = l.book; val t = l.thing
            if (b != null) {
                if (s.key == "Awards") { model.message = "This shelf is for your awards."; return false }
                val p = spotAt(bare, loose, view, along(x)); val others = s.books.filter { it.id != b.id }; val i = s.books.indexOfFirst { it.id == b.id }; val n = Lineup(bare, emptyList()).before[p.i].let { if (lone == null && i in 0 until it) it - 1 else it }
                model.stand(b.id, l.from, s.key, others.getOrNull(n - 1)?.id, others.getOrNull(n)?.id, if (lone == null && i >= 0) null else p.after(loose)); carry.landed = s.key; return true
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
        if (!gone) Box(Modifier.graphicsLayer { translationX = -off() }.wrapContentSize(Alignment.TopStart, true).size(d(long), rowH).semantics { heading(); contentDescription = "${s.name}, ${if (s.key == "Continue") "Tap a book to carry on" else s.note}" }
            .pointerInput(s.key, u, fixed, view) { val spot = { p: Offset -> val x = p.x / u; val r = currentRow(model, s.key, fixed, view); r.before[r.fixed.count { f -> r.at.getValue(f.key) + f.w / 2 < x }] }; detectTapGestures(onLongPress = { if (currentRow(model, s.key, fixed, view).end + 60 > view - SIDE) model.message = "This shelf is full. Ornaments come back when there is room." else model.held = Held.Space(s.key, spot(it)) }) { onPop(null) } }) {
            if (under > 0f) Canvas(Modifier.zIndex(-1f).fillMaxSize()) { val y = GLASS * u; val up = 120 * u; drawRect(Brush.verticalGradient(listOf(Color.Transparent, look.pool.copy(alpha = .5f * under)), y - up, y), Offset(0f, y - up), Size(size.width, up)) }
            // the glass's front edge passes in front of everything that stands on it; only a book drawn out comes before it
            Box(Modifier.zIndex(.5f).offset(y = d(GLASS)).size(d(long), 5.dp).graphicsLayer { clip = true }) { Canvas(Modifier.graphicsLayer { translationX = off() }.wrapContentSize(Alignment.TopStart, true).size(width, 5.dp)) { thinEdge(0f, look) } }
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
                            Box(Modifier.zIndex(if (on) 5f else if (near) 4f else 0f).stand().seated(carry, carry.has(e.book, s.key))) { ShelfBook(e.book, d(e.w), d((e.h * e.book.widthMm / e.book.heightMm).coerceAtMost(200f)), d(e.h), (.98f / S).coerceIn(1.16f, 1.7f), on, near, { k.value }, { half -> val lo = off() + 14 * u + half - go * u; val hi = off() + (view - 14) * u - half - go * u; if (lo > hi) (lo + hi) / 2 else (e.w * u / 2).coerceIn(lo, hi) }, { onPop(null); model.held = Held.Volume(e.book.id) }, { o, f -> carry.take(if (on) Load(e.book, null, s.key, o, TURNED, TIPPED) else Load(e.book, null, s.key, o), f); onPop(null) }, gone = on && model.reading?.id == e.book.id, roof = Float.MAX_VALUE) { r -> if (on) model.open(e.book, r, true) else onPop(id) } } }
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
                                ShelfBook(v.book, d(v.w), d((v.h * v.book.widthMm / v.book.heightMm).coerceAtMost(200f)), d(v.h), (.98f / S).coerceIn(1.16f, 1.7f), on, near, { k.value }, { half -> val me = (go + own) * u; val lo = off() + 14 * u + half - me; val hi = off() + (view - 14) * u - half - me; if (lo > hi) (lo + hi) / 2 else (v.w * u / 2).coerceIn(lo, hi) }, { onPop(null); model.held = Held.Volume(v.book.id) }, { o, f -> carry.take(if (on) Load(v.book, null, s.key, o, TURNED, TIPPED) else Load(v.book, null, s.key, o, lying = if (hangs(v.book)) -1 else 1), f); onPop(null) }, i, on && model.reading?.id == v.book.id, Float.MAX_VALUE) { r -> if (on) model.open(v.book, r, true) else onPop(id) }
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
private const val FACE = 165f // how tall covers are
private fun across(b: Book) = (FACE * b.widthMm / b.heightMm).coerceIn(92f, 146f)
/** A book being read, in a place at least [cell] wide, so that there is room for its name under it. */
private fun opened(b: Book, cell: Float): Stands.Opened { val w = across(b); return Stands.Opened(b, maxOf(w, cell), FACE, w, true) }
private fun faced(b: Book): Stands.Opened { val w = across(b); return Stands.Opened(b, w, FACE, w, false) }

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

/** A book with its cover to the room. One that is being read has its name under the shelf, and how far it has got; a tap opens it. Any other shows what can be done with it. */
@Composable
private fun Opened(model: AppModel, e: Stands.Opened, S: Float, onHold: () -> Unit, onTake: (Offset, Offset) -> Unit) {
    val b = e.book; val look = LocalLook.current; val dens = LocalDensity.current; val hp = with(dens) { (e.h * S).dp.roundToPx() }; val wp = with(dens) { (e.cw * S).dp.roundToPx() }
    val img = picture("${b.look}c$wp×$hp") { cover(b, wp, hp) }; val done = model.memory.progress[b.id] ?: 0f; val where = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // the reader sends the book back to this place, and it stays empty until the book is here
    if (e.reading) DisposableEffect(b.id) { val at = { where[0]?.takeIf { it.isAttached }?.boundsInRoot() }; model.standing[b.id] = at; onDispose { if (model.standing[b.id] === at) model.standing.remove(b.id) } }
    var raised by remember { mutableStateOf(false) }; val up by animateFloatAsState(if (raised) 1f else 0f, spring(1f, 500f), label = "lift"); val tap = { if (e.reading) model.open(b, where[0]?.takeIf { it.isAttached }?.boundsInRoot()) else onHold() }
    Box(Modifier.fillMaxSize().holds(b.id, tap, onHold, { raised = it }, onTake).semantics(mergeDescendants = true) { role = Role.Button; contentDescription = if (e.reading) "${b.title}, ${done(b, done)}" else "${b.title}, options"; onClick { tap(); true }; onLongClick("Change or move") { onHold(); true } }) {
        Box(Modifier.size((e.cw * S).dp, (e.h * S).dp).graphicsLayer { alpha = if (e.reading && model.away && model.reading?.id == b.id) 0f else 1f }.onGloballyPositioned { where[0] = it }.graphicsLayer { translationY = -5.dp.toPx() * up }.drawBehind { softShadow(4.dp.toPx(), look.shadow, 10.dp.toPx(), 5.dp.toPx(), .42f) }) {
            val skin = Modifier.fillMaxSize().graphicsLayer { clip = true; shape = COVER }
            if (img != null) Image(img, null, skin, contentScale = ContentScale.FillBounds, colorFilter = if (look.night > 0) ColorFilter.tint(lerp(Color.White, Color(0xFFD6D2D6), look.night), BlendMode.Modulate) else null)
            else Box(skin.background(Color(b.color)))
            if (img != null && !e.reading) Mirrored(img, (e.h * S).dp)
        }
        // a layer of its own: these words stand below their place, where Android would leave out a title that is cut short
        if (e.reading) Column(Modifier.offset(y = (e.h * S).dp + 14.dp).wrapContentHeight(Alignment.Top, true).width((e.w * S).dp - 4.dp).graphicsLayer { }, Arrangement.spacedBy(4.dp)) {
            Words(b.title, 15.sp, Modifier.fillMaxWidth(), weight = FontWeight.Bold, lines = 1, height = 1.2.em)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.weight(1f)) { Bar(done, 5.dp) }; Words(if (done >= 1f) "Finished" else if (done <= 0f) "New" else "${(done * 100).roundToInt().coerceIn(1, 99)}%", 14.sp, color = look.soft, lines = 1) }
        }
    }
}
private val COVER = androidx.compose.foundation.shape.RoundedCornerShape(4.dp, 6.dp, 6.dp, 4.dp)
