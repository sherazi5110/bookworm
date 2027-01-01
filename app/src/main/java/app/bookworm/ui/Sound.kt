package app.bookworm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.data.Book
import app.bookworm.voice.*
import java.util.Locale
import kotlin.math.roundToInt

private fun mb(bytes: Long) = if (bytes >= 1_000_000_000) String.format(Locale.US, "%.1f GB", bytes / 1e9) else "${(bytes / 1e6).roundToInt().coerceAtLeast(1)} MB"

/** Something between two ends, set by sliding. It settles on whole [steps]. */
@Composable
fun Slide(name: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, shown: (Float) -> String, onChange: (Float) -> Unit) {
    val look = LocalLook.current; var held by remember { mutableStateOf<Float?>(null) }; val change by rememberUpdatedState(onChange); val span = range.endInclusive - range.start; val now = held ?: value
    fun near(q: Float) = range.start + (q.coerceIn(0f, 1f) * steps).roundToInt() / steps.toFloat() * span
    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Words(name, 17.sp, weight = FontWeight.SemiBold); Words(shown(now), 16.sp, weight = FontWeight.SemiBold, color = look.title) }
        Canvas(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = name; stateDescription = shown(now); progressBarRangeInfo = ProgressBarRangeInfo(now, range, steps - 1); setProgress { change(near((it - range.start) / span)); true } }.pointerInput(range, steps) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); val r = 12.dp.toPx()
                fun f(x: Float) = near((x - r) / (size.width - 2 * r))
                held = f(d.position.x)
                while (true) { val c = awaitPointerEvent().changes.first(); c.consume(); held = f(c.position.x); if (!c.pressed) break }
                held?.let(change); held = null
            }
        }) {
            val q = ((now - range.start) / span).coerceIn(0f, 1f); val y = size.height / 2; val t = 8.dp.toPx(); val r = 12.dp.toPx(); val x = r + q * (size.width - 2 * r)
            drawRoundRect(look.track, Offset(0f, y - t / 2), Size(size.width, t), CornerRadius(t)); drawRoundRect(Brush.horizontalGradient(listOf(look.bar1, look.bar2)), Offset(0f, y - t / 2), Size(x, t), CornerRadius(t))
            drawCircle(Color.Black.copy(alpha = .15f), r + 1.5.dp.toPx(), Offset(x, y + 2.dp.toPx())); drawCircle(Color.White, r, Offset(x, y))
        }
    }
}

/** Voices that come together: what they are, how large, and the button that fetches or removes them. */
@Composable
private fun PackRow(model: AppModel, p: Pack, note: String = "", start: (@Composable () -> Unit)? = null) {
    val v = model.voices; val here = p.id in v.here; val coming = v.coming[p.id]; val look = LocalLook.current; var sure by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            start?.invoke()
            Column(Modifier.weight(1f)) {
                Words(p.name, 17.sp, weight = FontWeight.SemiBold)
                Words(if (coming != null) "${(coming * 100).roundToInt()}% of ${mb(p.bytes)}" else listOf(p.note, note, if (here) "on this device" else mb(v.size(p))).filter { it.isNotEmpty() }.joinToString(". "), 15.sp, color = look.soft)
            }
            if (coming != null) Flat("Stop") { v.stop(p) } else if (here) RoundButton(Icons.bin, "Remove ${p.name}", onGlass = false) { sure = !sure } else Flat("Download", icon = Icons.down, main = true) { v.get(p) }
        }
        if (coming != null) Bar(coming)
        if (sure && here) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Words("Remove and free ${mb(p.bytes)}?", 15.sp, Modifier.weight(1f)); Flat("Keep") { sure = false }; Flat("Remove", main = true) { sure = false; if (model.narrator.voice?.pack == p.id) model.narrator.pause(); v.remove(p) } }
    }
}

@Composable
private fun VoiceRow(model: AppModel, v: Voice, lang: String) {
    val n = model.narrator; val look = LocalLook.current; val on = (model.memory.settings.voices[lang]?.takeIf { id -> id == DEVICE || id == FAR && model.memory.settings.farBase.isNotEmpty() || VOICES.any { it.id == id && model.voices.has(it) } } ?: n.best(lang)?.id) == v.id; val trying = n.trying == v.id
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(22.dp)).background(if (on) look.bar1.copy(alpha = if (look.isNight) .26f else .16f) else Color.Transparent).tap("${v.name}, ${v.note}") { model.pickVoice(lang, v.id) }.semantics { selected = on }.padding(start = 6.dp, end = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        RoundButton(if (trying) Icons.pause else Icons.play, if (trying) "Stop" else "Hear ${v.name}", Modifier.clip(CircleShape).background(look.chip), onGlass = false) { n.tryOut(v, lang) }
        Column(Modifier.weight(1f)) { Words(v.name, 17.sp, weight = FontWeight.SemiBold); Words(v.note, 15.sp, color = look.soft) }
        if (on) Icon(Icons.tick, color = look.bar1, width = 2.4f)
    }
}

/** Everyone who can read [lang], and what there is to download for it. */
@Composable
fun VoicePicker(model: AppModel, lang: String) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    val packs = PACKS.filter { lang in it.langs }
    for (p in packs) key(p.id) { PackRow(model, p); if (p.id in model.voices.here) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) { VOICES.filter { it.pack == p.id && lang in it.langs }.forEach { VoiceRow(model, it, lang) } } }
    model.voices.problem?.let { Words(it, 15.sp, weight = FontWeight.SemiBold) }
    if (model.memory.settings.farBase.isNotEmpty()) VoiceRow(model, FAR_VOICE, lang)
    VoiceRow(model, DEVICE_VOICE, lang)
}

/** The music of a book in a word or two. */
fun tuneName(model: AppModel, book: Book): String { val pick = model.memory.tunes[book.id] ?: model.memory.settings.music; return when { pick == Narrator.NONE -> "Off"; pick.startsWith("content:") -> "Your own"; pick == Narrator.AUTO -> "Suits the book"; else -> Mood.named(pick)?.label ?: "Suits the book" } }

/** What plays behind the voice. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicPicker(model: AppModel, book: Book?) {
    val n = model.narrator; val s = model.memory.settings; val pick = book?.let { model.memory.tunes[it.id] } ?: s.music; val own = pick.startsWith("content:")
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) model.ownMusic(book, u) }
    fun choose(k: String) { model.pickMusic(book, k); if (book == null) Mood.named(k)?.let { n.tryTune(it) } ?: n.hushTune() }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            Flat("Suits the book", main = pick == Narrator.AUTO) { choose(Narrator.AUTO) }
            Mood.entries.filter { it.pieces.isNotEmpty() || "music-${it.name}" in model.voices.here || pick == it.name }.forEach { m -> Flat(m.label, main = pick == m.name) { choose(m.name) } }
            Flat("My own", icon = Icons.file, main = own) { file.launch(arrayOf("audio/*", "application/ogg")) }
            Flat("No music", main = pick == Narrator.NONE) { choose(Narrator.NONE) }
        }
        Words(when { pick == Narrator.NONE -> "Only the voice."; own -> "Your own music, over and over."; pick == Narrator.AUTO -> if (book != null && n.book?.id == book.id) "${n.mood.label} for this book: ${n.mood.note.replaceFirstChar { it.lowercase() }}." else "Horror for a ghost story, a calm piano for poems. Bookworm looks at the shelf, the title and the words."; else -> Mood.named(pick)?.let { m -> m.note + if ("music-${m.name}" in model.voices.here) ", ${TRACKS[m].orEmpty().size + m.pieces.size} pieces." else "." }.orEmpty() }, 15.sp, color = LocalLook.current.soft)
    }
}

@Composable fun MusicLevel(model: AppModel) = Slide("Music volume", model.memory.settings.level, 0f..1f, 20, { "${(it * 100).roundToInt()}%" }) { v -> model.settings { it.copy(level = v) }; model.narrator.music.level = v }
@Composable fun PaceSlide(model: AppModel) = Slide("Speed", model.memory.settings.pace, .6f..1.6f, 20, { "${String.format(Locale.US, "%.2f", it).trimEnd('0').trimEnd('.')}×" }) { v -> model.settings { it.copy(pace = v) }; model.narrator.paced() }

/** How loud the narrator is, beside the music. */
@Composable fun VoiceLevel(model: AppModel) = Slide("Voice volume", model.memory.settings.loud, .1f..1f, 18, { "${(it * 100).roundToInt()}%" }) { v -> model.settings { it.copy(loud = v) }; model.narrator.paced() }

/** The rain, the fire, the knock at the door. */
@Composable
fun SceneChoices(model: AppModel, lang: String) {
    val s = model.memory.settings; val n = model.narrator
    Choice("Sounds of the story", "Rain, wind, fire, horses, footsteps, a knock at the door", s.scenes) { on -> model.settings { it.copy(scenes = on) }; n.staged() }
    if (s.scenes) { Slide("Sound volume", s.stir, .1f..1f, 18, { "${(it * 100).roundToInt()}%" }) { v -> model.settings { it.copy(stir = v) }; n.staged() }; if (!n.playing) Flat("Hear an example") { n.tryScene() } }
    Words(if (app.bookworm.voice.Director.knows(lang)) "The narrator notices what happens in each sentence. Only what really happens is heard, so a quiet chapter stays quiet." else "For now the narrator understands scenes only in English books.", 15.sp, color = LocalLook.current.soft)
    if (s.scenes) SoundList(model)
}

/** Everything there is to hear, by kind: each kind can be turned off, and each sound tried. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundList(model: AppModel) {
    val s = model.memory.settings; val n = model.narrator; var open by remember { mutableStateOf<String?>(null) }; val kinds = app.bookworm.voice.Sounds.KINDS
    Words("${kinds.sumOf { it.all.size }} sounds", 17.sp, weight = FontWeight.SemiBold)
    for (k in kinds) {
        val on = k.key !in s.mute; fun set(v: Boolean) { model.settings { it.copy(mute = if (v) it.mute - k.key else it.mute + k.key) }; n.staged() }
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Words(k.name, 17.sp, Modifier.weight(1f), weight = FontWeight.SemiBold); if (!n.playing) Flat(if (open == k.key) "Close" else "Hear ${k.all.size}") { open = if (open == k.key) null else k.key }; NightSwitch(on, k.name, plain = true) { v -> set(v) } }
        if (open == k.key && !n.playing) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for ((id, name) in k.all) Flat(name) { n.hear(id) } }
    }
}

/** One set of choices for a book that is being read aloud. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListenPart(model: AppModel, book: Book, name: String) {
    val n = model.narrator; val look = LocalLook.current
    when (name) {
        "Voice" -> { val lang = n.lang; val mine = VOICES.filter { lang in it.langs && model.voices.has(it) }; mine.forEach { VoiceRow(model, it, lang) }; if (mine.isEmpty()) VoiceRow(model, DEVICE_VOICE, lang); VoiceLevel(model); Tongue(model, book); Words("More voices are in Settings, Listening.", 15.sp, color = look.soft) }
        "Who speaks" -> Speakers(model)
        "Speed" -> { PaceSlide(model); FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { listOf(.75f to "Slow", 1f to "Natural", 1.25f to "Quick", 1.5f to "Fast").forEach { (v, t) -> Flat(t, main = model.memory.settings.pace == v) { model.settings { it.copy(pace = v) }; n.paced() } } }; RestSlide(model) }
        "Music" -> { MusicPicker(model, book); MusicLevel(model); Words("Whole albums to download are in Settings, Listening.", 15.sp, color = look.soft) }
        "Sounds" -> SceneChoices(model, n.lang)
        "Subtitles" -> SubtitleChoices(model, n.lang)
        "Skip" -> LeftOut(model, book)
        "Timer" -> FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            val t = n.sleep; val now = android.os.SystemClock.elapsedRealtime(); Words(if (t == null) "Fall silent after a while." else if (t == Narrator.CHAPTER) "Silent at the end of this chapter." else "Silent in ${((t - now) / 60_000f).roundToInt().coerceAtLeast(1)} minutes.", 16.sp, Modifier.fillMaxWidth())
            listOf(10, 15, 20, 30, 45, 60).forEach { m -> Flat("$m min") { n.sleep = android.os.SystemClock.elapsedRealtime() + m * 60_000L } }
            Flat("End of chapter", main = t == Narrator.CHAPTER) { n.sleep = Narrator.CHAPTER }; if (t != null) Flat("Off") { n.sleep = null }
        }
    }
}

/** Everyone who has spoken so far in a comic, each with a voice that can be changed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Speakers(model: AppModel) {
    val n = model.narrator; val look = LocalLook.current; val cast = n.cast ?: return; val met = n.met; val there = remember(met, n.voice) { n.company() }; val v = n.voice ?: return; var open by remember { mutableStateOf<Int?>(null) }
    Words("Captions are read by ${v.name}. Tap someone to give them another voice.", 16.sp)
    val roles = remember(met) { cast.roles.filter { it.n > 0 }.sortedByDescending { it.n } }; if (roles.isEmpty()) Words("Nobody has spoken yet. They appear here as the comic is read.", 15.sp, color = look.soft)
    (roles.map { it.id } + UNSEEN).forEachIndexed { i, id -> key(id) {
        val r = roles.getOrNull(i); val name = r?.name?.ifEmpty { null } ?: if (r == null) "Someone out of the picture" else "Speaker ${id + 1}"; val now = remember(met, v, id) { cast.voice(id, v, there) }
        val face by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, id, met) { if (value == null && r != null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(cast.face(id).path)?.asImageBitmap() } }
        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(22.dp)).tap("$name, read by ${now.first.name}") { open = if (open == id) null else id }.padding(horizontal = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(look.chip), Alignment.Center) { face?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) } ?: Icon(Icons.speak, color = look.soft) }
            Column(Modifier.weight(1f)) { Words(name, 17.sp, weight = FontWeight.SemiBold); Words("${now.first.name}, ${now.first.note.replaceFirstChar { it.lowercase() }}", 15.sp, color = look.soft) }
            Words(if (open == id) "Done" else "Change", 15.sp, weight = FontWeight.SemiBold, color = look.title)
        }
        if (open == id) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { there.forEach { w -> Flat(w.name, main = w.id == now.first.id) { n.give(id, w.id) } }; if (cast.chosen(id) != null) Flat("Let Bookworm choose") { n.give(id, null) } }
    } }
}

/** What the narrator leaves unread, in every book. */
@Composable
private fun Unread(model: AppModel, book: Book?) {
    val s = model.memory.settings; fun set(f: (app.bookworm.data.Settings) -> app.bookworm.data.Settings) { model.settings(f); if (book != null && model.narrator.book?.id == book.id && model.narrator.need == null) model.narrator.changed() }
    Choice("Skip page numbers and titles", "The small print at the top and foot of each page", s.bare) { on -> set { it.copy(bare = on) } }
    Choice("Skip covers and contents", "Also the publisher’s page and the index", s.skim) { on -> set { it.copy(skim = on) } }
    Choice("Skip introductions", "Forewords and thanks, in books with chapters", s.skipBefore) { on -> set { it.copy(skipBefore = on) } }
}

/** Pages or chapters of this book that are not to be read aloud. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeftOut(model: AppModel, book: Book) {
    val n = model.narrator; val look = LocalLook.current; val drawn = book.format == app.bookworm.data.Format.PDF || book.format == app.bookworm.data.Format.CBZ; val l = model.memory.skips[book.id].orEmpty(); val names = if (n.book?.id == book.id) n.chapters else emptyList()
    if (drawn) {
        val now = n.now?.page?.takeIf { it >= 0 } ?: model.memory.heard[book.id] ?: 0
        Words("Pages to leave out", 17.sp, weight = FontWeight.SemiBold)
        var a by remember { mutableStateOf("1") }; var b by remember { mutableStateOf("") }; val from = a.toIntOrNull(); val to = b.toIntOrNull(); val good = from != null && to != null && from in 1..to && to <= book.pages && to - from + 1 < book.pages
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.Bottom) { Box(Modifier.weight(1f)) { Field("From page", a) { t -> a = t.filter(Char::isDigit).take(5) } }; Box(Modifier.weight(1f)) { Field("To page", b) { t -> b = t.filter(Char::isDigit).take(5) } } }
        MainButton("Skip these pages", Modifier.fillMaxWidth()) { if (good) { model.leaveOut(book, l + listOf(from!! - 1..to!! - 1)); a = "1"; b = "" } else model.message = "Choose pages between 1 and ${book.pages}." }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            if (now > 0) Flat("Begin the book at page ${now + 1}") { model.leaveOut(book, l + listOf(0..now - 1)) }
            if (now < book.pages - 1) Flat("Skip page ${now + 1}") { model.leaveOut(book, l + listOf(now..now)) }
        }
        if (l.isNotEmpty()) { Words("Left out now", 16.sp, color = look.soft); FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { l.forEach { r -> val t = if (r.first == r.last) "Page ${r.first + 1}" else "Pages ${r.first + 1} to ${r.last + 1}"; Flat(t, Modifier.semantics { contentDescription = "Read $t again" }, Icons.close) { model.leaveOut(book, l - listOf(r).toSet()) } } } }
    } else if (names.size > 1) {
        Words("Chapters to read", 17.sp, weight = FontWeight.SemiBold); var all by remember { mutableStateOf(false) }
        names.withIndex().take(if (all) 400 else 12).forEach { (i, t) -> val out = l.any { i in it }; Choice(t.ifBlank { "Part ${i + 1}" }, "", !out) { on -> val each = l.flatten().toSet(); model.leaveOut(book, (if (on) each - i else each + i).map { it..it }) } }
        if (names.size > 12) Flat(if (all) "Show fewer" else "All ${names.size} chapters") { all = !all }
    }
    Words("In every book", 17.sp, weight = FontWeight.SemiBold); Unread(model, book)
}

private val PARTS = listOf("Page", "Voice", "Music", "Speed", "Skip", "Timer")

/** The reader's controls while a book is being read aloud: all there is to press, on one sheet. [page] is what they show otherwise. */
@Composable
fun ListenPanel(model: AppModel, book: Book, onStage: (() -> Unit)?, page: @Composable () -> Unit) {
    val parts = if (book.comic) PARTS.take(2) + "Who speaks" + PARTS.drop(2) else PARTS
    val n = model.narrator; val look = LocalLook.current; var part by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Words(if (n.waiting) n.waits else if (n.playing) "Reading aloud" else "Paused", 16.sp, weight = FontWeight.SemiBold, lines = 1); Words(listOfNotNull(n.voice?.name, LANGUAGES[n.lang]).joinToString(", "), 15.sp, color = look.soft, lines = 1) }
            RoundButton(Icons.last, "Back a sentence", onGlass = false, fill = true) { n.skip(-1) }
            BigPlay(n.playing, 56.dp) { n.toggle() }
            RoundButton(Icons.following, "On a sentence", onGlass = false, fill = true) { n.skip(1) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { if (onStage != null) Flat("Narrator’s screen", Modifier.weight(1f), Icons.unfold, main = true, radius = 24.dp, onClick = onStage); Flat(if (onStage != null) "Stop" else "Stop reading aloud", if (onStage != null) Modifier else Modifier.fillMaxWidth(), icon = Icons.close, radius = 24.dp) { n.stop() } }
        Chips(parts, part) { part = it }
        if (part == 0) page() else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ListenPart(model, book, parts[part]) }
    }
}

/** What language a book is in, when the app has guessed wrong. */
@Composable
private fun Tongue(model: AppModel, book: Book) {
    var open by remember { mutableStateOf(false) }; val n = model.narrator
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Words("This book is in ${LANGUAGES[n.lang] ?: n.lang}", 16.sp, Modifier.weight(1f), weight = FontWeight.Medium); Flat(if (open) "Done" else "Change") { open = !open } }
    if (open) { val keys = LANGUAGES.keys.toList(); Chips(LANGUAGES.values.toList(), keys.indexOf(n.lang)) { model.speaks(book, keys[it]) } }
}

/** Something is missing before a book can be read aloud; it can be fetched here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeedCard(model: AppModel, room: Dp, onClose: () -> Unit) {
    val n = model.narrator; val need = n.need; var last by remember { mutableStateOf(need) }; if (need != null) last = need
    AnimatedVisibility(need != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
        androidx.activity.compose.BackHandler(need != null, onClose)
        Box(Modifier.fillMaxSize().background(LocalLook.current.scrim.copy(alpha = .30f)).tap("Close", onClose).padding(14.dp), Alignment.Center) {
            last?.let { w ->
                Column(Modifier.animateEnterExit(scaleIn(spring(1f, 500f), .9f), scaleOut(targetScale = .96f)).widthIn(max = 520.dp).fillMaxWidth().heightIn(max = room - 28.dp).sheet(34.dp, LocalLook.current.panel, blur = 6.dp, depth = 46.dp).solid().verticalScroll(rememberScrollState()).padding(22.dp), Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading(when (w) { is Need.AVoice -> "Choose a narrator"; is Need.Letters -> "These pages are pictures"; is Need.Comics -> "Reading comics aloud"; is Need.Tongue -> "What language is this book in?" }, 24.sp, Modifier.weight(1f)); RoundButton(Icons.close, "Close", Modifier.clip(CircleShape).background(LocalLook.current.chip), onGlass = false, onClick = onClose) }
                    if (w is Need.Tongue) { Words("Its pages are pictures, and neither the title nor the file name says. Bookworm asks once and remembers.", 16.sp); n.book?.let { b -> FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { LANGUAGES.forEach { (k, name) -> Flat(name) { model.speaks(b, k) } } } } }
                    else if (w is Need.AVoice) { Words("This book is in ${LANGUAGES[w.lang]}. A voice is downloaded once and then works without the internet. Reading starts when it has arrived.", 16.sp); VoicePicker(model, w.lang) }
                    else if (w is Need.Comics) { Words("Bookworm has to learn how to read comics first: to find the balloons, to read hand lettering, and to tell who is speaking. It is downloaded once and then works without the internet.", 16.sp); PackRow(model, COMIC); model.voices.problem?.let { Words(it, 15.sp, weight = FontWeight.SemiBold) } }
                    else { val p = LETTERS.firstOrNull { w.lang in it.langs } ?: LETTERS[0]; Words("To read them aloud, Bookworm has to learn the letters of ${LANGUAGES[w.lang] ?: "this language"} first. It is downloaded once and then works without the internet.", 16.sp); PackRow(model, p); model.voices.problem?.let { Words(it, 15.sp, weight = FontWeight.SemiBold) } }
                    if (w !is Need.Tongue) n.book?.let { b -> Tongue(model, b) }
                }
            }
        }
    }
}

/** The narrator in small: the cover, the words being said, and the buttons. Tapping it opens the narrator's own screen. */
@Composable
fun MiniPlayer(model: AppModel, book: Book, modifier: Modifier = Modifier, slim: Boolean = false, note: String? = null, onNote: () -> Unit = {}, onStage: () -> Unit) {
    val n = model.narrator; val look = LocalLook.current; val heard = rememberHeard(n, 6)
    BoxWithConstraints(modifier.widthIn(max = if (slim) 480.dp else 560.dp).fillMaxWidth()) {
        val wide = maxWidth > 440.dp; val high = if (slim) 50.dp else 66.dp
        Row(Modifier.fillMaxWidth().height(high).sheet(high / 2, look.panel.copy(alpha = if (look.isNight) .80f else .74f), blur = 7.dp, depth = 26.dp).solid().drawBehind {
            // how much of the book is over
            val q = (model.memory.progress[book.id] ?: 0f).coerceIn(0f, 1f); val y = size.height - 3.dp.toPx(); val x = 34.dp.toPx(); val w = size.width - 2 * x; val r = CornerRadius(2.dp.toPx()); drawRoundRect(look.track, Offset(x, y - 1.dp.toPx()), Size(w, 2.dp.toPx()), r); drawRoundRect(look.bar1, Offset(if (book.rtl) x + w * (1 - q) else x, y - 1.dp.toPx()), Size(w * q, 2.dp.toPx()), r)
        }.padding(start = 16.dp, end = 8.dp), Arrangement.spacedBy(if (wide) 4.dp else 0.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().tap(note ?: if (book.comic && slim) "Show everything there is to press" else "Open the narrator’s screen") { if (note != null) onNote() else onStage() }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Cover(book, ((if (slim) 32.dp else 44.dp) * book.widthMm / book.heightMm).coerceAtMost(40.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                    if (note != null) Words(note, 16.sp, weight = FontWeight.SemiBold, lines = 1)
                    else AnimatedContent(if (n.waiting) n.waits else if (!n.playing) "Paused" else heard.line?.cue?.text ?: "Reading aloud", transitionSpec = { fadeIn(tween(220, 60)) + slideInVertically(tween(240)) { it / 3 } togetherWith fadeOut(tween(110)) }, label = "words") { Words(it, 16.sp, Modifier.fillMaxWidth(), weight = FontWeight.SemiBold, lines = 1, font = if (app.bookworm.data.Script.arabic(it)) Type.serif else Type.figtree) }
                    if (!slim) Words(book.title, 14.sp, color = look.soft, lines = 1)
                }
            }
            if (wide) RoundButton(Icons.last, "Back a sentence", onGlass = false, fill = true) { n.skip(-1) }
            BigPlay(n.playing, if (slim) 40.dp else 48.dp) { n.toggle() }
            if (wide) RoundButton(Icons.following, "On a sentence", onGlass = false, fill = true) { n.skip(1) }
            RoundButton(Icons.close, "Stop reading aloud", onGlass = false) { n.stop() }
        }
    }
}

/** The same bar in the library, for a book that is being read aloud while its pages are closed. */
@Composable
fun NowReading(model: AppModel, modifier: Modifier) {
    val b = model.narrator.book; var last by remember { mutableStateOf(b) }; if (b != null) last = b
    AnimatedVisibility(b != null && model.reading == null && !model.stage, modifier, slideInVertically(spring(.8f, 300f)) { it * 2 } + fadeIn(), slideOutVertically { it * 2 } + fadeOut()) { last?.let { val a = model.book(it.id) ?: it; MiniPlayer(model, a) { model.show(a) } } }
}

@Composable private fun RestSlide(model: AppModel) = Slide("Pauses between sentences", model.memory.settings.rest, .4f..2f, 16, { if (it < .8f) "Short" else if (it <= 1.2f) "Natural" else "Long" }) { v -> model.settings { it.copy(rest = v) } }

/** All the kinds of music there are to fetch, each to be heard first or once it is here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MusicShelf(model: AppModel) {
    val v = model.voices; val n = model.narrator; val look = LocalLook.current; val missing = MUSIC.filter { it.id !in v.here && it.id !in v.coming }; var names by remember { mutableStateOf<String?>(null) }
    Words("Real recordings by composers who have given them away. Each kind is one download and then plays without the internet, one piece after another, behind any book it suits.", 16.sp)
    if (missing.isNotEmpty()) MainButton("Download all music, ${mb(missing.sumOf { v.size(it) })}", Modifier.fillMaxWidth(), Icons.down) { missing.forEach(v::get) }
    else if (v.coming.keys.any { it.startsWith("music-") }) Flat("Stop all", Modifier.fillMaxWidth(), radius = 24.dp) { MUSIC.forEach { if (it.id in v.coming) v.stop(it) } }
    for ((mood, tracks) in TRACKS) key(mood) {
        val p = MUSIC.first { it.id == "music-${mood.name}" }; val trying = n.tasting == mood; val can = p.id in v.here || mood.pieces.isNotEmpty()
        PackRow(model, p, "${tracks.size} pieces, ${tracks.sumOf { it.seconds } / 60} min") { if (can) RoundButton(if (trying) Icons.pause else Icons.play, if (trying) "Stop ${mood.label}" else "Hear ${mood.label}", Modifier.clip(CircleShape).background(look.chip), onGlass = false) { if (trying) n.hushTune() else n.tryTune(mood) } else Box(Modifier.size(48.dp), Alignment.Center) { Icon(Icons.music, color = look.soft) } }
        Box(Modifier.heightIn(min = 40.dp).tap("Pieces in ${mood.label}") { names = if (names == p.id) null else p.id }.padding(start = 60.dp), Alignment.CenterStart) { Words(if (names == p.id) "Hide the pieces" else "What is in it", 15.sp, color = look.title, weight = FontWeight.SemiBold) }
        if (names == p.id) Words(tracks.joinToString("\n") { "${it.title}, by ${it.by}" }, 15.sp, Modifier.padding(start = 60.dp), color = look.soft)
    }
    v.problem?.let { Words(it, 15.sp, weight = FontWeight.SemiBold) }
    Words("All from FreePD.com, dedicated to the public domain (CC0).", 14.sp, color = look.soft)
}

/** Every setting to do with being read to. */
fun narratorSettings(model: AppModel, lang: String, onLang: (String) -> Unit): List<@Composable () -> Unit> = listOf(
    {
        Card("Voices") {
            Words("Voices are not part of the app: download the ones you like. Each works without the internet after that. To listen, open a book, tap the middle of the page and choose Listen. The narrator remembers where it stopped in every book.", 16.sp)
            val keys = LANGUAGES.keys.toList(); Chips(LANGUAGES.values.toList(), keys.indexOf(lang)) { onLang(keys[it]) }
            VoicePicker(model, lang)
        }
    },
    {
        Card("How it reads") {
            PaceSlide(model); RestSlide(model); VoiceLevel(model)
            Choice("Recite poems", "Unhurried, line by line. English verse runs on where its sentences do. Emma and George suit old English best", model.memory.settings.recite) { on -> model.settings { it.copy(recite = on) }; if (model.narrator.need == null) model.narrator.changed() }
            Choice("Turn the pages", "The book follows the voice", model.memory.settings.follow) { on -> model.settings { it.copy(follow = on) } }
            Choice("Light up the line", "In the book, so you see where the voice is", model.memory.settings.lit) { on -> model.settings { it.copy(lit = on) } }
        }
    },
    {
        Card("Comics and manga") {
            Words("Captions are read by your narrator, and everyone in the pictures speaks with a voice of their own. It reads English, Spanish, Japanese, Chinese and Korean balloons itself; for other languages it also needs their letters, below.", 16.sp); PackRow(model, COMIC)
            Words("It can mistake one person for another. Put that right with Who speaks, on the narrator’s screen. With an AI key, in Integrations, the AI says who is who.", 15.sp, color = LocalLook.current.soft)
        }
    },
    { Card("What it leaves out") { Unread(model, model.narrator.book); Words("To skip pages or chapters of one book, tap Skip on the narrator’s screen.", 15.sp, color = LocalLook.current.soft) } },
    { Card("Subtitles") { SubtitleChoices(model, lang) } },
    { Card("Music behind the voice") { MusicPicker(model, null); MusicLevel(model) } },
    { Card("Sounds of the story") { SceneChoices(model, lang) } },
    { Card("More music") { MusicShelf(model) } },
    {
        Card("Letters for scanned pages") {
            Words("Some PDFs and all comics are only pictures. With the letters of a language, Bookworm can read those pages aloud too.", 16.sp)
            var all by remember { mutableStateOf(false) }; LETTERS.filter { all || it.id in model.voices.here || it.id in model.voices.coming || lang in it.langs }.forEach { key(it.id) { PackRow(model, it) } }
            Flat(if (all) "Show fewer" else "All languages") { all = !all }
        }
    },
)
