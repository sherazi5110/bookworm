package app.bookworm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun name(day: LocalDate): String { val now = LocalDate.now(); return if (day == now) "Today" else if (day == now.minusDays(1)) "Yesterday" else day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)) }
private fun count(n: Int, one: String, many: String = one + "s") = "${"%,d".format(n)} ${if (n == 1) one else many}"

/** A full-screen place with a way back. The room is recorded into [back]; pop-ups bend [page], which is everything here. */
@Composable
private fun Screen(title: String, wide: Boolean, top: Dp, onBack: (() -> Unit)?, page: Backdrop, max: Dp = 760.dp, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().backdrop(page), Alignment.TopCenter) {
    Column(Modifier.widthIn(max = max).fillMaxSize().padding(top = top + if (wide) 14.dp else 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(min = 64.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (onBack != null) RoundButton(Icons.back, "Back", onClick = onBack) else Spacer(Modifier.width(2.dp)); Heading(title, if (wide) 36.sp else 31.sp) }
        content()
    }
}

/** A question on a sheet of glass, over everything else. */
@Composable
fun Ask(show: Boolean, title: String, text: String, yes: String, over: Backdrop, no: String = "Cancel", onNo: () -> Unit, onYes: () -> Unit) = CompositionLocalProvider(LocalBackdrop provides over) {
    AnimatedVisibility(show, enter = fadeIn(), exit = fadeOut()) {
        androidx.activity.compose.BackHandler(show, onNo)
        Box(Modifier.fillMaxSize().background(LocalLook.current.scrim.copy(alpha = .30f)).tap("Close", onNo), Alignment.Center) {
            Column(Modifier.animateEnterExit(scaleIn(spring(1f, 500f), .8f), scaleOut(targetScale = .95f)).padding(24.dp).widthIn(max = 400.dp).sheet(34.dp, LocalLook.current.panel, blur = 5.dp, depth = 46.dp).solid().padding(24.dp), Arrangement.spacedBy(12.dp)) {
                Heading(title, 24.sp); Words(text, 17.sp)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp)) { Flat(no, Modifier.weight(1f).height(54.dp), radius = 27.dp, onClick = onNo); MainButton(yes, Modifier.weight(1f), onClick = onYes) }
            }
        }
    }
}

@Composable
internal fun Card(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().sheet(32.dp).padding(22.dp), Arrangement.spacedBy(12.dp)) { Part(title); content() }

@Composable
internal fun Choice(name: String, note: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).heightIn(min = 52.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Words(name, 16.sp, weight = FontWeight.SemiBold); if (note.isNotEmpty()) Words(note, 14.sp, color = LocalLook.current.soft) }; NightSwitch(on, name, onChange = onChange)
}

/** What is new, for the update card. */
private val NEWS = listOf("Books that are already on your device can come to the shelf by themselves, once you allow it: EPUB, Kindle, FB2 and comics, but no PDFs (Settings, Library)", "A new look everywhere, for tablets and phones. The library shows what you are reading, how long you have read today, all your books as covers or spines, and your awards", "Hold a book for a short list: read, listen, move, edit its cover, mark it as finished or delete it. A deleted book can be brought back for five seconds",
    "While you read: the chapter and a page slider on the screen, and a panel for text, light and page. New: a font that is easier to read, a reading ruler, one page at a time on tablets, warmer light after sunset, and volume buttons that turn pages", "A calmer listening screen with voice, speed, sleep timer and background sound in front",
    "Settings in eleven short pages with a search. New: a daily goal, larger menus, stronger contrast, less movement, and hiding your books in recent apps", "The cover editor in four parts, and a colour over your own picture", "Bookworm is now free software under the GNU GPL 3, and comics in RAR files are opened by a new, free reader. Very old ones open too, and a comic split into several files says so", "Put right: shelves change between covers and spines at once, the menu follows with less movement on, long titles show under the books you are reading, and Bookworm no longer stops when you say yes to helping to improve it", "Light under the shelves that looks real: it falls on the wall and the books and fades. Twelve moods, a second colour, 22 colours and your own (Settings, Appearance)", "Many more colours for buttons and titles, and any colour of your own", "Calmer glass in the dark, and a slider for how much its edges shine", "Your own figurines on the shelves: choose a picture, and every figure on it is cut out by itself. Hold an empty place on a shelf and choose Figurines", "The narrator starts sooner, no longer stops half way, and leaves out no first lines", "Manga: read from the right, with different voices for the characters", "With your own AI key, comics get the right speakers, names, feelings and sounds", "You can help to improve Bookworm: Settings, Help. Nothing is shared unless you say yes", "The first version for everyone to test. Tell us how it is under Settings, Help", "More sounds: the call to prayer, reciting, prayers, sutras, bugles and bagpipes", "Settings, Help: a log of what the app does, and a report that goes straight to GitHub when something is wrong", "Scanned comics are read aloud on the full screen: the balloon being read is lit, tap for the player", "The narrator finds the order of the balloons by itself, gives each character a voice and keeps it; put it right under Who speaks", "Comics have sounds too: a painted BOOM is heard", "Over 200 sounds for stories: trains, planes, crowds, laughter, tears, fights, animals, church bells, monks, ghosts, magic, instruments and more. Hear them all, and turn off what you do not want, under Settings, Narrator", "Comics find their own section, title and issue", "A large voice model on your own computer, such as Qwen3-TTS, can read your books in a tone that suits them (Settings, Integrations)", "A section for comics and manga, which also opens CBR and CB7 files", "Read comics page by page, panel by panel or as one long strip, from either side", "Comics are read aloud: a narrator for the captions and other voices for the speakers. Change them under Who speaks", "English poems run on where their sentences do, and old words such as lov’d, heav’n and i’ th’ are said whole", "The library slides freely from side to side, without stopping at pages", "Go straight to any page of a book", "Zoom into PDF and picture pages with two fingers or two taps, and cut off their white edges", "Brightness, warm light, page and text colours, darker black, stronger letters, line spacing and margins", "English stories have sounds: rain, footsteps, doors, the sea", "The line being read is lit up in the book", "Subtitles no longer lose their words", "Scanned pages are read better, and an AI can read them with your own key (Settings, Integrations)", "A swipe from the edge of the screen goes back and no longer turns the page")

/** Colours for the light under the shelves; null is that of the buttons. */
private val LIGHTS = listOf("As the buttons" to null, "White" to 0xFFFFF4E4, "Warm white" to 0xFFFFDDB0, "Cool white" to 0xFFDCE8FF, "Candle" to 0xFFFFB866, "Gold" to 0xFFFFC93C, "Amber" to 0xFFFF8A2B, "Coral" to 0xFFFF7A59, "Red" to 0xFFFF4A3D, "Ruby" to 0xFFE0143C, "Rose" to 0xFFFF5C86, "Pink" to 0xFFFF6FB5, "Magenta" to 0xFFFF4FE0, "Purple" to 0xFFA468FF,
    "Violet" to 0xFF7C4DFF, "Indigo" to 0xFF4B4BFF, "Blue" to 0xFF4C7DFF, "Sky" to 0xFF45B6FF, "Ice" to 0xFF6FD0FF, "Turquoise" to 0xFF2FE0C8, "Mint" to 0xFF8CF5C6, "Green" to 0xFF57E07A, "Lime" to 0xFFB8F23A)

/** Ready-made light: the first colour, the second one, how they go together, and how bright they are. */
private class Mood(val name: String, val a: Long?, val b: Long?, val blend: Int, val power: Float = 1f)
private val MOODS = listOf(Mood("As the buttons", null, null, 0), Mood("Plain white", 0xFFFFF4E4, null, 0), Mood("Candlelight", 0xFFFFA24D, 0xFFB03A1E, 1), Mood("Sunset", 0xFFFF6A3D, 0xFF7A35D8, 1, 1.05f), Mood("Neon", 0xFFFF2E7E, 0xFF2F5BFF, 2, 1.05f), Mood("Dusk", 0xFFFF5C9E, 0xFF4036C8, 1), Mood("Northern lights", 0xFF3DF2A0, 0xFF5A3DF0, 1),
    Mood("Deep sea", 0xFF35D0FF, 0xFF1433B8, 1), Mood("Forest", 0xFFB8E86A, 0xFF0E6E4A, 1), Mood("Cherry blossom", 0xFFFFB0CC, 0xFFC2348E, 1, .9f), Mood("Arcade", 0xFF27E0E6, 0xFFE838D8, 2), Mood("Fireside", 0xFFFF7A1F, 0xFF9C1414, 1), Mood("Moonlight", 0xFFCFE0FF, 0xFF2C4A9E, 1, .7f))

/** The strip of light under every shelf at night, with a piece of shelf to see it on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfLight(model: AppModel) {
    val set = model.memory.settings; val look = LocalLook.current; var own by rememberSaveable { mutableStateOf(set.strip != null && LIGHTS.none { it.second?.toInt() == set.strip }) }
    var own2 by rememberSaveable { mutableStateOf(set.second != null && LIGHTS.none { it.second?.toInt() == set.second }) }
    fun pick(c: Int?) = model.settings { it.copy(strip = c, night = true, darkPages = true) }
    fun pick2(c: Int) = model.settings { it.copy(second = c, night = true, darkPages = true) }
    val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }; val seen = remember(look) { look.at(1f) }
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(if (seen.turns) 190.dp else 130.dp).clip(RoundedCornerShape(22.dp)).background(seen.wall)) { for (i in 0..if (seen.turns) 1 else 0) thinShelf((26 + i * 84).dp.toPx(), density, seen.shelf(i), p, size.width / density, 0f, if (seen.turns) 80f else 100f) }
    val mood = MOODS.firstOrNull { it.a?.toInt() == set.strip && it.blend == set.blend && (it.blend == 0 || it.b?.toInt() == set.second) }
    Words("Moods", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for (m in MOODS) Lamps(m.name, m.a?.let { Color(it) } ?: look.accent.button, m.b?.let { Color(it) }, m.blend == 2, m === mood) {
        own = false; own2 = false; model.settings { it.copy(strip = m.a?.toInt(), second = m.b?.toInt() ?: it.second, blend = m.blend, power = m.power, night = true, darkPages = true) } } }
    val name = if (own) "Your own" else LIGHTS.firstOrNull { it.second?.toInt() == set.strip }?.first ?: mood?.name ?: "Your own"; Words("Colour: $name", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for ((n, c) in LIGHTS) { val on = !own && c?.toInt() == set.strip; Bulb(if (c == null) n else "$n light", c?.let { Color(it) } ?: look.accent.button, on) { own = false; pick(c?.toInt()) } }
        Bulb("A colour of your own", null, own) { own = true; if (set.strip == null) pick(0xFFA468FF.toInt()) }
    }
    if (own) Mixer(set.strip ?: -1, light = false) { pick(it) }
    Words("Second colour", 17.sp, weight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { listOf("None", "Melts into", "Every other shelf").forEachIndexed { i, n -> Flat(n, Modifier.weight(if (i == 2) 1.5f else 1f), pad = 2.dp, main = set.blend == i, radius = 24.dp) { model.settings { it.copy(blend = i, second = it.second ?: 0xFF7A35D8.toInt(), night = true, darkPages = true) } } } }
    if (set.blend > 0) { FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for ((n, c) in LIGHTS) if (c != null) Bulb("$n as second colour", Color(c), !own2 && c.toInt() == set.second) { own2 = false; pick2(c.toInt()) }
        Bulb("A second colour of your own", null, own2) { own2 = true } }
        if (own2) Mixer(set.second ?: -1, light = false) { pick2(it) } }
    Dial("Brightness", set.power, 0f..1.6f, { if (it < .02f) "Off" else "${(it * 100).toInt()}%" }) { v -> model.settings { it.copy(power = if (v < .02f) 0f else if (v in .96f..1.04f) 1f else v, night = true, darkPages = true) } }
}

/** A small wall with the light of a mood on it, to choose from. */
@Composable
private fun Lamps(name: String, a: Color, b: Color?, turns: Boolean, on: Boolean, onTap: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly(); val l = remember(a, b, turns) { Look(1f, strip = a, second = b, turns = turns) }
    Column(Modifier.width(104.dp).jelly(j, .08f).tap(name, onTap).semantics { selected = on }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
            for (i in 0..1) { val y = size.height * (.12f + i * .46f); val e = l.shelf(i); val h = size.height * (if (i == 0) .46f else .42f)
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*Array(9) { k -> val f = k / 8f; f to e.light(.62f * .02f / (.02f + f * f), .14f) }, startY = y, endY = y + h), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, h)); drawRect(androidx.compose.ui.graphics.lerp(e.light(14f), Color.White, .4f), androidx.compose.ui.geometry.Offset(0f, y - 1.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 1.5.dp.toPx())) }
            if (on) drawRoundRect(look.text, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
        }
        Words(name, 14.sp, lines = 1, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** A glowing drop of one colour, or of all of them when [c] is null. */
@Composable
private fun Bulb(name: String, c: Color?, on: Boolean, onTap: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly()
    androidx.compose.foundation.Canvas(Modifier.size(50.dp).jelly(j, .2f).tap(name, onTap).semantics { selected = on }) {
        val r = size.minDimension / 2 - 6.dp.toPx(); val o = androidx.compose.ui.geometry.Offset.Zero
        if (c != null) { drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(.6f to c.copy(alpha = .55f), 1f to c.copy(alpha = 0f), center = center, radius = r + 6.dp.toPx()), r + 6.dp.toPx()); drawCircle(look.shadow.copy(alpha = .28f), r + .6.dp.toPx()); drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to androidx.compose.ui.graphics.lerp(c, Color.White, .75f), .6f to c, 1f to androidx.compose.ui.graphics.lerp(c, Color.Black, .12f), center = center + o, radius = r), r) }
        else drawCircle(androidx.compose.ui.graphics.Brush.sweepGradient((0..6).map { Color.hsv(it * 60f % 360f, .75f, 1f) }, center), r)
        if (on) drawCircle(look.text, r + 4.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx()))
    }
}

/** One thing that can be set. [words] is what else it is found by; [card] means that it stands in a panel of its own. */
private class Knob(val name: String, val words: String = "", val card: Boolean = false, val body: @Composable () -> Unit)
private class Wing(val name: String, val icon: String, val spots: List<Knob>)

/** A line whose choices, or anything else, open below it. */
@Composable
internal fun Opens(name: String, note: String, value: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(name) { mutableStateOf(false) }; val look = LocalLook.current
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Words(name, 16.sp, weight = FontWeight.SemiBold); if (note.isNotEmpty()) Words(note, 14.sp, color = look.soft) }
            Row(Modifier.widthIn(max = 230.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(if (open) look.chipOn else look.chip).tap("$name: $value") { open = !open }.padding(start = 17.dp, end = 13.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Words(value, 15.sp, Modifier.weight(1f, false), weight = FontWeight.SemiBold, lines = 1); Icon(if (open) Icons.unfold else Icons.ahead, size = 15.dp, width = 2.2f) }
        }
        if (open) { content(); Spacer(Modifier.height(4.dp)) }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Turns(name: String, note: String, options: List<String>, chosen: Int, onPick: (Int) -> Unit) = Opens(name, note, options.getOrElse(chosen) { options[0] }) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { options.forEachIndexed { i, n -> Flat(n, main = i == chosen, pad = 18.dp) { onPick(i) } } }
}

/** A round drop of one plain colour. */
@Composable
internal fun Dot(name: String, c: Color?, on: Boolean, size: Dp = 48.dp, onTap: () -> Unit) {
    val look = LocalLook.current; val j = rememberJelly()
    androidx.compose.foundation.Canvas(Modifier.size(size).jelly(j, .12f).tap(name, onTap).semantics { selected = on }) {
        val r = this.size.minDimension / 2 - 5.dp.toPx(); if (c != null) drawCircle(c, r) else drawCircle(androidx.compose.ui.graphics.Brush.sweepGradient((0..6).map { Color.hsv(it * 60f % 360f, .7f, .95f) }, center), r)
        if (c != null) drawCircle(Color.Black.copy(alpha = .10f), r - .5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        if (on) drawCircle(look.text, r + 3.8.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.4.dp.toPx()))
    }
}

/** Day or night, and the colour of buttons and titles. */
@Composable
fun RoomChoices(model: AppModel) { Theme(model); Colour(model) }

@Composable
private fun Theme(model: AppModel) {
    val set = model.memory.settings; val names = listOf("Day", "Night", "Follow the sun"); val now = if (set.sun) 2 else if (set.night) 1 else 0; fun pick(i: Int) { model.settings { it.copy(sun = i == 2) }; if (i < 2) model.setNight(i == 1) else model.sun() }
    BoxWithConstraints(Modifier.fillMaxWidth()) { if (maxWidth > grown(560.dp, 1.3f)) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { Words("Theme", 16.sp, weight = FontWeight.SemiBold); if (set.sun) Words("Night from 7 in the evening to 7 in the morning", 14.sp, color = LocalLook.current.soft) }; Segments(names, now, Modifier.width(grown(380.dp, 1.5f)), onPick = ::pick) }
        else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Words("Theme", 16.sp, weight = FontWeight.SemiBold); Segments(names.take(2) + "By the clock", now, Modifier.fillMaxWidth(), onPick = ::pick); if (set.sun) Words("Night from 7 in the evening to 7 in the morning", 14.sp, color = LocalLook.current.soft) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Colour(model: AppModel) {
    val set = model.memory.settings; val own = set.accent < 0; val look = LocalLook.current
    val dots: @Composable () -> Unit = { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { ACCENTS.forEachIndexed { i, a -> Dot(a.name, a.button, i == set.accent) { model.settings { it.copy(accent = i) } } }; Dot("A colour of your own", null, own) { model.settings { it.copy(accent = -1, dayOwn = it.dayOwn ?: look.button.toArgb(), darkOwn = it.darkOwn ?: it.dayOwn ?: look.button.toArgb()) } } } }
    val name = if (own) "Your own" else ACCENTS.getOrElse(set.accent) { ACCENTS[0] }.name
    BoxWithConstraints(Modifier.fillMaxWidth()) { if (maxWidth > 640.dp) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Words("Colour", 16.sp, weight = FontWeight.SemiBold); Words("$name, by day and at night", 14.sp, color = look.soft) }; dots() }
        else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Words("Colour", 16.sp, weight = FontWeight.SemiBold); Words(name, 16.sp, color = look.soft) }; dots() } }
    if (own) Mixer(set.dayOwn ?: -1, light = false) { c -> model.settings { it.copy(accent = -1, dayOwn = c, darkOwn = c) } }
}

@Composable
private fun wings(model: AppModel, lang: String, onLang: (String) -> Unit, save: () -> Unit, load: () -> Unit, folder: () -> Unit, back: (LocalDate) -> Unit, credits: () -> Unit): List<Wing> {
    val set = model.memory.settings; fun s(f: (Settings) -> Settings) { model.settings(f) }; val tell = narratorSettings(model, lang, onLang); val net = integrationSettings(model); val help = helpSettings(model)
    val light = set.strip.let { c -> if (set.power < .02f) "Off" else MOODS.firstOrNull { m -> m.a?.toInt() == c && m.blend == set.blend && (m.blend == 0 || m.b?.toInt() == set.second) }?.name ?: LIGHTS.firstOrNull { it.second?.toInt() == c }?.first ?: "Your own" }
    return listOf(
        Wing("Appearance", Icons.brush, listOf(
            Knob("Theme", "day night dark light sun") { Theme(model) }, Knob("Colour", "buttons titles rose orange gold green teal blue violet grey") { Colour(model) },
            Knob("Simple glass", "liquid shine") { Choice("Simple glass", "No bending and shining on the menu, the switches and pop-ups", set.plain) { on -> s { it.copy(plain = on) } } },
            Knob("Plants and objects", "ornaments decorations figurines lamps") { Turns("Plants and objects", "What stands on your shelves by itself. “None” also hides what you put there", listOf("Some", "Many", "None"), set.plants) { i -> s { it.copy(plants = i) } } },
            Knob("Shelf light at night", "glow strip lamp mood brightness") { Opens("Shelf light at night", "Colour under the shelves", light) { ShelfLight(model) } },
            Knob("Extra dark at night", "amoled black dim") { Choice("Extra dark at night", "For AMOLED screens", set.dim) { on -> s { it.copy(dim = on) } } },
            Knob("Ornaments", "move carry put back", true) { Card("On your shelves") { Words("Hold a book or an ornament to change it. Hold it and move your finger to carry it along its shelf, to another shelf, or onto a section’s name. Tap a lamp or a candle to light it.", 16.sp); if (model.memory.things.isNotEmpty()) Flat("Put the ornaments back as they were") { model.resetThings() } } })),
        Wing("Library", Icons.library, listOf(
            Knob("Find books on this device", "storage scan folder permission automatic") { val gather = rememberGather(model); val on = set.gather && model.storage; Choice("Find books on this device", if (on || model.gathering != null) gatherNote(model) + ". Deleted ones stay away" else "Adds EPUB, Kindle, FB2 and comics by itself, no PDFs. Android asks you to allow it", on) { y -> if (y) gather() else s { it.copy(gather = false) } } },
            Knob("Show books as", "covers spines backs") { Turns("Show books as", "On the library shelves", listOf("Covers", "Spines"), if (set.spines) 1 else 0) { i -> s { it.copy(spines = i == 1) } } },
            Knob("Sort books by", "order title author date") { Turns("Sort books by", "", SORTS, set.sortBy) { i -> s { it.copy(sortBy = i) } } },
            Knob("Keep finished books apart", "hide done read") { Choice("Keep finished books apart", "They move to a choice of their own, “Finished”", set.hideDone) { on -> s { it.copy(hideDone = on) } } },
            Knob("Open my last book", "resume start") { Choice("Open my last book", "Start the app on the page you left", set.resume) { on -> s { it.copy(resume = on) } } },
            Knob("Sections", "sort shelves automatic category genre", true) { Card("Sections") { SortSettings(model) } }, Knob("Book details and covers", "internet metadata titles tidy names", true) { Card("Book details and covers") { LookUpSettings(model) } })),
        Wing("Reading", Icons.read, listOf(
            Knob("Dark pages", "night paper") { Choice("Dark pages", "Light words on dark paper", set.darkPages) { on -> s { it.copy(darkPages = on) } } },
            Knob("Text size", "letters bigger font") { Slide("Text size", app.bookworm.reader.size(set), 12f..48f, 36, { "${it.toInt()}" }) { v -> s { it.copy(points = v.toInt()) } } },
            Knob("Font", "letters typeface dyslexia easy clear") { Turns("Font", "For books in Latin letters", app.bookworm.reader.FACES, set.type) { i -> s { it.copy(type = i) } } },
            Knob("Arabic, Urdu and Persian letters", "nastaliq naskh font") { Turns("Arabic, Urdu and Persian letters", "", Hands.NAMES, set.hand) { i -> s { it.copy(hand = i) } } },
            Knob("Volume buttons turn pages", "keys") { Choice("Volume buttons turn pages", "While a book is open and nothing is read aloud", set.keys) { on -> s { it.copy(keys = on) } } },
            Knob("Keep the screen on", "awake sleep") { Choice("Keep the screen on", "While a book is open", set.awake) { on -> s { it.copy(awake = on) } } },
            Knob("Paper sound", "page rustle") { Choice("Paper sound", "A rustle when a page turns", set.sound) { on -> s { it.copy(sound = on) } } },
            Knob("Warmer light after sunset", "yellow evening") { Choice("Warmer after sunset", "Pages get a warmer light from 7 in the evening to 7 in the morning", set.sunset) { on -> s { it.copy(sunset = on) } } },
            Knob("History", "highlights words notes", true) { Card("Your reading") { ThisWeek(model); Flat("History", icon = Icons.clock) { model.place = app.bookworm.Place.History } } },
            Knob("Dictionary", "meaning word look up", true) { Card("Dictionary") { Words("Hold any word in a book to see its meaning. It works without the internet.", 16.sp) } })),
        Wing("Listening", Icons.ears, tell.zip(TOLD).filter { it.second.first != "Comics" }.map { (c, n) -> Knob(n.first, n.second, true, c) }),
        Wing("Comics", Icons.covers, listOf(
            Knob("Show comics as", "pages panels long strip") { Turns("Show comics as", "", listOf("Pages", "Panels", "Long strip"), set.comic) { i -> s { it.copy(comic = i) } } },
            Knob("Cut off white edges", "margins trim") { Choice("Cut off white edges", "", set.trim) { on -> s { it.copy(trim = on) } } }) + tell.zip(TOLD).filter { it.second.first == "Comics" }.map { (c, n) -> Knob("Comics read aloud", n.second, true, c) }),
        Wing("Goals", Icons.target, listOf(
            Knob("Daily goal", "minutes") { Turns("Daily goal", "How long you would like to read and listen each day", GOALS.map { if (it == 0) "Your next award" else "$it minutes" }, GOALS.indexOf(set.goal).coerceAtLeast(0)) { i -> s { it.copy(goal = GOALS[i]) } } },
            Knob("Show today in the library", "card") { Choice("Show today in the library", "The card beside your books", set.today) { on -> s { it.copy(today = on) } } },
            Knob("Quiet awards", "messages pop-up") { Choice("Quiet awards", "No messages about awards while you read", set.quiet) { on -> s { it.copy(quiet = on) } } })),
        Wing("Accessibility", Icons.person, listOf(
            Knob("Size of menus", "text bigger large") { Turns("Size of menus", "All words outside your books", listOf("Normal", "Large", "Largest"), set.menus) { i -> s { it.copy(menus = i) } } },
            Knob("Stronger contrast", "darker text") { Choice("Stronger contrast", "Small print as dark as the rest, and firmer lines", set.contrast) { on -> s { it.copy(contrast = on) } } },
            Knob("Less movement", "animation calm still") { Choice("Less movement", "Nothing wobbles, and light stays still when you tilt the device", set.calm) { on -> s { it.copy(calm = on) } } })),
        Wing("Integrations", Icons.look, net.zip(listOf("AI for scanned pages" to "key gemini openai claude ocr", "Voice on your computer" to "qwen server tts", "What is sent" to "privacy")).map { (c, n) -> Knob(n.first, n.second, true, c) }),
        Wing("Privacy", Icons.lock, listOf(
            Knob("Hide Bookworm in recent apps", "covers screenshots secret") { Choice("Hide Bookworm in recent apps", "No picture of your books is shown there. Screenshots are off too", set.hidden) { on -> s { it.copy(hidden = on) } } }) + help.take(help.size - 2).map { Knob("Help improve Bookworm", "share data problems", true, it) }),
        Wing("Backup", Icons.cloud, listOf(Knob("Backup", "save restore folder copy day", true) { BackupCard(model, save, load, folder, back) })),
        Wing("About and help", Icons.info, help.takeLast(2).zip(listOf("Report a problem" to "bug github error", "App log" to "errors")).map { (c, n) -> Knob(n.first, n.second, true, c) } + listOf(
            Knob("What is new", "version update", true) { UpdateCard() }, Knob("Credits", "licence voices music fonts", true) { Card("Credits") { Words("Where the voices, music, words and letters come from.", 16.sp); Flat("Show the credits") { credits() } } })),
    )
}
internal val SORTS = listOf("As I place them", "Last read", "Title", "Author", "Date added")
private val GOALS = listOf(0, 10, 15, 20, 30, 45, 60, 75, 90, 120)
/** The narrator's cards, in their order, and what else they are found by. */
private val TOLD = listOf("Voices" to "narrator download language", "How it reads" to "speed pace volume poems follow line", "Comics" to "manga balloons", "What it leaves out" to "skip headers", "Subtitles" to "captions words", "Music behind the voice" to "background", "Sounds of the story" to "effects rain", "More music" to "albums download", "Letters for scanned pages" to "ocr pdf")

@Composable
private fun BackupCard(model: AppModel, save: () -> Unit, load: () -> Unit, folder: () -> Unit, back: (LocalDate) -> Unit) = Card("Backup") {
    val set = model.memory.settings
    Words("Your place in every book, highlights, bookmarks, history, awards and covers are saved on this device as you go. A backup file also holds the books themselves.", 16.sp)
    MainButton(if (model.working) "Working…" else "Save a backup file", Modifier.fillMaxWidth(), Icons.file) { if (!model.working) save() }
    PillButton("Restore from a file", Modifier.fillMaxWidth(), main = false) { if (!model.working) load() }
    Choice("Back up every day", "Kept inside the app, the last 7 days you read", set.daily) { on -> model.settings { it.copy(daily = on) } }
    if (set.daily) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val tree = set.folder?.let { android.net.Uri.decode(it).substringAfterLast(':').substringAfterLast('/').ifEmpty { "Chosen folder" } }
        Column(Modifier.weight(1f)) { Words(if (tree == null) "Also keep a copy in a folder" else "Copies go to “$tree”", 16.sp, weight = FontWeight.SemiBold); Words("That copy stays if the app is removed", 14.sp, color = LocalLook.current.soft) }
        if (tree == null) Flat("Choose") { folder() } else Flat("Stop") { model.useFolder(null) }
    }
    if (model.backups.isNotEmpty()) { Words("Go back to a day", 16.sp, Modifier.padding(top = 6.dp), weight = FontWeight.SemiBold); model.backups.forEach { d -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Words(name(d), 16.sp); Flat("Restore") { back(d) } } } }
}

@Composable
private fun UpdateCard() = Card("What is new") {
    val here = androidx.compose.ui.platform.LocalContext.current; val version = remember { try { here.packageManager.getPackageInfo(here.packageName, 0).versionName } catch (_: Exception) { null } ?: "" }; var all by remember { mutableStateOf(false) }
    Words("This is Bookworm $version", 16.sp, weight = FontWeight.SemiBold); Words("To update, open the newer app file over this one. Your books, places and voices stay.", 16.sp)
    (if (all) NEWS else NEWS.take(9)).forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Words("•", 16.sp); Words(it, 16.sp) } }; if (!all) Flat("What came before") { all = true }
}

@Composable
fun SettingsScreen(model: AppModel, wide: Boolean, top: Dp, bottom: Dp, room: Backdrop) {
    val page = rememberBackdrop(room); var back by remember { mutableStateOf<LocalDate?>(null) }; var file by remember { mutableStateOf<android.net.Uri?>(null) }; var credits by remember { mutableStateOf(false) }; var lang by rememberSaveable { mutableStateOf(model.narrator.lang) }; var ask by rememberSaveable { mutableStateOf("") }; val look = LocalLook.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(model::backUpTo) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(model::useFolder) }
    LaunchedEffect(back, file, credits) { model.asking = back != null || file != null || credits }; DisposableEffect(Unit) { onDispose { model.asking = false; model.narrator.hushTune() } }
    val all = wings(model, lang, { lang = it }, { save.launch("Bookworm backup ${LocalDate.now()}.zip") }, { load.launch(arrayOf("application/zip", "application/octet-stream")) }, { folder.launch(null) }, { back = it }) { credits = true }
    val q = ask.trim(); val at = if (wide) model.settingsTab.coerceIn(all.indices) else model.settingsTab.coerceAtMost(all.lastIndex); fun turn(i: Int) { ask = ""; model.settingsTab = i; model.narrator.hushTune() }
    androidx.activity.compose.BackHandler(!wide && at >= 0 && model.reading == null) { turn(-1) }
    val found = if (q.isEmpty()) emptyList() else all.flatMap { w -> w.spots.filter { s -> q.lowercase().split(' ').all { t -> t in "${s.name} ${s.words} ${w.name}".lowercase() } }.map { w to it } }
    val search: @Composable () -> Unit = { SearchBox("Search settings", ask) { ask = it } }
    // what is set here, line by line in one panel, and whatever needs more room in panels of its own below
    val body: @Composable (Modifier) -> Unit = { m ->
        val state = rememberSaveable(at, q.isEmpty(), saver = androidx.compose.foundation.lazy.LazyListState.Saver) { androidx.compose.foundation.lazy.LazyListState() }; val side = if (wide) 30.dp else 20.dp
        LazyColumn(m.fillMaxSize(), state, contentPadding = if (wide) PaddingValues(14.dp, 4.dp, 32.dp, bottom + 28.dp) else PaddingValues(20.dp, 4.dp, 20.dp, bottom + 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            @Composable fun rows(title: String?, l: List<@Composable () -> Unit>) = Column(Modifier.fillMaxWidth().sheet(30.dp).padding(horizontal = side, vertical = 14.dp)) {
                if (title != null) Part(title, Modifier.padding(top = 8.dp, bottom = 4.dp)); l.forEachIndexed { i, c -> if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(look.line)); Box(Modifier.padding(vertical = 8.dp)) { Column { c() } } }
            }
            if (q.isNotEmpty()) item("found") { if (found.isEmpty()) Words("Nothing here is called “$q”.", 16.sp, Modifier.padding(8.dp)) else rows(if (wide) "Results" else null, found.map { (w, s) -> if (s.card) ({ Leads(w.icon, s.name, w.name, Modifier.padding(horizontal = 0.dp)) { turn(all.indexOf(w)) } }) else s.body }) }
            else if (at >= 0) { val w = all[at]; val lines = w.spots.filter { !it.card }; if (lines.isNotEmpty()) item("$at-lines") { rows(if (wide) w.name else null, lines.map { it.body }) }; w.spots.filter { it.card }.forEachIndexed { i, s -> item("$at-$i") { s.body() } } }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().backdrop(page)) {
            if (wide) Row(Modifier.fillMaxSize().padding(top = top)) {
                Column(Modifier.padding(start = 32.dp, top = 4.dp, end = 14.dp).width(288.dp), Arrangement.spacedBy(12.dp)) {
                    search()
                    LazyColumn(Modifier.sheet(28.dp), contentPadding = PaddingValues(10.dp)) { itemsIndexed(all) { i, w -> val on = i == at && q.isEmpty(); val j = rememberJelly()
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).jelly(j, .04f).clip(RoundedCornerShape(20.dp)).background(if (on) look.chipOn else Color.Transparent).tap(w.name) { turn(i) }.semantics { selected = on }.padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icon(w.icon, size = 20.dp, width = 2f); Words(w.name, 16.sp, weight = if (on) FontWeight.Bold else FontWeight.SemiBold) } } }
                }
                body(Modifier.weight(1f))
            } else Column(Modifier.fillMaxSize().padding(top = top)) {
                Row(Modifier.fillMaxWidth().padding(20.dp, 14.dp, 20.dp, 10.dp).heightIn(min = 50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (at >= 0) RoundButton(Icons.back, "Back") { turn(-1) }; Heading(if (at >= 0) all[at].name else "Settings", if (at >= 0) 25.sp else 31.sp, Modifier.weight(1f), lines = 1); SunMoon(model) }
                if (at < 0) { Box(Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp)) { search() }
                    if (q.isEmpty()) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 2.dp, 20.dp, bottom + 28.dp)) { item { Column(Modifier.fillMaxWidth().sheet(30.dp).padding(8.dp)) { all.forEachIndexed { i, w -> Leads(w.icon, w.name) { turn(i) } } } } } else body(Modifier) }
                else body(Modifier)
            }
        }
        Ask(back != null || file != null, "Go back to this backup?", "Your places, highlights and history will become what they were then. Books added since stay in the app's storage but leave your shelves.", "Restore", page, onNo = { back = null; file = null }) { val d = back; val f = file; back = null; file = null; if (f != null) model.restore(f) else if (d != null) model.restore(d) }
        CompositionLocalProvider(LocalBackdrop provides page) {
            AnimatedVisibility(credits, enter = fadeIn(), exit = fadeOut()) {
                androidx.activity.compose.BackHandler(credits) { credits = false }; val context = androidx.compose.ui.platform.LocalContext.current; val text = remember { listOf("voice-licences.txt", "dictionary-licences.txt", "font-licences.txt").joinToString("\n\n") { f -> context.assets.open(f).use { String(it.readBytes()) } } }
                Box(Modifier.fillMaxSize().background(LocalLook.current.scrim.copy(alpha = .30f)).tap("Close") { credits = false }.padding(18.dp), Alignment.Center) {
                    Column(Modifier.widthIn(max = 520.dp).fillMaxHeight(.7f).sheet(34.dp, LocalLook.current.panel.copy(alpha = .66f), blur = 6.dp, depth = 46.dp).solid().padding(10.dp)) {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading("Credits", 22.sp); RoundButton(Icons.close, "Close", Modifier.background(LocalLook.current.chip, androidx.compose.foundation.shape.CircleShape), onGlass = false) { credits = false } }
                        LazyColumn(Modifier.padding(12.dp)) { item { Words(text, 14.sp) } }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(model: AppModel, wide: Boolean, top: Dp, bottom: Dp, room: Backdrop) {
    val page = rememberBackdrop(room); val m = model.memory; var tab by rememberSaveable { mutableIntStateOf(0) }; var word by remember { mutableStateOf<String?>(null) }; var clear by remember { mutableStateOf(false) }; val look = LocalLook.current
    Box(Modifier.fillMaxSize()) {
        Screen("History", wide, top, { model.place = null }, page) {
            Chips(listOf("Reading", "Highlights", "Words"), tab, padding = 18.dp) { tab = it }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 10.dp, 18.dp, bottom + 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                fun none(text: String) = item { Words(text, 17.sp, Modifier.padding(8.dp)) }
                when (tab) {
                    0 -> {
                        if (m.visits.isEmpty()) none("Each time you read, the book, the pages and the time will be listed here.")
                        m.visits.groupBy { Instant.ofEpochSecond(it.start).atZone(ZoneId.systemDefault()).toLocalDate() }.forEach { (day, all) ->
                            item(day.toEpochDay()) {
                                Column(Modifier.fillMaxWidth().sheet(30.dp).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(6.dp)) {
                                    val t = all.sumOf { it.seconds } / 60; Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading(name(day), 20.sp); Words(if (t > 0) count(t, "minute") else count(all.sumOf { it.pages }, "page"), 15.sp, color = look.soft) }
                                    all.forEach { v -> val b = model.book(v.book)
                                        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).then(if (b != null) Modifier.tap("Carry on reading ${b.title}") { model.open(b) } else Modifier), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                                            Box(Modifier.width(40.dp), Alignment.Center) { if (b != null) Cover(b, (58.dp * b.widthMm / b.heightMm).coerceAtMost(40.dp)) }
                                            Column(Modifier.weight(1f)) { Words(v.title, 17.sp, weight = FontWeight.SemiBold, lines = 1); Words(listOfNotNull(Instant.ofEpochSecond(v.start).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)), (v.seconds / 60).takeIf { it > 0 }?.let { count(it, "minute") }, v.pages.takeIf { it > 0 }?.let { count(it, "page") }).joinToString(", "), 15.sp, color = look.soft) }
                                        } }
                                }
                            }
                        }
                        if (m.visits.isNotEmpty() || m.words.isNotEmpty()) item("clear") { Flat("Clear history") { clear = true } }
                    }
                    1 -> {
                        val all = m.highlights.filterValues { it.isNotEmpty() }.mapNotNull { (id, h) -> model.book(id)?.let { it to h } }; if (all.isEmpty()) none("Hold a word in a book, drag to take in more, then choose a colour. Your highlights will be kept here.")
                        all.forEach { (b, list) ->
                            item(b.id) { Heading(b.title, 20.sp, Modifier.padding(start = 6.dp, top = 8.dp)) }
                            itemsIndexed(list, { _, h -> "${b.id}${h.from}" }) { _, h ->
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).sheet(24.dp).tap("Open at this highlight: ${h.text}") { model.openAt(b, h.from) }.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                                    Box(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(PENS[h.color.coerceIn(PENS.indices)].second)); Words(h.text, 18.sp, Modifier.weight(1f), font = Type.serif, lines = 5)
                                    RoundButton(Icons.bin, "Remove this highlight", onGlass = false) { model.unlight(b.id, h) }
                                }
                            }
                        }
                    }
                    else -> {
                        if (m.words.isEmpty()) none("Words you look up will wait here, so you can see them again.")
                        itemsIndexed(m.words, { _, w -> w }) { _, w -> Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).sheet(24.dp).tap("Look up $w") { word = w }.padding(start = 20.dp, end = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Words(w, 21.sp, Modifier.weight(1f), weight = FontWeight.Bold, font = Type.serif); RoundButton(Icons.close, "Forget $w", onGlass = false) { model.forgetWord(w) } } }
                    }
                }
            }
        }
        CompositionLocalProvider(LocalBackdrop provides page) {
            var last by remember { mutableStateOf(word) }; if (word != null) last = word
            AnimatedVisibility(word != null, enter = fadeIn(), exit = fadeOut()) {
                androidx.activity.compose.BackHandler(word != null) { word = null }
                Box(Modifier.fillMaxSize().background(look.scrim.copy(alpha = .22f)).tap("Close") { word = null }.padding(14.dp), Alignment.Center) {
                    last?.let { w -> Meanings(w, model.dictionary, Modifier.animateEnterExit(scaleIn(spring(1f, 500f), .7f), scaleOut(targetScale = .95f)).widthIn(max = 460.dp).fillMaxWidth().height(460.dp).sheet(32.dp, look.panel.copy(alpha = .62f), blur = 5.dp, depth = 46.dp).solid().clip(RoundedCornerShape(32.dp)), { word = it }, { word = null }) }
                }
            }
        }
        Ask(clear, "Clear your history?", "The list of what you read and the words you looked up will go. Your places, highlights and awards stay.", "Clear", page, onNo = { clear = false }) { clear = false; model.clearHistory() }
    }
}
