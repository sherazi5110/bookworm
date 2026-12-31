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
internal fun Card(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().sheet(32.dp).padding(22.dp), Arrangement.spacedBy(12.dp)) { Heading(title, 22.sp); content() }

@Composable
internal fun Choice(name: String, note: String, on: Boolean, plain: Boolean = true, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Words(name, 17.sp, weight = FontWeight.SemiBold); if (note.isNotEmpty()) Words(note, 15.sp, color = LocalLook.current.soft) }; NightSwitch(on, name, plain = plain, onChange = onChange)
}

/** Drops of colour to choose from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Colours(name: String, all: List<Tint>, chosen: Int, own: Int?, wall: Color, light: Color, onOwn: (Int) -> Unit, onPick: (Int) -> Unit) {
    val look = LocalLook.current; Words("$name: ${if (chosen < 0) "Your own" else all.getOrElse(chosen) { all[0] }.name}", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        all.forEachIndexed { i, t ->
            val j = rememberJelly(); val on = i == chosen
            androidx.compose.foundation.Canvas(Modifier.size(50.dp).jelly(j, .2f).tap(t.name) { onPick(i) }.semantics { selected = on }) {
                val r = size.minDimension / 2 - 5.dp.toPx(); val c = center; val a = t.of(wall); val b = t.of(light)
                drawCircle(b.copy(alpha = .35f), r + 1.dp.toPx(), c + androidx.compose.ui.geometry.Offset(0f, 2.5.dp.toPx())); drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to b, .55f to androidx.compose.ui.graphics.lerp(a, b, .45f), 1f to a, center = c + androidx.compose.ui.geometry.Offset(0f, r * .7f), radius = r * 1.8f), r, c)
                drawOval(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = .75f), Color.Transparent), c.y - r * .9f, c.y - r * .1f), androidx.compose.ui.geometry.Offset(c.x - r * .62f, c.y - r * .9f), androidx.compose.ui.geometry.Size(r * 1.24f, r * .8f))
                if (on) drawCircle(look.text, r + 3.5.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx()))
            }
        }
        Bulb("$name, a colour of your own", null, chosen < 0) { onOwn(own ?: light.toArgb()) }
    }
    if (chosen < 0) Mixer(own ?: light.toArgb()) { onOwn(it) }
}

/** What is new, for the update card. */
private val NEWS = listOf("Bookworm is now free software under the GNU GPL 3, and comics in RAR files are opened by a new, free reader. Very old ones open too, and a comic split into several files says so", "Put right: Bookworm no longer stops when you say yes to helping to improve it", "Light under the shelves that looks real: it falls on the wall and the books and fades. Twelve moods, a second colour, 22 colours and your own (Settings, Appearance)", "Many more colours for buttons and titles, and any colour of your own", "Calmer glass in the dark, and a slider for how much its edges shine", "Your own figurines on the shelves: choose a picture, and every figure on it is cut out by itself. Hold an empty place on a shelf and choose Figurines", "The narrator starts sooner, no longer stops half way, and leaves out no first lines", "Manga: read from the right, with different voices for the characters", "With your own AI key, comics get the right speakers, names, feelings and sounds", "You can help to improve Bookworm: Settings, Help. Nothing is shared unless you say yes", "The first version for everyone to test. Tell us how it is under Settings, Help", "More sounds: the call to prayer, reciting, prayers, sutras, bugles and bagpipes", "Settings, Help: a log of what the app does, and a report that goes straight to GitHub when something is wrong", "Scanned comics are read aloud on the full screen: the balloon being read is lit, tap for the player", "The narrator finds the order of the balloons by itself, gives each character a voice and keeps it; put it right under Who speaks", "Comics have sounds too: a painted BOOM is heard", "Over 200 sounds for stories: trains, planes, crowds, laughter, tears, fights, animals, church bells, monks, ghosts, magic, instruments and more. Hear them all, and turn off what you do not want, under Settings, Narrator", "Comics find their own section, title and issue", "A large voice model on your own computer, such as Qwen3-TTS, can read your books in a tone that suits them (Settings, Integrations)", "A section for comics and manga, which also opens CBR and CB7 files", "Read comics page by page, panel by panel or as one long strip, from either side", "Comics are read aloud: a narrator for the captions and other voices for the speakers. Change them under Who speaks", "English poems run on where their sentences do, and old words such as lov’d, heav’n and i’ th’ are said whole", "The library slides freely from side to side, without stopping at pages", "Go straight to any page of a book", "Zoom into PDF and picture pages with two fingers or two taps, and cut off their white edges", "Brightness, warm light, page and text colours, darker black, stronger letters, line spacing and margins", "English stories have sounds: rain, footsteps, doors, the sea", "The line being read is lit up in the book", "Subtitles no longer lose their words", "Scanned pages are read better, and an AI can read them with your own key (Settings, Integrations)", "A swipe from the edge of the screen goes back and no longer turns the page")

/** Day or night, and the colour of buttons and titles. */
@Composable
fun RoomChoices(model: AppModel) {
    val set = model.memory.settings
    Choice("Dark theme", "A light wall by day, a black one at night", set.night, false) { model.setNight(it) }
    Words("Colour of buttons and titles", 17.sp, weight = FontWeight.SemiBold)
    Colours("By day", DAYS, set.day, set.dayOwn, Color(0xFF2F6BDC), Color(0xFF7EB2FA), { c -> model.settings { it.copy(day = -1, dayOwn = c, night = false, darkPages = false) } }) { i -> model.settings { it.copy(day = i, night = false, darkPages = false) } }
    Colours("At night", NIGHTS, set.dark, set.darkOwn, Color(0xFFC8752E), Color(0xFFFFC078), { c -> model.settings { it.copy(dark = -1, darkOwn = c, night = true, darkPages = true) } }) { i -> model.settings { it.copy(dark = i, night = true, darkPages = true) } }
    Dial("Shine on the edges of the glass", set.edges, 0f..2f, { if (it < .02f) "None" else "${(it * 100).toInt()}%" }) { v -> model.settings { it.copy(edges = if (v < .02f) 0f else if (v in .95f..1.05f) 1f else v) } }
    Choice("Dim lights", "Darker shelves at night, for AMOLED screens", set.dim) { on -> model.settings { if (on) it.copy(dim = true, night = true, darkPages = true) else it.copy(dim = false) } }
}

/** Colours for the light under the shelves; null is white. */
private val LIGHTS = listOf("White" to null, "Warm white" to 0xFFFFDDB0, "Cool white" to 0xFFDCE8FF, "Candle" to 0xFFFFB866, "Gold" to 0xFFFFC93C, "Amber" to 0xFFFF8A2B, "Coral" to 0xFFFF7A59, "Red" to 0xFFFF4A3D, "Ruby" to 0xFFE0143C, "Rose" to 0xFFFF5C86, "Pink" to 0xFFFF6FB5, "Magenta" to 0xFFFF4FE0, "Purple" to 0xFFA468FF,
    "Violet" to 0xFF7C4DFF, "Indigo" to 0xFF4B4BFF, "Blue" to 0xFF4C7DFF, "Sky" to 0xFF45B6FF, "Ice" to 0xFF6FD0FF, "Turquoise" to 0xFF2FE0C8, "Mint" to 0xFF8CF5C6, "Green" to 0xFF57E07A, "Lime" to 0xFFB8F23A)

/** Ready-made light: the first colour, the second one, how they go together, and how bright they are. */
private class Mood(val name: String, val a: Long?, val b: Long?, val blend: Int, val power: Float = 1f)
private val MOODS = listOf(Mood("Plain white", null, null, 0), Mood("Candlelight", 0xFFFFA24D, 0xFFB03A1E, 1), Mood("Sunset", 0xFFFF6A3D, 0xFF7A35D8, 1, 1.05f), Mood("Neon", 0xFFFF2E7E, 0xFF2F5BFF, 2, 1.05f), Mood("Dusk", 0xFFFF5C9E, 0xFF4036C8, 1), Mood("Northern lights", 0xFF3DF2A0, 0xFF5A3DF0, 1),
    Mood("Deep sea", 0xFF35D0FF, 0xFF1433B8, 1), Mood("Forest", 0xFFB8E86A, 0xFF0E6E4A, 1), Mood("Cherry blossom", 0xFFFFB0CC, 0xFFC2348E, 1, .9f), Mood("Arcade", 0xFF27E0E6, 0xFFE838D8, 2), Mood("Fireside", 0xFFFF7A1F, 0xFF9C1414, 1), Mood("Moonlight", 0xFFCFE0FF, 0xFF2C4A9E, 1, .7f))

/** The strip of light under every shelf at night, with a piece of shelf to see it on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfLight(model: AppModel) {
    val set = model.memory.settings; val look = LocalLook.current; val light = LocalLight.current; var own by rememberSaveable { mutableStateOf(set.strip != null && LIGHTS.none { it.second?.toInt() == set.strip }) }
    var own2 by rememberSaveable { mutableStateOf(set.second != null && LIGHTS.none { it.second?.toInt() == set.second }) }
    fun pick(c: Int?) = model.settings { it.copy(strip = c, night = true, darkPages = true) }
    fun pick2(c: Int) = model.settings { it.copy(second = c, night = true, darkPages = true) }
    val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }; val blurs = remember { HashMap<Int, android.graphics.BlurMaskFilter>() }; val seen = remember(look) { look.at(1f) }
    CompositionLocalProvider(LocalLook provides seen) { BoxWithConstraints(Modifier.fillMaxWidth().height(if (seen.turns) 210.dp else 150.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black)) {
        val w = maxWidth.value; val at = listOf(w * .16f, w * .84f)
        for (i in 0..if (seen.turns) 1 else 0) CompositionLocalProvider(LocalLook provides seen.shelf(i)) { val y = 34f + i * 90; val here = seen.shelf(i)
            Brackets(y, at, 1f, false, { 0f }, Modifier.fillMaxSize()); androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawContext.canvas.save(); drawContext.canvas.translate(-14 * density, 0f); shelf(y, density, here, light.x, p, blurs, w + 28, -70f, if (seen.turns) 73f else 100f); drawContext.canvas.restore() }; Brackets(y, at, 1f, true, { 0f }, Modifier.fillMaxSize()) }
    } }
    val mood = MOODS.firstOrNull { it.a?.toInt() == set.strip && it.blend == set.blend && (it.blend == 0 || it.b?.toInt() == set.second) }
    Words("Moods", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for (m in MOODS) Lamps(m.name, Color(m.a ?: 0xFFF4F5F8), m.b?.let { Color(it) }, m.blend == 2, m === mood) {
        own = false; own2 = false; model.settings { it.copy(strip = m.a?.toInt(), second = m.b?.toInt() ?: it.second, blend = m.blend, power = m.power, night = true, darkPages = true) } } }
    val name = if (own) "Your own" else LIGHTS.firstOrNull { it.second?.toInt() == set.strip }?.first ?: mood?.name ?: "Your own"; Words("Colour: $name", 17.sp, weight = FontWeight.SemiBold)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for ((n, c) in LIGHTS) { val on = !own && c?.toInt() == set.strip; Bulb("$n light", c?.let { Color(it) } ?: Color(0xFFF4F5F8), on) { own = false; pick(c?.toInt()) } }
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

@Composable
fun SettingsScreen(model: AppModel, wide: Boolean, top: Dp, bottom: Dp, room: Backdrop) {
    val page = rememberBackdrop(room); val set = model.memory.settings; var back by remember { mutableStateOf<LocalDate?>(null) }; var file by remember { mutableStateOf<android.net.Uri?>(null) }; var credits by remember { mutableStateOf(false) }; var lang by rememberSaveable { mutableStateOf(model.narrator.lang) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(model::backUpTo) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(model::useFolder) }
    LaunchedEffect(back, file, credits) { model.asking = back != null || file != null || credits }; DisposableEffect(Unit) { onDispose { model.asking = false } }
    Box(Modifier.fillMaxSize()) {
        val pages = listOf<Triple<String, String, List<@Composable () -> Unit>>>(
            Triple("Appearance", Icons.brush, listOf(
                { Card("Look") { RoomChoices(model) } },
                { Card("Light under the shelves, at night") { ShelfLight(model) } },
                { Card("Shelves") { Words("Hold a book or an ornament to change it. Hold it and move your finger to carry it: along its shelf, to another shelf, or to the side of the screen for the next shelves. Tap a lamp or a candle to light it.", 16.sp); if (model.memory.things.isNotEmpty()) Flat("Put the ornaments back as they were") { model.resetThings() } } })),
            Triple("Reading", Icons.read, listOf(
                { Card("Your reading") { ThisWeek(model); Flat("History", icon = Icons.clock) { model.place = app.bookworm.Place.History } } },
                {
                    Card("Pages") {
                        Choice("Dark pages", "Light words on dark paper", set.darkPages) { on -> model.settings { it.copy(darkPages = on) } }
                        Words("Text size", 17.sp, weight = FontWeight.SemiBold); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { listOf("Small", "Medium", "Large", "Largest").forEachIndexed { i, n -> Flat(n, Modifier.weight(1f), pad = 2.dp, main = set.textSize == i, radius = 24.dp) { model.settings { it.copy(textSize = i) } } } }
                        Words("Arabic, Urdu and Persian letters", 17.sp, weight = FontWeight.SemiBold); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Hands.NAMES.forEachIndexed { i, n -> Flat(n, Modifier.weight(1f), pad = 2.dp, main = set.hand == i, radius = 24.dp) { model.settings { it.copy(hand = i) } } } }
                        Choice("Keep the screen on", "While a book is open", set.awake) { on -> model.settings { it.copy(awake = on) } }
                        Choice("Open my last book", "Start the app on the page you left", set.resume) { on -> model.settings { it.copy(resume = on) } }
                    }
                },
                { Card("Sections") { SortSettings(model) } },
                { Card("Book details and covers") { LookUpSettings(model) } },
                { Card("Dictionary") { Words("Hold any word in a book to see its meaning. It works without the internet.", 16.sp) } })),
            Triple("Narrator", Icons.speak, narratorSettings(model, lang) { lang = it }),
            Triple("Integrations", Icons.look, integrationSettings(model)),
            Triple("Backup and update", Icons.file, listOf(
                {
                    Card("Backup") {
                        Words("Your place in every book, highlights, bookmarks, history, awards and covers are saved on this device as you go. A backup file also holds the books themselves.", 16.sp)
                        MainButton(if (model.working) "Working…" else "Save a backup file", Modifier.fillMaxWidth(), Icons.file) { if (!model.working) save.launch("Bookworm backup ${LocalDate.now()}.zip") }
                        Flat("Restore from a file", Modifier.fillMaxWidth().height(54.dp), radius = 27.dp) { if (!model.working) load.launch(arrayOf("application/zip", "application/octet-stream")) }
                        Choice("Back up every day", "Kept inside the app, the last 7 days you read", set.daily) { on -> model.settings { it.copy(daily = on) } }
                        if (set.daily) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            val tree = set.folder?.let { android.net.Uri.decode(it).substringAfterLast(':').substringAfterLast('/').ifEmpty { "Chosen folder" } }
                            Column(Modifier.weight(1f)) { Words(if (tree == null) "Also keep a copy in a folder" else "Copies go to “$tree”", 17.sp, weight = FontWeight.SemiBold); Words("That copy stays if the app is removed", 15.sp, color = LocalLook.current.soft) }
                            if (tree == null) Flat("Choose") { folder.launch(null) } else Flat("Stop") { model.useFolder(null) }
                        }
                        if (model.backups.isNotEmpty()) { Words("Go back to a day", 17.sp, Modifier.padding(top = 6.dp), weight = FontWeight.SemiBold); model.backups.forEach { d -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Words(name(d), 16.sp); Flat("Restore") { back = d } } } }
                    }
                },
                {
                    Card("Update") {
                        val here = androidx.compose.ui.platform.LocalContext.current; val version = remember { try { here.packageManager.getPackageInfo(here.packageName, 0).versionName } catch (_: Exception) { null } ?: "" }
                        Words("This is Bookworm $version", 17.sp, weight = FontWeight.SemiBold); Words("To update, open the newer app file over this one. Your books, places and voices stay.", 16.sp)
                        Words("New in this version", 17.sp, Modifier.padding(top = 6.dp), weight = FontWeight.SemiBold); NEWS.forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Words("•", 16.sp); Words(it, 16.sp) } }
                    }
                })),
            Triple("About", Icons.info, listOf({ Card("Credits") { Words("Where the voices, music, words and letters come from.", 16.sp); Flat("Show the credits") { credits = true } } })),
            Triple("Help", Icons.captions, helpSettings(model)),
        )
        val at = model.settingsTab.coerceIn(pages.indices); fun turn(i: Int) { model.settingsTab = i; model.narrator.hushTune() }
        DisposableEffect(Unit) { onDispose { model.narrator.hushTune() } }
        Screen("Settings", wide, top, null, page, 1080.dp) {
            val body: @Composable (Modifier) -> Unit = { m ->
                val state = rememberSaveable(at, saver = androidx.compose.foundation.lazy.LazyListState.Saver) { androidx.compose.foundation.lazy.LazyListState() }
                LazyColumn(m.fillMaxSize(), state, contentPadding = PaddingValues(18.dp, 4.dp, 18.dp, bottom + 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { pages[at].third.forEachIndexed { i, c -> item("$at-$i") { c() } } }
            }
            if (wide) Row(Modifier.fillMaxSize()) {
                Column(Modifier.padding(start = 18.dp, top = 4.dp).width(250.dp).sheet(32.dp).padding(10.dp), Arrangement.spacedBy(4.dp)) {
                    pages.forEachIndexed { i, (n, icon, _) ->
                        val look = LocalLook.current; val j = rememberJelly()
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).jelly(j, .08f).clip(RoundedCornerShape(24.dp)).background(if (i == at) look.bar1.copy(alpha = if (look.isNight) .30f else .18f) else Color.Transparent).tap(n) { turn(i) }.semantics { selected = i == at }.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icon(icon, color = if (i == at) look.bar1 else look.text, size = 23.dp); Words(n, 17.sp, weight = FontWeight.SemiBold) }
                    }
                }
                body(Modifier.weight(1f))
            } else { Chips(pages.map { it.first }, at, Modifier.padding(bottom = 6.dp), padding = 18.dp) { turn(it) }; body(Modifier) }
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
