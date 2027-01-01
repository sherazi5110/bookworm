package app.bookworm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bookworm.AppModel
import app.bookworm.Held
import app.bookworm.data.Book
import kotlinx.coroutines.launch

/** What opens when something on a shelf is held. */
@Composable
fun HeldCard(model: AppModel, held: Held, room: Dp, onClose: () -> Unit) = when (held) {
    is Held.Volume -> { val b = model.book(held.id); if (b != null) BookCard(model, b, room, onClose) else LaunchedEffect(held) { onClose() } }
    is Held.Piece -> PieceCard(model, held.section, held.id, 0, room, onClose)
    is Held.Fresh -> { val b = model.book(held.id); if (b != null) FreshCard(model, b, held, room, onClose) else LaunchedEffect(held) { onClose() } }
    is Held.Space -> PieceCard(model, held.section, null, held.at, room, onClose)
}

@Composable
internal fun Sheet(room: Dp, wide: Dp, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.widthIn(max = wide).fillMaxWidth().heightIn(max = room).sheet(34.dp, LocalLook.current.panel, blur = 6.dp, depth = 46.dp).solid().padding(vertical = 22.dp), Arrangement.spacedBy(14.dp), content = content)

@Composable
internal fun Top(title: String, note: String, onClose: () -> Unit, lead: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    lead(); Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { Heading(title, 22.sp, lines = 3); if (note.isNotEmpty()) Words(note, 15.sp, color = LocalLook.current.soft, lines = 2) }
    RoundButton(Icons.close, "Close", tone = LocalLook.current.chip, onClick = onClose)
}

/** What can be done with a book: read it or hear it, and the rest in a few lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookCard(model: AppModel, b: Book, room: Dp, onClose: () -> Unit) {
    var moving by remember { mutableStateOf(false) }; var naming by remember { mutableStateOf<String?>(null) }; val look = LocalLook.current; val m = model.memory; val p = m.progress[b.id] ?: 0f; val over = b.id in m.finished
    Sheet(room, 460.dp) {
        Top(b.title, listOfNotNull(b.author.ifEmpty { null }, done(b, p)).joinToString(" · "), onClose) { Cover(b, 104.dp * b.widthMm / b.heightMm) }
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
            if (!moving) {
                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), Arrangement.spacedBy(10.dp)) {
                    PillButton(if (p > 0f && !over) "Read on" else "Read", Modifier.weight(1f), Icons.read) { onClose(); model.open(b) }
                    PillButton("Listen", Modifier.weight(1f), Icons.ears, main = false) { onClose(); model.goOn(b); model.show(b) }
                }
                Column {
                    Leads(Icons.info, "About this book") { onClose(); model.detail = b }
                    Leads(Icons.section, "Section", model.sectionNames[b.genre] ?: b.genre) { moving = true }
                    Leads(Icons.brush, "Edit cover") { onClose(); model.editing = b }
                    Leads(Icons.tick, if (over) "Mark as not finished" else "Mark as finished", arrow = false) { onClose(); model.finish(b, !over) }
                    Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(look.line))
                    Leads(Icons.bin, "Delete", arrow = false, color = look.title) { onClose(); model.discard(b) }
                }
            } else {
                Row(Modifier.heightIn(min = 48.dp).tap("Back") { moving = false }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Icon(Icons.back, size = 19.dp, width = 2.2f); Words("Move to a section", 17.sp, weight = FontWeight.Bold) }
                FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { model.sectionNames.forEach { (k, n) -> Flat(n, main = k == b.genre, radius = 24.dp) { if (k != b.genre) model.moveTo(b, k); onClose() } } }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp)) { if (b.id in m.homes) PillButton("Choose for me", Modifier.weight(1f), Icons.wand, false, 12.dp) { model.release(b); onClose() }; if (naming == null) PillButton("New section", Modifier.weight(1f), Icons.add, false, 12.dp) { naming = "" } }
                naming?.let { t -> Field("Name of the new section", t) { naming = it.take(28) }; MainButton("Move it there", Modifier.fillMaxWidth()) { val name = t.trim(); if (name.isNotEmpty()) { model.moveTo(b, model.sectionNames.entries.find { it.value.equals(name, true) }?.key ?: name); onClose() } } }
            }
        }
    }
}

/** A book was put on an empty shelf: what is the shelf for? */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FreshCard(model: AppModel, b: Book, h: Held.Fresh, room: Dp, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }; val used = remember { model.sections.map { it.key }.toSet() }; fun begin(n: String) { if (n.isNotBlank()) { model.beginShelf(n.trim(), b.id, h.shelf, h.from); onClose() } }
    Sheet(room, 520.dp) {
        Top("Name this shelf", "${b.title} will be its first book", onClose) { Cover(b, 64.dp) }
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), Arrangement.spacedBy(14.dp)) {
            Field("Name of the shelf", name) { name = it.take(28) }; MainButton("Put it there", Modifier.fillMaxWidth()) { begin(name) }
            val free = model.sectionNames.filterKeys { it !in used }.values.toList()
            if (free.isNotEmpty()) { Words("Or choose one", 17.sp, weight = FontWeight.SemiBold); FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { free.forEach { n -> Flat(n, radius = 24.dp) { begin(n) } } } }
        }
    }
}

/** Every ornament there is. Choosing one swaps the one that was held, or stands a new one on the empty place. */
@Composable
private fun PieceCard(model: AppModel, section: String, id: Int?, at: Int, room: Dp, onClose: () -> Unit) {
    val now = id?.let { i -> model.things(section).find { it.id == i } }; val kind = now?.let { THINGS[it.kind] }; var group by remember { mutableIntStateOf(kind?.let { ORNAMENTS_GROUPS.indexOf(it.group) } ?: 0) }; var more by remember { mutableStateOf(false) }
    Sheet(room, 620.dp) {
        Top(if (now == null) "Add an ornament" else if (more) "Add one beside it" else kind?.name ?: "Ornament", if (now == null || more) "It will stand where you held" else "Pick another to swap it", onClose) { if (kind != null && !more) Box(Modifier.size(64.dp), Alignment.Center) { Figure(kind, 1f, Modifier.fit(kind, 64.dp)) } }
        if (now != null && !more) Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                val n = model.standing(section)
                fun stand(k: Int) { val rest = model.things(section).filter { it.id != now.id }; val me = now.copy(at = k, gap = 0f); model.arrange(section, if (k == 0) listOf(me) + rest else rest + me); onClose() }
                Flat("Left", Modifier.weight(1f), radius = 24.dp) { stand(0) }; Flat("Middle", Modifier.weight(1f), radius = 24.dp) { stand(n / 2) }; Flat("Right", Modifier.weight(1f), radius = 24.dp) { stand(n) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Flat("Add another", Modifier.weight(1f), Icons.add, 24.dp) { more = true }; Flat("Remove", Modifier.weight(1f), Icons.bin, 24.dp) { model.removeThing(section, now.id); onClose() } }
        }
        Chips(ORNAMENTS_GROUPS, group, padding = 18.dp) { group = it }
        val own = ORNAMENTS_GROUPS[group] == "Figurines"; var busy by remember { mutableStateOf(false) }; var got by remember { mutableIntStateOf(0) }; val scope = rememberCoroutineScope(); fun choose(key: String, o: Ornament) { if (now == null) model.addThing(section, key, at) else if (more) model.addThing(section, key, now.at, now.id) else model.changeThing(section, now.id) { it.copy(kind = key, lit = it.lit && o.lights) }; onClose() }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { busy = true; val l = model.addOwn(u); busy = false; if (l.size == 1) THINGS[l[0]]?.let { choose(l[0], it) } else got = l.size } }
        if (own) Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(10.dp)) {
            Words(if (busy) "Cutting out the figures…" else if (got > 1) "$got figurines are ready. Tap one to put it on the shelf." else "Choose a picture of figures you like. A plain background is taken off, and each figure on the picture becomes an ornament of its own. They stay on this device.", 15.sp, color = LocalLook.current.soft)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { MainButton("Choose a picture", Modifier.weight(1f), Icons.picture) { if (!busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (kind?.file != null && !more) Flat("Delete this one", Modifier.weight(1f), Icons.bin, 24.dp) { model.dropOwn(now.kind); onClose() } }
        }
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Grid(THINGS.values.count { it.group == ORNAMENTS_GROUPS[group] }, 92.dp) { i ->
                val (key, o) = THINGS.entries.filter { it.value.group == ORNAMENTS_GROUPS[group] }[i]
                key(key) { Pick(o.name, !more && now?.kind == key, { choose(key, o) }) { Box(Modifier.size(76.dp), Alignment.BottomCenter) { Figure(o, 0f, Modifier.fit(o, 74.dp)) } } }
            }
        }
    }
}

/** As large as fits a square of [room], in its own shape. */
private fun Modifier.fit(o: Ornament, room: Dp): Modifier { val k = 1 / maxOf(o.w, o.h); return size(room * o.w * k, room * o.h * k) }
