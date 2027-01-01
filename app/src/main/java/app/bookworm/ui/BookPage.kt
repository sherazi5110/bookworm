package app.bookworm.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.data.Book
import kotlin.math.roundToInt

/** A cover and the shadow it throws. */
@Composable
fun Cover(b: Book, width: Dp, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current; val look = LocalLook.current; val h = width * b.heightMm / b.widthMm; val w = with(dens) { width.roundToPx() }; val hp = with(dens) { h.roundToPx() }; val shade = remember { Shade() }
    val img = picture("${b.look}c$w×$hp") { cover(b, w, hp) }
    Box(modifier.size(width, h).drawBehind {
        shade.cast(this, size, 3.dp.toPx(), look.shadow.copy(alpha = .60f), 9.dp, 16.dp, (-3).dp); shade.cast(this, size, 3.dp.toPx(), Color.Black.copy(alpha = .28f), 3.dp, 5.dp, 0.dp)
    }) { if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) else Box(Modifier.fillMaxSize().background(Color(b.color))) }
}

/** A book standing in the round, turned a little and seen from above, as it comes out of the shelf. */
@Composable
fun Standing(b: Book, width: Dp, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current; val look = LocalLook.current; val h = width * b.heightMm / b.widthMm; val hp = with(dens) { h.roundToPx() }; val (wide, thick) = shapeOf(b); val w = (hp * wide).roundToInt(); val t = (hp * thick).roundToInt(); val solid = remember(b.rtl) { Solid(b.rtl) }
    val front = picture("${b.look}c$w×$hp") { cover(b, w, hp) }; val spine = picture("${b.look}s$t×$hp") { cover(b, w, hp, t) }
    Canvas(modifier.size(width, h)) {
        val s = Solid.fit(solid, wide, thick, TURNED, TIPPED, Rect(Offset.Zero, size)).let { k -> val q = solid.pose(k * wide, k, k * thick, TURNED, TIPPED).bounds(); k * minOf(1f, size.width / q.width) }
        solid.pose(s * wide, s, s * thick, TURNED, TIPPED); Solid.centre(solid, center).shadow(drawContext.canvas.nativeCanvas, look.shadow.copy(alpha = .55f).toArgb(), 6.dp.toPx(), 18.dp.toPx(), 34.dp.toPx(), 5.dp.toPx())
        solid.draw(drawContext.canvas.nativeCanvas, spine?.asAndroidBitmap(), front?.asAndroidBitmap(), b.color)
    }
}

/** The book as it stands on a shelf: its back and its cover side by side, [h] high, on a shelf [wide] long. */
@Composable
internal fun OnShelf(b: Book, h: Dp, wide: Dp, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current; val look = LocalLook.current; val (cw, ct) = shapeOf(b); val hp = with(dens) { h.roundToPx() }; val w = (hp * cw).roundToInt(); val t = (hp * ct).roundToInt(); val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val front = picture("${b.look}c$w×$hp") { cover(b, w, hp) }; val spine = picture("${b.look}s$t×$hp") { cover(b, w, hp, t) }; val fx = with(dens) { w.toDp() }; val tx = with(dens) { t.toDp() }
    Box(modifier.width(wide).height(h + 34.dp), Alignment.TopCenter) {
        Canvas(Modifier.offset(y = h - 60.dp).requiredHeight(150.dp).fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { thinShelf(60.dp.toPx(), density, look, p, size.width / density, 0f, 88f) }
        Row(Modifier.height(h)) {
            val side = @Composable { Box(Modifier.size(tx, h).drawBehind { softShadow(3.dp.toPx(), look.shadow, 14.dp.toPx(), 6.dp.toPx(), .4f) }) { spine?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } ?: Box(Modifier.fillMaxSize().background(Color(b.color))) } }
            if (!b.rtl) side()
            Box(Modifier.size(fx, h).drawBehind { softShadow(4.dp.toPx(), look.shadow, 18.dp.toPx(), 8.dp.toPx(), .5f) }) { front?.let { Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(if (b.rtl) 5.dp else 0.dp, if (b.rtl) 0.dp else 5.dp, if (b.rtl) 0.dp else 5.dp, if (b.rtl) 5.dp else 0.dp)), contentScale = ContentScale.FillBounds) } ?: Box(Modifier.fillMaxSize().background(Color(b.color))) }
            if (b.rtl) side()
        }
    }
}

/** How long a book still lasts when it is read aloud, about. */
fun lasts(model: AppModel, b: Book): String { val p = (model.memory.progress[b.id] ?: 0f).let { if (it >= 1f) 0f else it }; val m = (b.pages * (1 - p) * 95 / model.memory.settings.pace / 60).roundToInt(); val left = if (p > 0f) " left" else ""; return if (m < 2) (if (p > 0f) "Nearly over" else "A minute") else if (m < 90) "About $m minutes$left" else "About ${(m / 60f).roundToInt()} hours$left" }

/** One book, filling the screen: it stands on a shelf of its own, and beside it what there is to know and to do. */
@Composable
fun BookPage(model: AppModel, b: Book, wide: Boolean, width: Dp, height: Dp, top: Dp, bottom: Dp, onClose: () -> Unit) {
    val look = LocalLook.current; val m = model.memory; val where = remember { arrayOfNulls<LayoutCoordinates>(1) }; var tab by rememberSaveable(b.id) { mutableIntStateOf(0) }
    val p = m.progress[b.id] ?: 0f; val started = p > 0f; val read = { val r = where[0]?.takeIf { it.isAttached }?.boundsInRoot(); model.detail = null; model.open(b, r) }; val (cw, ct) = remember(b.id, b.look) { shapeOf(b) }
    val stand: @Composable (Dp, Dp) -> Unit = { h, w -> Box { OnShelf(b, h, w, Modifier.tap("Open ${b.title}") { read() }); Box(Modifier.align(Alignment.TopCenter).offset(x = (h * ct / 2) * if (b.rtl) -1 else 1).size(h * cw, h).onGloballyPositioned { where[0] = it }) } }
    val line: @Composable (String, String, (() -> Unit)?) -> Unit = { n, v, go ->
        Column { Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (go != null) Modifier.tap("$n: $v", go) else Modifier), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Words(n, 16.sp, weight = FontWeight.Bold); Words(v, 16.sp, Modifier.weight(1f), look.soft, align = TextAlign.End); if (go != null) Icon(Icons.ahead, color = look.soft, size = 15.dp, width = 2.2f) }; Box(Modifier.fillMaxWidth().height(1.dp).background(look.line)) }
    }
    val info: @Composable ColumnScope.() -> Unit = {
        Heading(b.title, if (wide) 40.sp else 27.sp, Modifier.fillMaxWidth())
        if (b.author.isNotEmpty()) Words(b.author, if (wide) 18.sp else 17.sp, Modifier.padding(top = 8.dp).fillMaxWidth())
        Row(Modifier.padding(top = if (wide) 22.dp else 16.dp).fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.weight(1f)) { Bar(p) }; Words(done(b, p), 15.sp, weight = FontWeight.Bold) }
        FlowRow(Modifier.padding(top = 20.dp, bottom = 26.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            PillButton(if (started) "Continue reading" else "Read", if (wide) Modifier else Modifier.weight(1.45f), Icons.read, pad = if (wide) 26.dp else 10.dp) { read() }
            PillButton(if (m.heard[b.id] == null) "Listen" else "Listen on", if (wide) Modifier else Modifier.weight(1f), Icons.ears, false, pad = if (wide) 26.dp else 10.dp) { model.detail = null; model.goOn(b); model.show(b) }
            if (wide) { RoundButton(Icons.pen, "Edit cover", tone = look.chip, size = 52.dp) { model.editing = b }; RoundButton(Icons.globe, "Find details online", tone = look.chip, size = 52.dp) { model.finding = AppModel.Finding(b) } }
        }
        Segments(listOf("About", "Notes", "Options"), tab, if (wide) Modifier.width(grown(428.dp, 1.3f)) else Modifier.fillMaxWidth(), high = 46.dp) { tab = it }
        Column(Modifier.padding(top = 10.dp).fillMaxWidth()) { when (tab) {
            0 -> {
                line("Section", model.sectionNames[b.genre] ?: b.genre, null); line("File", "${b.format.label}, ${if (b.pages == 1) "1 page" else "%,d pages".format(b.pages)}", null); line("Size on the shelf", "${b.widthMm} × ${b.heightMm} mm, ${b.thicknessMm.roundToInt()} mm thick", null); line("Listening time", lasts(model, b), null)
                m.facts[b.id]?.let { f -> Column(Modifier.padding(top = 18.dp), Arrangement.spacedBy(12.dp)) { Told(f) } }
                val scan by produceState<app.bookworm.data.Importer.Companion.Scan?>(null, b.id) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.bookworm.data.Importer.scan(b) } }
                scan?.takeIf { it.right < 70 }?.let { s -> val go = androidx.compose.ui.platform.LocalUriHandler.current
                    Column(Modifier.padding(top = 18.dp).fillMaxWidth().background(look.chipOn, RoundedCornerShape(24.dp)).padding(20.dp), Arrangement.spacedBy(10.dp)) {
                        Words("Most words in this file are wrong", 17.sp, weight = FontWeight.Bold)
                        Words("A computer guessed them from scanned pages, and by its own count got only ${s.right} in 100 right. The PDF of this book shows the real pages, so add that instead.", 16.sp)
                        s.home?.let { h -> PillButton("Find the PDF", icon = Icons.ahead) { try { go.openUri(h) } catch (_: Exception) { model.message = "No browser could be opened." } } }
                    } }
                val more = remember(b.id, b.genre, model.books.size) { model.books.filter { it.genre == b.genre && it.id != b.id }.take(if (wide) 5 else 4) }
                if (more.isNotEmpty()) { Part("More in ${model.sectionNames[b.genre] ?: b.genre}", Modifier.padding(top = 26.dp, bottom = 14.dp)); Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) { more.forEach { o -> Cover(model.book(o.id) ?: o, if (wide) 84.dp else 68.dp, Modifier.tap(o.title) { model.detail = o }) } } }
            }
            1 -> {
                val lights = m.highlights[b.id].orEmpty(); val marks = m.marks[b.id].orEmpty().sorted()
                if (lights.isEmpty() && marks.isEmpty()) Words("Hold a word while you read and choose a colour. Your highlights and bookmarks in this book will be kept here.", 16.sp, Modifier.padding(top = 14.dp), look.soft)
                lights.forEach { h -> Column { Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).tap("Open at this highlight: ${h.text}") { model.detail = null; model.openAt(b, h.from) }.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.width(5.dp).fillMaxHeight().background(PENS[h.color.coerceIn(PENS.indices)].second, CircleShape)); Words(h.text, 17.sp, Modifier.weight(1f), font = Type.serif, lines = 5); RoundButton(Icons.bin, "Remove this highlight", tone = look.chip, size = 44.dp) { model.unlight(b.id, h) } }; Box(Modifier.fillMaxWidth().height(1.dp).background(look.line)) } }
                marks.forEachIndexed { i, at -> line("Bookmark ${i + 1}", if (b.format == app.bookworm.data.Format.PDF || b.format == app.bookworm.data.Format.CBZ) "Page ${at + 1}" else "Open") { model.detail = null; model.openAt(b, at) } }
            }
            else -> {
                Box(Modifier.padding(vertical = 6.dp)) { Choice("Opens from the right", "For Arabic, Urdu, Persian, Hebrew and manga", b.rtl) { model.openFrom(b, it) } }
                if (b.format == app.bookworm.data.Format.PDF) Box(Modifier.padding(vertical = 6.dp)) { Choice("This is a comic", "Panel by panel, and a voice for everyone in it", b.comic) { model.isComic(b, it) } }
                line("Section", model.sectionNames[b.genre] ?: b.genre) { model.held = app.bookworm.Held.Volume(b.id) }; line("Cover", "Edit") { model.editing = b }; line("Title and details", if (m.facts[b.id] == null) "Find online" else "Change") { model.finding = AppModel.Finding(b) }
                PillButton("Delete", Modifier.padding(top = 20.dp), Icons.bin, false) { model.discard(b) }
            }
        } }
    }
    if (wide) Row(Modifier.fillMaxSize().padding(top = top, bottom = bottom)) {
        val cover = @Composable { val w = width * .36f; val h = minOf((height - top - bottom) * .66f, (w - 40.dp) / (cw + ct)); Box(Modifier.width(width * .42f).fillMaxHeight().padding(top = minOf(118.dp, height * .1f)), Alignment.TopCenter) { stand(h, w) } }
        if (!b.rtl) cover()
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = if (b.rtl) 72.dp else 0.dp, end = if (b.rtl) 0.dp else 72.dp, top = minOf(108.dp, height * .1f + 62.dp), bottom = 32.dp), content = info)
        if (b.rtl) cover()
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top + 86.dp, bottom = bottom + 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        stand(minOf(250.dp, (width - 90.dp) / (cw + ct)), width - 40.dp)
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp).fillMaxWidth(), content = info)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) 32.dp else 20.dp).padding(top = top + if (wide) 20.dp else 14.dp), Arrangement.spacedBy(10.dp)) {
        RoundButton(Icons.back, "Back", onClick = onClose); Spacer(Modifier.weight(1f))
        if (!wide) { RoundButton(Icons.pen, "Edit cover") { model.editing = b }; RoundButton(Icons.globe, "Find details online") { model.finding = AppModel.Finding(b) } }
        SunMoon(model)
    }
}
