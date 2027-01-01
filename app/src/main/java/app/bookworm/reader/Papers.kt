package app.bookworm.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import app.bookworm.AppModel
import app.bookworm.data.Settings
import app.bookworm.ui.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The papers and inks a book can be read in. */
object Papers {
    val DAY = listOf("Paper" to 0xFFFFFEFB.toInt(), "Cream" to 0xFFF7EDD8.toInt(), "Sepia" to 0xFFE9D7B5.toInt(), "Rose" to 0xFFF6E2E0.toInt(), "Mint" to 0xFFDDECDC.toInt(), "Sky" to 0xFFDBE8F2.toInt(), "Grey" to 0xFFD8D9DC.toInt())
    val NIGHT = listOf("Night" to 0xFF17181B.toInt(), "Black" to 0xFF000000.toInt(), "Grey" to 0xFF3A3B3F.toInt(), "Cocoa" to 0xFF54473A.toInt(), "Coffee" to 0xFF2B221A.toInt(), "Forest" to 0xFF1C3026.toInt(), "Sea" to 0xFF22323F.toInt())
    val INK = listOf("Black" to 0xFF000000.toInt(), "Grey" to 0xFF55585F.toInt(), "Brown" to 0xFF4A2F1B.toInt(), "Blue" to 0xFF1F3A7A.toInt(), "Green" to 0xFF1E4D36.toInt(), "Red" to 0xFF7A1F27.toInt())
    val LIGHT = listOf("White" to 0xFFFFFFFF.toInt(), "Dim" to 0xFF8E9198.toInt(), "Amber" to 0xFFE5B06A.toInt(), "Cream" to 0xFFE9DCC0.toInt(), "Green" to 0xFF9CCBA6.toInt(), "Blue" to 0xFFA3BFE6.toInt())
    /** 0 for the usual paper, so that nothing has to be drawn anew for it. */
    fun tone(s: Settings): Int { val c = (if (s.darkPages) NIGHT.getOrNull(s.paperDark) else DAY.getOrNull(s.paper))?.second ?: 0; val usual = (if (s.darkPages) s.paperDark else s.paper) == 0
        return if (s.darkPages && s.deep > 0f) ColorUtils.blendARGB(if (c == 0) NIGHT[0].second else c, android.graphics.Color.BLACK, s.deep) else if (usual) 0 else c }
    /** Below the darkest light the screen has, a veil goes over the page. */
    fun dusk(glow: Float?) = if (glow == null || glow >= .2f) 0f else (1 - glow / .2f) * .68f
}

/** The screen's own light, for as long as this is shown. */
@Composable
internal fun Brightness(glow: Float?) {
    val a = LocalContext.current.let { var c = it; while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext; c as? android.app.Activity }
    DisposableEffect(glow) { fun put(v: Float) { a?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = v } } }
        put(glow?.let { ((it - .2f) / .8f).coerceIn(.01f, 1f) } ?: android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE); onDispose { put(android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Drops(title: String, colours: List<Pair<String, Int>>, now: Int, own: Pair<String, Color>? = null, onPick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val look = LocalLook.current; val name = if (now < 0) own?.first.orEmpty() else colours.getOrNull(now)?.first.orEmpty()
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Words(title, 17.sp, weight = FontWeight.SemiBold); Words(name, 16.sp, weight = FontWeight.SemiBold, color = look.title) }
    FlowRow(Modifier.fillMaxWidth()) { for (i in (if (own != null) -1 else 0) until colours.size) { val c = if (i < 0) own!!.second else Color(colours[i].second); val n = if (i < 0) own!!.first else colours[i].first; val j = rememberJelly()
        Canvas(Modifier.size(48.dp).jelly(j, .16f).tap("$title: $n") { onPick(i) }.semantics { selected = i == now }) { val r = 16.dp.toPx(); if (i == now) drawCircle(look.bar1, r + 4.dp.toPx(), style = Stroke(2.5.dp.toPx())); drawCircle(c, r); drawCircle(look.text.copy(alpha = .28f), r, style = Stroke(1.dp.toPx())); if (i < 0) drawCircle(look.text.copy(alpha = .6f), 3.dp.toPx()) } } }
}

/** How the open book looks: its letters or how near it is, its light and paper, and how its pages behave. */
@Composable
internal fun ColumnScope.LookPanel(model: AppModel, book: app.bookworm.data.Book, drawn: Boolean, glass: Loupe, both: Boolean, wide: () -> Float?, onGoTo: () -> Unit, onMark: (() -> Unit)?, onBack: () -> Unit) {
    val s = model.memory.settings; val scope = rememberCoroutineScope(); val look = LocalLook.current; val mid = Offset(glass.size.width / 2, 0f); val pdf = book.format == app.bookworm.data.Format.PDF && !book.comic
    val tabs = if (book.comic) listOf("Light", "Page") else listOf(if (drawn) "Zoom" else "Text", "Light", "Page"); var tab by androidx.compose.runtime.saveable.rememberSaveable(book.id) { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Heading("Reading view", 21.sp, Modifier.weight(1f), color = look.text); RoundButton(Icons.close, "Close reading view", tone = look.chip) { onBack() } }
    Segments(tabs, tab.coerceAtMost(tabs.lastIndex), Modifier.fillMaxWidth()) { tab = it }
    when (tabs[tab.coerceAtMost(tabs.lastIndex)]) {
        "Zoom" -> {
            if (s.comic == 0 || !book.comic) Slide("Zoom", glass.zoom, 1f..Loupe.MOST, 50, ::percent) { glass.near(it) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Flat("Whole page", Modifier.weight(1f), pad = 4.dp, main = glass.zoom < 1.04f) { scope.launch { glass.to(1f, mid) } }; Flat("Fill the width", Modifier.weight(1f), pad = 4.dp) { wide()?.let { w -> scope.launch { glass.to(w, mid) } } } }
            Words("Or use two fingers on the page, or tap it twice. Then move it with one finger.", 15.sp, color = look.soft)
            if (pdf) Choice("Cut off the white edges", "The print fills the page", s.trim) { on -> model.settings { it.copy(trim = on) } }
        }
        "Text" -> {
            Slide("Text size", size(s), 12f..48f, 36, { "${it.roundToInt()}" }) { v -> model.settings { it.copy(points = v.roundToInt()) } }
            Slide("Space between lines", s.lead, .8f..1.8f, 20, ::percent) { v -> model.settings { it.copy(lead = v) } }
            Slide("Side margins", s.margin, .2f..3f, 28, ::percent) { v -> model.settings { it.copy(margin = v) } }
            Words("Font", 16.sp, weight = FontWeight.SemiBold)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { FACES.forEachIndexed { i, n -> Flat(n, main = i == s.type, pad = 20.dp) { model.settings { it.copy(type = i) } } } }
            Words("Easy uses wide, open letters that are simpler to tell apart.", 15.sp, color = look.soft)
            Slide("Stronger letters", s.strong, 0f..1f, 20, { if (it < .01f) "Off" else percent(it) }) { v -> model.settings { it.copy(strong = v) } }
        }
        "Light" -> {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Words("Dark pages", 16.sp, weight = FontWeight.SemiBold); NightSwitch(s.darkPages, "Dark pages") { on -> model.settings { it.copy(darkPages = on) } } }
            if (s.darkPages) { Drops("Page", Papers.NIGHT, s.paperDark) { i -> model.settings { it.copy(paperDark = i) } }
                if (s.paperDark != 1) Slide("Darker black", s.deep, 0f..1f, 20, ::percent) { v -> model.settings { it.copy(deep = v) } }
                Drops("Text", Papers.LIGHT, Papers.LIGHT.indexOfFirst { it.second == s.inkDark }, "Usual" to Color(Pages.ink(true))) { i -> model.settings { it.copy(inkDark = Papers.LIGHT.getOrNull(i)?.second) } }
            } else { Drops("Page", Papers.DAY, s.paper) { i -> model.settings { it.copy(paper = i) } }
                Drops("Text", Papers.INK, Papers.INK.indexOfFirst { it.second == s.ink }, "Usual" to Color(Pages.ink(false))) { i -> model.settings { it.copy(ink = Papers.INK.getOrNull(i)?.second) } } }
            Bright(model)
            Slide("Warm light", s.warm, 0f..1f, 20, { if (it < .01f) "Off" else percent(it) }) { v -> model.settings { it.copy(warm = v) } }
            Choice("Warmer after sunset", "From 7 in the evening to 7 in the morning", s.sunset) { on -> model.settings { it.copy(sunset = on) } }
        }
        else -> {
            Flat("Go to page", Modifier.fillMaxWidth(), Icons.search, radius = 24.dp, onClick = onGoTo)
            if (onMark != null) Flat("Next bookmark", Modifier.fillMaxWidth(), Icons.mark, radius = 24.dp, onClick = onMark)
            if (both) Choice("Two pages side by side", "", !s.single) { on -> model.settings { it.copy(single = !on) } }
            if (!book.comic) Choice("Reading ruler", "A clear band to follow the lines with. Pull it by its handle", s.ruler) { on -> model.settings { it.copy(ruler = on) } }
            Choice("Page sound", "A rustle when a page turns", s.sound) { on -> model.settings { it.copy(sound = on) } }
            Choice("Keep the screen on", "", s.awake) { on -> model.settings { it.copy(awake = on) } }
            Choice("Volume buttons turn pages", "", s.keys) { on -> model.settings { it.copy(keys = on) } }
        }
    }
    Box(Modifier.heightIn(min = 48.dp).tap("Back to the usual look") { glass.reset(); model.settings { it.copy(paper = 0, paperDark = 0, ink = null, inkDark = null, strong = 0f, deep = 0f, glow = null, warm = 0f, points = 0, lead = 1f, margin = 1f, trim = false, type = 0, single = false, ruler = false) } }, Alignment.CenterStart) { Words("Back to the usual look", 16.sp, weight = FontWeight.Bold, color = look.title) }
}

internal val FACES = listOf("Book", "Clear", "Easy")
private fun percent(v: Float) = "${(v * 100).roundToInt()}%"

/** How bright the screen is while a book is open. */
@Composable
internal fun Bright(model: AppModel, usual: String = "As the device") {
    val s = model.memory.settings
    Slide("Brightness", s.glow ?: .6f, 0f..1f, 50, { if (s.glow == null && it == .6f) usual else percent(it) }) { v -> model.settings { it.copy(glow = v) } }
    if (s.glow != null) Flat("Use the device’s brightness") { model.settings { it.copy(glow = null) } }
}

/** How a comic is shown: the choices that stand under its pages. */
@Composable
internal fun ComicPanel(model: AppModel, book: app.bookworm.data.Book, glass: Loupe, wide: Boolean) {
    val s = model.memory.settings; val look = LocalLook.current
    val way = @Composable { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { if (wide) Words("Show the comic as", 16.sp, weight = FontWeight.SemiBold)
        Segments(listOf("Pages", "Panels", "Long strip"), s.comic, Modifier.fillMaxWidth()) { i -> glass.reset(); model.settings { it.copy(comic = i) } }
        if (wide) Words(listOf("Turn the pages like a book.", "Each drawing fills the screen. Tap the right side for the next one.", "Scroll down from page to page.")[s.comic], 14.sp, color = look.soft) } }
    val zoom = @Composable { if (s.comic == 0) Slide("Zoom", glass.zoom, 1f..Loupe.MOST, 50, ::percent) { glass.near(it) } }
    val side = @Composable { Choice("Right to left, for manga", "", book.rtl) { on -> model.openFrom(book, on) } }
    val edges = @Composable { if (s.comic != 2) Choice("Cut off white edges", "", s.trim) { on -> model.settings { it.copy(trim = on) } } }
    if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp)) { Box(Modifier.weight(1.1f)) { way() }; Column(Modifier.weight(1f)) { zoom(); side() }; Column(Modifier.weight(1f)) { Bright(model); edges() } }
    else { way(); if (s.comic == 0) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp)) { Box(Modifier.weight(1f)) { zoom() }; Column(Modifier.weight(1f)) { Bright(model, "Usual") } } else Bright(model); side(); edges() }
}

/** The band over the line being read; what is above and below it steps back. */
@Composable
internal fun Ruler(line: Dp) {
    var at by androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(.3f) }; val look = LocalLook.current; val veil = look.wall.copy(alpha = .62f)
    BoxWithConstraints(Modifier.fillMaxSize()) { val H = constraints.maxHeight.toFloat(); val high = line * 2.6f
        Canvas(Modifier.fillMaxSize()) { val y = at * size.height; val h = high.toPx() / 2; drawRect(veil, size = Size(size.width, (y - h).coerceAtLeast(0f))); drawRect(veil, Offset(0f, y + h), Size(size.width, (size.height - y - h).coerceAtLeast(0f))); val w = 1.5.dp.toPx(); drawRect(look.bar1.copy(alpha = .55f), Offset(0f, y - h), Size(size.width, w)); drawRect(look.bar1.copy(alpha = .55f), Offset(0f, y + h - w), Size(size.width, w)) }
        Box(Modifier.align(Alignment.TopCenter).offset { androidx.compose.ui.unit.IntOffset(0, (at * H + high.toPx() / 2 - 24.dp.toPx()).roundToInt()) }.size(64.dp, 48.dp).pointerInput(H) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; at = (at + (c.position.y - c.previousPosition.y) / H).coerceIn(.06f, .94f); c.consume(); if (!c.pressed) break } } }.semantics { contentDescription = "Move the reading ruler" }, Alignment.Center) { Box(Modifier.size(44.dp, 22.dp).background(look.bar1, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { Canvas(Modifier.size(18.dp, 8.dp)) { for (i in 0..1) drawLine(Color.White, Offset(0f, i * size.height), Offset(size.width, i * size.height), 2.dp.toPx()) } } }
    }
}

/** After seven in the evening and before seven in the morning, if the reader wants warmer light then. */
@Composable
internal fun warmth(s: Settings): Float { val late by produceState(late()) { while (true) { kotlinx.coroutines.delay(60_000); value = late() } }; return if (s.sunset && late) maxOf(s.warm, .45f) else s.warm }
private fun late() = java.time.LocalTime.now().hour.let { it >= 19 || it < 7 }

/** Asks for the number of a page. */
@Composable
internal fun GoTo(at: Int, count: Int, onClose: () -> Unit, onGo: (Int) -> Unit) {
    val look = LocalLook.current; var t by remember { mutableStateOf(TextFieldValue("$at", TextRange(0, "$at".length))) }; val n = t.text.toIntOrNull()?.takeIf { it in 1..count }; val focus = remember { FocusRequester() }; LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f)).tap("Close", onClose).imePadding(), Alignment.Center) {
        Column(Modifier.padding(24.dp).widthIn(max = 380.dp).fillMaxWidth().sheet(30.dp, look.panel, blur = 9.dp, depth = 40.dp).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(22.dp), Arrangement.spacedBy(14.dp)) {
            Heading("Go to page", 22.sp)
            Box(Modifier.fillMaxWidth().height(64.dp).clip(androidx.compose.foundation.shape.CircleShape).background(look.chip), Alignment.Center) {
                BasicTextField(t, { v -> t = v.copy(text = v.text.filter(Char::isDigit).take(6)) }, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Page number" }, singleLine = true, textStyle = TextStyle(look.text, 28.sp, FontWeight.SemiBold, fontFamily = Type.figtree, textAlign = TextAlign.Center), cursorBrush = SolidColor(look.text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { n?.let(onGo) })) }
            Words(if (n != null || t.text.isEmpty()) "From 1 to $count" else "This book has pages 1 to $count.", 16.sp, color = if (n != null || t.text.isEmpty()) look.soft else look.title)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Flat("Cancel", Modifier.weight(1f), radius = 24.dp, onClick = onClose); Flat("Go", Modifier.weight(1f), radius = 24.dp, main = true) { n?.let(onGo) } }
        }
    }
}
