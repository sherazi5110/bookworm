package app.bookworm.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.data.Book
import app.bookworm.data.CoverStyle
import app.bookworm.data.Extra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val DYES = listOf(0xFF7B1F2B, 0xFFB4532A, 0xFFD98E2B, 0xFFE8C96A, 0xFF8A5A1E, 0xFF4A2F1B, 0xFF2B5A4A, 0xFF5E7D3A, 0xFF2F6F7E, 0xFF1F4E79, 0xFF23305E, 0xFF4A2D52, 0xFF9B5C86, 0xFFE3B7B0, 0xFFF1E6CF, 0xFFB9BEC6, 0xFF4B4F57, 0xFF17181B).map { it.toInt() }
private val INKS = listOf(0xFFE9C678, 0xFFF6E2A0, 0xFFFFFFFF, 0xFFF1E6CF, 0xFFD9DEE6, 0xFFB87333, 0xFFC8452F, 0xFF2F6F7E, 0xFF1F4E79, 0xFF4A2F1B, 0xFF17181B).map { it.toInt() }

/** The bindery: change what a book is bound in, its colour, lettering, spine, metal corners and what is stamped on it. */
@Composable
fun Studio(model: AppModel, book: Book, wide: Boolean, width: Dp, height: Dp, top: Dp, bottom: Dp) {
    var s by remember { mutableStateOf(book.style ?: CoverStyle()) }; var tab by remember { mutableIntStateOf(0) }; var chosen by remember { mutableIntStateOf(-1) }; val look = LocalLook.current; val scope = rememberCoroutineScope()
    var leave by remember { mutableStateOf(false) }; val changed = s != (book.style ?: CoverStyle()); val quit = { if (changed) leave = true else model.editing = null }
    BackHandler { if (leave) leave = false else quit() }
    // four kinds of change; the longer ones have parts
    val kinds = listOf("Picture" to listOf(0 to "Picture", 1 to "Texture"), "Colour" to listOf(2 to "Colour"), "Words" to listOf(3 to "Front", 4 to "Spine"), "Details" to listOf(5 to "Patterns", 6 to "Corners", 7 to "Elements")); val kind0 = kinds.indexOfFirst { k -> k.second.any { it.first == tab } }; val drawnOn = s.drawing && (s.photo != null || book.coverPath != null)
    val preview: @Composable (Modifier) -> Unit = { mod ->
        BoxWithConstraints(mod, Alignment.Center) {
            val dens = LocalDensity.current; val shade = remember { Shade() }; val ratio = book.widthMm.toFloat() / book.heightMm; val thick = (book.thicknessMm / book.heightMm).coerceIn(.09f, .3f)
            val h = minOf(maxHeight - 52.dp, (maxWidth - 90.dp) / (ratio + thick)); val w = h * ratio; val t = h * thick; val hp = with(dens) { h.roundToPx() }; val wp = with(dens) { w.roundToPx() }; val tp = with(dens) { t.roundToPx() }
            val pictures = LocalPictures.current; var front by remember { mutableStateOf<Bitmap?>(null) }; var side by remember { mutableStateOf<Bitmap?>(null) }
            // always draw the newest change and skip any that were overtaken
            LaunchedEffect(hp) { snapshotFlow { s }.conflate().collect { now -> withContext(Dispatchers.Default) { val f = pictures.cover(book, wp, hp, 0, now); val b = pictures.cover(book, wp, hp, tp, now); f to b }.let { front = it.first; side = it.second } } }
            val sp = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
            Canvas(Modifier.padding(horizontal = 20.dp).fillMaxWidth().offset(y = h / 2 + 15.dp).requiredHeight(150.dp).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) { thinShelf(60.dp.toPx(), density, look, sp, size.width / density, 0f, 88f) }
            CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (book.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                val face = Modifier.drawBehind { shade.cast(this, size, 4f, look.shadow.copy(alpha = .6f), 18.dp, 30.dp, (-5).dp); shade.cast(this, size, 4f, Color.Black.copy(alpha = .3f), 3.dp, 6.dp, 0.dp) }
                val slide = Modifier.pointerInput(tab) { if (tab == 3 || tab == 4) detectDragGestures { c, by -> c.consume(); s = s.copy(sideY = (s.sideY + by.y / (size.height * .42f)).coerceIn(0f, 1f)) } }
                Box(Modifier.size(t, h).then(slide).then(face)) { side?.let { Image(it.asImageBitmap(), "Spine", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } }
                Box(Modifier.size(w, h).then(face).drawWithContent {
                    drawContent()
                    s.extras.getOrNull(chosen)?.takeIf { tab == 7 }?.let { e -> val q = size.width * e.size / 2 + 6.dp.toPx(); val c = Offset(e.x * size.width, e.y * size.height); rotate(e.turn, c) { drawRoundRect(Color.White, c - Offset(q, q), Size(q * 2, q * 2), CornerRadius(8.dp.toPx()), style = Stroke(2.dp.toPx())); drawRoundRect(look.bar1, c - Offset(q, q), Size(q * 2, q * 2), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx())) } }
                }.pointerInput(tab) {
                    if (tab == 3) detectDragGestures { c, by -> c.consume(); s = s.copy(showTitle = true, titleX = (s.titleX + by.x / size.width).coerceIn(0f, 1f), titleY = (s.titleY + by.y / (size.height * .8f)).coerceIn(0f, 1f), title = s.title ?: book.title) }
                    if (tab == 7) awaitEachGesture {
                        val d = awaitFirstDown(); val W = size.width.toFloat(); val H = size.height.toFloat()
                        val hit = s.extras.indices.lastOrNull { i -> val e = s.extras[i]; val r = (W * e.size / 2).coerceAtLeast(26.dp.toPx()); (Offset(e.x * W, e.y * H) - d.position).let { abs(it.x) < r && abs(it.y) < r } }; if (hit != null) chosen = hit else { chosen = -1; return@awaitEachGesture }
                        while (true) {
                            val ev = awaitPointerEvent(); val pan = ev.calculatePan(); val z = ev.calculateZoom(); val r = ev.calculateRotation(); val i = chosen
                            if (i in s.extras.indices) s = s.copy(extras = s.extras.mapIndexed { n, e -> if (n != i) e else e.copy(x = (e.x + pan.x / W).coerceIn(0f, 1f), y = (e.y + pan.y / H).coerceIn(0f, 1f), size = (e.size * z).coerceIn(.08f, 1.2f), turn = (e.turn + r) % 360) })
                            ev.changes.forEach { it.consume() }; if (ev.changes.none { it.pressed }) break
                        }
                    }
                }) { front?.let { Image(it.asImageBitmap(), "Front cover", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } }
            } }
        }
    }
    val controls: @Composable (Modifier) -> Unit = { mod ->
        val round = if (wide) androidx.compose.foundation.shape.RoundedCornerShape(28.dp) else androidx.compose.foundation.shape.RoundedCornerShape(28.dp, 28.dp, 0.dp, 0.dp)
        Column(mod.sheet(28.dp, look.panel, blur = 5.dp).clip(round)) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) { kinds.forEachIndexed { i, (n, parts) -> Flat(n, Modifier.weight(1f).semantics { selected = i == kind0 }, main = i == kind0, pad = 4.dp) { if (i != kind0) tab = parts[0].first } } }
            kinds[kind0].second.takeIf { it.size > 1 }?.let { parts -> Segments(parts.map { it.second }, parts.indexOfFirst { it.first == tab }, Modifier.padding(horizontal = 18.dp, vertical = 6.dp).fillMaxWidth()) { tab = parts[it].first } }
            Column(Modifier.weight(1f).verticalScroll(remember(tab) { androidx.compose.foundation.ScrollState(0) }).padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 26.dp + if (wide) 0.dp else bottom), Arrangement.spacedBy(14.dp)) {
                when (tab) {
                    0 -> {
                        val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { model.addPicture(u)?.let { s = s.copy(photo = it, drawing = true) } } }
                        Words(if (s.photo != null) "Your own picture is on the front." else if (book.coverPath != null) "This is the cover that came with the book." else "This book came without a cover picture.", 16.sp)
                        MainButton("Add a new cover photo", Modifier.fillMaxWidth(), Icons.picture) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        GlassButton("Find a cover online", Modifier.fillMaxWidth()) { model.finding = AppModel.Finding(book, true) { p -> s = s.copy(photo = p, drawing = true) } }
                        if (s.photo != null) GlassButton(if (book.coverPath != null) "Use the book's own cover" else "Take the photo off", Modifier.fillMaxWidth()) { s = s.copy(photo = null) }
                        if (book.coverPath != null || s.photo != null) Choice("Cover picture", listOf(true to "Show", false to "Hide"), s.drawing) { s = s.copy(drawing = it) } else Choice("Emblem", listOf(true to "Show", false to "Hide"), s.drawing) { s = s.copy(drawing = it) }
                        Words("The photo is cut to the book's shape, never stretched. Leather, cloth, gold and the other textures go over it.", 15.sp, color = look.soft)
                    }
                    1 -> {
                        Dial("Texture size", s.grain, .25f..3f, { "${(it * 100).roundToInt()}%" }) { s = s.copy(grain = it) }
                        Dial("Texture strength", s.strength, 0f..2f, { "${(it * 100).roundToInt()}%" }) { s = s.copy(strength = it) }
                        Dial("Wear and tear", s.wear ?: 0f, 0f..1f, { if (s.wear == null) "As it came" else if (it < .03f) "None" else "${(it * 100).roundToInt()}%" }) { s = s.copy(wear = it) }
                        val has = s.photo != null || book.coverPath != null; Words(if (has && s.drawing) "Each texture goes over the cover and lets it show through." else "Each texture is the cover itself, as there is no picture.", 15.sp, color = look.soft)
                        Grid(MATERIALS.size + 1, 92.dp) { i ->
                            val id = MATERIALS.getOrNull(i - 1); val bare = CoverStyle(binding = id?.first, color = s.color, showTitle = false, drawing = has && s.drawing, photo = s.photo)
                            Pick(id?.second ?: if (has) "None" else "As it came", s.binding == id?.first, { s = s.copy(binding = id?.first) }) { val px = with(LocalDensity.current) { 74.dp.roundToPx() }; picture("${book.id}m${id?.first}${s.color}${bare.drawing}${s.photo}$px") { cover(book, px, px * 5 / 4, 0, bare) }?.let { Image(it, null, Modifier.size(74.dp, 92.dp)) } }
                        }
                    }
                    2 -> {
                        Swatches("Cover colour", DYES, s.color, "As it came") { s = s.copy(color = it, tint = if (it == null) 0f else if (drawnOn && s.tint == 0f) .7f else s.tint) }
                        if (drawnOn && s.color != null) Dial("Strength", s.tint, 0f..1f, { if (it < .02f) "Only the spine" else "${(it * 100).roundToInt()}%" }) { s = s.copy(tint = if (it < .02f) 0f else it) }
                        Mixer(s.color ?: book.color) { s = s.copy(color = it, tint = if (drawnOn && s.tint == 0f && s.color == null) .7f else s.tint) }
                    }
                    3 -> {
                        val pic = s.drawing && (s.photo != null || book.coverPath != null); val seen = s.titled(pic)
                        Choice("Title", listOf(true to "Show", false to "Hide"), seen) { s = if (it) s.copy(showTitle = true, title = if (pic) s.title ?: book.title else s.title) else s.copy(showTitle = false) }
                        if (seen) {
                            Words("Drag the title on the cover to put it where you like.", 16.sp)
                            Field("Words on the cover", s.title ?: book.title) { s = s.copy(title = it.take(80)) }
                            Dial("Size", s.titleSize, .4f..2.2f, { "${(it * 100).roundToInt()}%" }) { s = s.copy(titleSize = it) }
                            Dial("Height on the cover", s.titleY, 0f..1f, { if (it < .1f) "Top" else if (it > .9f) "Bottom" else "${(it * 100).roundToInt()}%" }) { s = s.copy(titleY = it) }
                            Dial("Across the cover", s.titleX, 0f..1f, { if (abs(it - .5f) < .02f) "Middle" else if (it < .1f) "Left" else if (it > .9f) "Right" else "${(it * 100).roundToInt()}%" }) { s = s.copy(titleX = if (abs(it - .5f) < .02f) .5f else it) }
                            Swatches("Lettering colour", INKS, s.ink, "Automatic") { s = s.copy(ink = it) }
                            FontList(model, s.title?.ifBlank { null } ?: book.title, s.font) { s = s.copy(font = it) }
                        }
                    }
                    4 -> {
                        val own = s.sideTitle; var last by remember { mutableStateOf(own?.ifEmpty { null } ?: s.title ?: book.title) }
                        Choice("Words on the spine", listOf(0 to "Same as cover", 1 to "Its own", 2 to "None"), if (own == null) 0 else if (own.isEmpty()) 2 else 1) { s = s.copy(sideTitle = when (it) { 0 -> null; 1 -> last; else -> "" }) }
                        if (own != null && own.isNotEmpty()) Field("Title on the spine", own) { v -> last = v.take(80).ifEmpty { " " }; s = s.copy(sideTitle = last) }
                        Field("Second line, such as the author", s.sideNote ?: "") { s = s.copy(sideNote = it.take(60).ifEmpty { null }) }
                        if (s.sideNote == null && book.author.isNotBlank()) GlassButton("Add ${book.author}") { s = s.copy(sideNote = book.author) }
                        if (own == null || own.isNotEmpty() || s.sideNote != null) {
                            Choice("Direction", listOf(0 to "Automatic", 1 to "Down", 2 to "Up", 3 to "Across"), s.sideWay) { s = s.copy(sideWay = it) }
                            Words("Drag the title along the spine to move it.", 16.sp)
                            Dial("Place of the title", s.sideY, 0f..1f, { if (abs(it - .5f) < .03f) "Middle" else if (it < .1f) "Top" else if (it > .9f) "Bottom" else "${(it * 100).roundToInt()}%" }) { s = s.copy(sideY = if (abs(it - .5f) < .03f) .5f else it) }
                            Dial("Lettering size", s.sideSize, .5f..1.6f, { "${(it * 100).roundToInt()}%" }) { s = s.copy(sideSize = it) }
                            Swatches("Lettering colour", INKS, s.sideInk, "Same as cover") { s = s.copy(sideInk = it) }
                        }
                        Choice("Style", listOf("none" to "Plain", "line" to "Lines", "double" to "Double lines", "ribs" to "Raised ribs", "caps" to "Metal caps"), s.bands) { s = s.copy(bands = it) }
                        SpineDesigns(s) { s = it }
                        FontList(model, own?.trim()?.ifEmpty { null } ?: s.title?.ifBlank { null } ?: book.title, s.sideFont, "Same as cover") { s = s.copy(sideFont = it) }
                    }
                    5 -> CoverDesigns(s) { s = it }
                    6 -> {
                        if (s.corner >= 0) Dial("Size", s.cornerSize, .08f..0.32f, { "${(it * 100).roundToInt()}%" }) { s = s.copy(cornerSize = it) }
                        Grid(17, 84.dp) { i -> Pick(if (i == 0) "None" else "", s.corner == i - 1, { s = s.copy(corner = i - 1) }, "Corner $i") { if (i == 0) Icon(Icons.close, size = 30.dp) else picture("corner${i - 1}") { corner(i - 1).copy(Bitmap.Config.ARGB_8888, false) }?.let { Image(it, null, Modifier.size(62.dp)) } } }
                    }
                    else -> {
                        val e = s.extras.getOrNull(chosen); fun edit(f: (Extra) -> Extra) { s = s.copy(extras = s.extras.mapIndexed { n, x -> if (n == chosen) f(x) else x }) }
                        if (e != null) {
                            Dial("Size", e.size, .08f..1.2f, { "${(it * 100).roundToInt()}%" }) { v -> edit { it.copy(size = v) } }
                            Dial("Turn", (e.turn + 540) % 360 - 180, -180f..180f, { "${it.roundToInt()}°" }) { v -> edit { it.copy(turn = v) } }
                            if (e.kind in STAMPS) Swatches("Foil colour", INKS, e.color, "Same as title") { v -> edit { it.copy(color = v) } }
                            GlassButton("Remove") { s = s.copy(extras = s.extras.filterIndexed { n, _ -> n != chosen }); chosen = -1 }
                        } else Words(if (s.extras.isEmpty()) "Pick something to put on the cover." else "Tap something on the cover to move or change it. Two fingers make it bigger or turn it.", 16.sp)
                        val add = { x: Extra -> s = s.copy(extras = (s.extras + x).takeLast(12)); chosen = s.extras.lastIndex }
                        val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { model.addPicture(u)?.let { add(Extra(it, size = .7f)) } } }
                        MainButton("Add a picture", icon = Icons.add) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        var kind by remember { mutableIntStateOf(DESIGNS.lastIndex) }; val names = DESIGNS.filter { it.stamps.isNotEmpty() }
                        Label("Ornaments"); Chips(names.map { it.name } + "Robots", kind) { kind = it }
                        val kinds = if (kind == names.size) (0..3).map { "robot$it" } else names[kind].stamps + if (kind == names.lastIndex) listOf("Frame") else emptyList()
                        Grid(kinds.size, 84.dp) { i ->
                            val k = kinds[i]; key(k) { Pick(if (k in STAMPS) k else "", false, { add(Extra(k, .5f, if (k == "Frame") .5f else .62f, if (k == "Frame") .92f else if (k in STAMPS) .36f else .5f)) }, "Add ${if (k in STAMPS) k.lowercase() else "robot ${i + 1}"}") {
                                if (k in STAMPS) { val p by produceState<androidx.compose.ui.graphics.Path?>(null) { value = withContext(Dispatchers.Default) { stamp(k)?.asComposePath() } }; Canvas(Modifier.size(50.dp)) { p?.let { scale(size.width / 100, Offset.Zero) { drawPath(it, look.text) } } } } else picture("st$k") { sticker(k).copy(Bitmap.Config.ARGB_8888, false) }?.let { Image(it, null, Modifier.size(62.dp)) }
                            } }
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().padding(top = top, bottom = if (wide) bottom else 0.dp).imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) 26.dp else 14.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                RoundButton(Icons.back, "Close the editor") { quit() }; Heading("Edit cover", if (wide) 28.sp else 22.sp, Modifier.weight(1f), lines = 1)
                if (s != CoverStyle()) { val over = { s = CoverStyle(); chosen = -1 }; if (wide) GlassButton("Start over", onClick = over) else RoundButton(Icons.undo, "Start over", onClick = over) }
                MainButton("Save") { model.dress(book, s); model.editing = null }
            }
            if (wide) Row(Modifier.weight(1f)) { preview(Modifier.weight(.5f).fillMaxHeight()); controls(Modifier.weight(.5f).fillMaxHeight().padding(end = 26.dp, bottom = 20.dp)) }
            else { preview(Modifier.fillMaxWidth().weight(.42f)); controls(Modifier.fillMaxWidth().weight(.58f)) }
        }
        if (leave) Box(Modifier.fillMaxSize().background(look.scrim).tap("Keep editing") { leave = false }, Alignment.Center) {
            Column(Modifier.padding(24.dp).widthIn(max = 400.dp).sheet(32.dp, look.panel, blur = 6.dp, depth = 46.dp).solid().padding(26.dp), Arrangement.spacedBy(16.dp)) { Heading("Save this cover?", 24.sp); FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { MainButton("Save") { model.dress(book, s); model.editing = null }; Flat("Discard", Modifier.height(54.dp), radius = 27.dp) { model.editing = null } } }
        }
    }
}

@Composable
private fun Label(text: String, value: String = "") = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Words(text, 16.sp, weight = FontWeight.SemiBold); if (value.isNotEmpty()) Words(value, 15.sp, color = LocalLook.current.soft) }

/** Flowers and patterns to press into the spine, above the title, below it, or all over behind it. */
@Composable
private fun SpineDesigns(s: CoverStyle, change: (CoverStyle) -> Unit) {
    var where by remember { mutableIntStateOf(0) }; val look = LocalLook.current; val now = listOf(if (s.sideTop == s.sideLow) s.sideTop else null, s.sideTop, s.sideLow, s.sideBack)[where]
    fun put(k: String?) = change(when (where) { 0 -> s.copy(sideTop = k, sideLow = k); 1 -> s.copy(sideTop = k); 2 -> s.copy(sideLow = k); else -> s.copy(sideBack = k) })
    Label("Designs"); Chips(listOf("Top and bottom", "Top", "Bottom", "Behind the title"), where) { where = it }
    if (s.sideTop != null || s.sideLow != null || s.sideBack != null) { Dial("Size of the design", s.sideArt, .4f..2f, { "${(it * 100).roundToInt()}%" }) { change(s.copy(sideArt = it)) }; Swatches("Colour of the design", INKS, s.sideArtInk, "Same as the letters") { change(s.copy(sideArtInk = it)) } }
    Pattern(now) { put(it) }  // not ::put, which looks the same to Compose after the style has changed
}

/** Flowers and patterns for the front: all over it, or in a band at its head and foot. */
@Composable
private fun CoverDesigns(s: CoverStyle, change: (CoverStyle) -> Unit) {
    var where by remember { mutableIntStateOf(0) }; val now = if (where == 0) s.faceArt else s.faceBand
    Label("Patterns on the cover"); Chips(listOf("All over", "Top and bottom"), where) { where = it }
    if (s.faceArt != null || s.faceBand != null) {
        Dial("Size of the design", s.faceSize, .4f..2f, { "${(it * 100).roundToInt()}%" }) { change(s.copy(faceSize = it)) }
        if (s.faceArt != null) Dial("How clearly it shows", s.faceDepth, .1f..1f, { "${(it * 100).roundToInt()}%" }) { change(s.copy(faceDepth = it)) }
        Swatches("Colour of the design", INKS, s.faceInk, "Same as the letters") { change(s.copy(faceInk = it)) }
    }
    Pattern(now) { k -> change(if (where == 0) s.copy(faceArt = k) else s.copy(faceBand = k)) }
}

/** All the designs there are, one kind at a time. */
@Composable
private fun Pattern(now: String?, put: (String?) -> Unit) {
    val look = LocalLook.current; val d = LocalDensity.current.density; var kind by remember { mutableIntStateOf(DESIGNS.indexOfFirst { now in it.all }.coerceAtLeast(0)) }
    Label("Kind of pattern"); Chips(DESIGNS.map { it.name }, kind) { kind = it }
    val list = listOf<String?>(null) + DESIGNS[kind].all
    Grid(list.size, 84.dp) { i -> val k = list[i]
        key(k) { Pick(k ?: "None", now == k, { put(k) }, k ?: "No design") { if (k == null) Icon(Icons.close, size = 30.dp) else {
            val p by produceState<androidx.compose.ui.graphics.Path?>(null) { value = withContext(Dispatchers.Default) { design(k, android.graphics.RectF(0f, 0f, 56 * d, 56 * d), 1f, k in WEAVES)?.asComposePath() } }
            Canvas(Modifier.padding(vertical = 3.dp).size(56.dp)) { p?.let { drawPath(it, look.text) } }
        } } }
    }
}

@Composable
fun Grid(count: Int, cell: Dp, item: @Composable (Int) -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(12.dp)) { repeat(count) { i -> key(i) { Box(Modifier.width(cell), Alignment.TopCenter) { item(i) } } } }

@Composable
fun Pick(name: String, on: Boolean, onTap: () -> Unit, label: String = name, content: @Composable () -> Unit) {
    val j = rememberJelly(); val look = LocalLook.current; val k by animateFloatAsState(if (on) 1f else 0f, label = "pick")
    Column(Modifier.fillMaxWidth().jelly(j, .1f).tap(label, onTap).semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.drawBehind { if (k > 0) { drawRoundRect(look.bar1.copy(alpha = .16f * k), cornerRadius = CornerRadius(14.dp.toPx())); drawRoundRect(look.bar1.copy(alpha = k), cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(2.5.dp.toPx())) } }.padding(7.dp).heightIn(min = 56.dp), Alignment.Center) { content() }
        if (name.isNotEmpty()) Words(name, 14.sp, Modifier.padding(top = 3.dp), align = androidx.compose.ui.text.style.TextAlign.Center, height = 1.15.em)
    }
}

@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, now: T, onPick: (T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Label(title); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { (v, n) -> Chips(listOf(n), if (v == now) 0 else -1, Modifier.wrapContentWidth()) { onPick(v) } } } }

@Composable
private fun Swatches(title: String, colors: List<Int>, now: Int?, none: String, onPick: (Int?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val look = LocalLook.current; Label(title); Chips(listOf(none), if (now == null) 0 else -1) { onPick(null) }
    FlowRow { colors.forEach { c -> val j = rememberJelly(); Canvas(Modifier.size(48.dp).jelly(j, .16f).tap("Colour %06X".format(c and 0xFFFFFF)) { onPick(c) }.semantics { selected = c == now }) {
        val r = 17.dp.toPx(); if (c == now) drawCircle(look.bar1, r + 4.dp.toPx(), style = Stroke(2.5.dp.toPx())); drawCircle(Color(c), r); drawCircle(look.text.copy(alpha = .22f), r, style = Stroke(1.dp.toPx()))
    } } }
}

/** Any colour at all: hue, richness and lightness. */
@Composable
internal fun Mixer(c: Int, light: Boolean = true, onPick: (Int) -> Unit) {
    var hsv by remember { mutableStateOf(FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }) }; LaunchedEffect(c) { if (android.graphics.Color.HSVToColor(hsv) != c) hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) } }
    fun set(i: Int, v: Float) { hsv = hsv.copyOf().also { it[i] = v }; onPick(android.graphics.Color.HSVToColor(hsv)) }
    Dial("Shade", hsv[0], 0f..359f, { "" }, (0..6).map { Color.hsv((it * 60f).coerceAtMost(359f), .8f, .9f) }) { set(0, it) }
    Dial("Richness", hsv[1], 0f..1f, { "${(it * 100).roundToInt()}%" }, listOf(Color.hsv(hsv[0], 0f, hsv[2].coerceAtLeast(.3f)), Color.hsv(hsv[0], 1f, hsv[2].coerceAtLeast(.3f)))) { set(1, it) }
    if (light) Dial("Lightness", hsv[2], 0f..1f, { "${(it * 100).roundToInt()}%" }, listOf(Color.Black, Color.hsv(hsv[0], hsv[1], 1f))) { set(2, it) }
}

@Composable
fun Field(title: String, text: String, onChange: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val look = LocalLook.current; Label(title)
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape).background(look.chip).padding(horizontal = 20.dp, vertical = 14.dp)) { BasicTextField(text, onChange, Modifier.fillMaxWidth().semantics { contentDescription = title }, singleLine = true, textStyle = TextStyle(look.text, 17.sp, fontFamily = Type.figtree), cursorBrush = SolidColor(look.text)) }
}

@Composable
private fun FontList(model: AppModel, sample: String, now: String?, none: String = "As it came", onPick: (String?) -> Unit) {
    var list by remember { mutableStateOf(model.fonts.all()) }; val scope = rememberCoroutineScope(); val fonts = LocalPictures.current.fonts; val look = LocalLook.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { model.addFont(u)?.let { list = model.fonts.all(); onPick(it.id) } } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label("Font"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Chips(listOf(none), if (now == null) 0 else -1, Modifier.wrapContentWidth()) { onPick(null) }; GlassButton("Add a font") { pick.launch(arrayOf("*/*")) } }
        list.forEach { f -> key(f.id) {
            val j = rememberJelly(); val on = now == f.id; val face = remember(f.id) { FontFamily(fonts.face(f.id)) }; val gone = remember(f.id) { fonts.missing(f.id) }
            Column(Modifier.fillMaxWidth().jelly(j, .03f).drawBehind { drawRoundRect(if (on) look.chipOn else look.chip, cornerRadius = CornerRadius(18.dp.toPx())); drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (look.isNight) .12f else .4f), Color.Transparent)), cornerRadius = CornerRadius(18.dp.toPx())) }.tap(f.name) { onPick(f.id) }.semantics { selected = on }.padding(18.dp, 11.dp)) {
                Words(sample.filter { it == ' ' || it !in gone }.ifBlank { f.name }, 25.sp, font = face, lines = 1); Words(f.name, 14.sp, color = look.soft)
            }
        } }
    }
}

/** A slider with a drop of glass for a handle. */
@Composable
fun Dial(title: String, value: Float, range: ClosedFloatingPointRange<Float>, say: (Float) -> String, colors: List<Color>? = null, onChange: (Float) -> Unit) {
    val look = LocalLook.current; val light = LocalLight.current; val change by rememberUpdatedState(onChange); val j = rememberJelly(); val shade = remember { Shade() }; val span = range.endInclusive - range.start; val q = ((value - range.start) / span).coerceIn(0f, 1f)
    Column {
        Label(title, say(value))
        Canvas(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = title; progressBarRangeInfo = ProgressBarRangeInfo(value, range); setProgress { change(it.coerceIn(range)); true } }.pointerInput(range) {
            awaitEachGesture {
                val d = awaitFirstDown(); val r = 14.dp.toPx(); fun set(x: Float) = change(range.start + ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f) * span)
                val start = d.position; var on = false
                j.press(Offset.Zero)
                try { while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; val m = c.position - start; if (!on && abs(m.y) > viewConfiguration.touchSlop && abs(m.y) > abs(m.x)) break; if (!on && abs(m.x) > viewConfiguration.touchSlop / 2) on = true; if (on) { set(c.position.x); c.consume() }; if (!c.pressed) { if (!on && !c.isConsumed) set(c.position.x); break } } } finally { j.release() }
            }
        }) {
            val y = size.height / 2; val t = 8.dp.toPx(); val r = 12.dp.toPx(); val x = r + q * (size.width - 2 * r); val c = CornerRadius(t)
            if (colors != null) drawRoundRect(Brush.horizontalGradient(colors), Offset(0f, y - t / 2), Size(size.width, t), c) else { drawRoundRect(look.track, Offset(0f, y - t / 2), Size(size.width, t), c); drawRoundRect(Brush.horizontalGradient(listOf(look.bar1, look.bar2), 0f, x), Offset(0f, y - t / 2), Size(x, t), c) }
            drawCircle(Color.Black.copy(alpha = .15f), r + 1.5.dp.toPx(), Offset(x, y + 2.dp.toPx())); drawCircle(Color.White, r * (1 + j.squash * .12f), Offset(x, y)); if (colors != null) drawCircle(look.text.copy(alpha = .18f), r, Offset(x, y), style = Stroke(1.dp.toPx()))
        }
    }
}
