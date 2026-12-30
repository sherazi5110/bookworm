package app.bookworm.ui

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

/** One book, filling the screen: its cover standing behind a strip of hammered glass, and what there is to know on a clear pane. */
@Composable
fun BookPage(model: AppModel, b: Book, wide: Boolean, width: Dp, height: Dp, top: Dp, bottom: Dp, onClose: () -> Unit) {
    val look = LocalLook.current; val m = model.memory; val where = remember { arrayOfNulls<LayoutCoordinates>(1) }; var sure by remember(b.id) { mutableStateOf(false) }
    val started = (m.progress[b.id] ?: 0f) > 0f; val read = { val r = where[0]?.takeIf { it.isAttached }?.boundsInRoot(); model.detail = null; model.open(b, r, true) }; val room = LocalBackdrop.current
    val stand: @Composable (Dp, Modifier) -> Unit = { w, mod ->
        val scene = rememberBackdrop(room); val h = w * b.heightMm / b.widthMm
        Box(mod, Alignment.Center) {
            Box(Modifier.matchParentSize().backdrop(scene), Alignment.Center) {
                // the book's own colour thrown on the wall
                Box(Modifier.requiredSize(w * 2f, h * 1.5f).drawBehind { drawOval(Brush.radialGradient(0f to Color(b.style?.color ?: b.color).copy(alpha = .62f), .6f to Color(b.style?.color ?: b.color).copy(alpha = .26f), 1f to Color.Transparent, center = center, radius = size.width / 2)) })
                Standing(b, w, Modifier.onGloballyPositioned { where[0] = it }.tap("Open ${b.title}") { read() })
            }
            CompositionLocalProvider(LocalBackdrop provides scene) { Box(Modifier.offset(y = h * .5f - 22.dp).size(w * 1.34f, (h * .24f).coerceAtMost(96.dp)).glass(20.dp, Color.White.copy(alpha = .05f), .8.dp, kind = Kind.Hammered).screws((h * .075f).coerceIn(19.dp, 27.dp))) }
        }
    }
    val info: @Composable ColumnScope.() -> Unit = {
        Heading(b.title, if (wide) 42.sp else 31.sp, Modifier.fillMaxWidth())
        if (b.author.isNotEmpty()) Words(b.author, 18.sp, Modifier.padding(top = 10.dp).fillMaxWidth(), weight = FontWeight.Medium)
        if (started) Column(Modifier.padding(top = 14.dp).fillMaxWidth(), Arrangement.spacedBy(6.dp)) { Bar(m.progress[b.id] ?: 0f); Words(done(b, m.progress[b.id] ?: 0f), 15.sp, weight = FontWeight.SemiBold) }
        m.facts[b.id]?.let { f -> Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) { Told(f) } }
        Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(3.dp)) {
            Words("${b.format.label} file, ${if (b.pages == 1) "1 page" else "%,d pages".format(b.pages)}, ${b.widthMm} × ${b.heightMm} mm", 15.sp, color = look.soft); Words("${b.thicknessMm.roundToInt()} mm thick on the shelf", 15.sp, color = look.soft)
        }
        val scan by produceState<app.bookworm.data.Importer.Companion.Scan?>(null, b.id) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.bookworm.data.Importer.scan(b) } }
        scan?.takeIf { it.right < 70 }?.let { s -> val go = androidx.compose.ui.platform.LocalUriHandler.current
            Column(Modifier.padding(top = 18.dp).fillMaxWidth().background(look.chip, androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).padding(18.dp), Arrangement.spacedBy(10.dp)) {
                Words("Most words in this file are wrong", 17.sp, weight = FontWeight.SemiBold)
                Words("A computer guessed them from scanned pages, and by its own count got only ${s.right} in 100 right. The PDF of this book shows the real pages, so add that instead.", 16.sp)
                s.home?.let { h -> Flat("Find the PDF", icon = Icons.ahead) { try { go.openUri(h) } catch (_: Exception) { model.message = "No browser could be opened." } } }
            } }
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Words("Opens from the right", 17.sp, weight = FontWeight.SemiBold); Words("For Arabic, Urdu, Persian, Hebrew and manga", 15.sp, color = look.soft) }
            NightSwitch(b.rtl, "Opens from the right", plain = true) { model.openFrom(b, it) }
        }
        if (b.format == app.bookworm.data.Format.PDF) Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Words("This is a comic", 17.sp, weight = FontWeight.SemiBold); Words("Panel by panel, and a voice for everyone in it", 15.sp, color = look.soft) }
            NightSwitch(b.comic, "This is a comic", plain = true) { model.isComic(b, it) }
        }
        if (sure) {
            Words("Delete ${b.title} from Bookworm? Your original file is not touched.", 16.sp, Modifier.padding(top = 20.dp), weight = FontWeight.SemiBold)
            FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) { MainButton("Delete") { model.remove(b) }; GlassButton("Keep it") { sure = false } }
        } else FlowRow(Modifier.padding(top = 22.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) {
            MainButton(if (started) "Continue reading" else "Read") { read() }
            GlassButton(if (m.heard[b.id] == null) "Listen" else "Listen on") { model.detail = null; model.goOn(b); model.show(b) }
            GlassButton("Edit cover") { model.editing = b }
            GlassButton(if (m.facts[b.id] == null) "Find details online" else "Change details") { model.finding = AppModel.Finding(b) }
            GlassButton("Delete") { sure = true }
        }
        val more = remember(b.id) { model.books.filter { it.genre == b.genre && it.id != b.id }.take(if (wide) 4 else 3) }
        if (more.isNotEmpty()) { Words("More on this shelf", 16.sp, Modifier.padding(top = 30.dp, bottom = 12.dp), weight = FontWeight.SemiBold); Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { more.forEach { o -> Cover(model.book(o.id) ?: o, 84.dp, Modifier.tap(o.title) { model.detail = o }) } } }
    }
    if (wide) Row(Modifier.fillMaxSize().padding(top = top, bottom = bottom)) {
        val cover = @Composable { Box(Modifier.weight(.44f).fillMaxHeight(), Alignment.Center) { stand(minOf(width * .25f, (height - top - bottom) * .62f * b.widthMm / b.heightMm), Modifier.fillMaxSize()) } }
        if (!b.rtl) cover()
        Column(Modifier.weight(.56f).fillMaxHeight().padding(top = 28.dp, start = if (b.rtl) 32.dp else 0.dp, end = if (b.rtl) 0.dp else 32.dp, bottom = 28.dp).sheet(34.dp).verticalScroll(rememberScrollState()).padding(44.dp, 40.dp), content = info)
        if (b.rtl) cover()
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top + 64.dp, bottom = bottom + 20.dp)) {
        val w = minOf(190.dp, 270.dp * b.widthMm / b.heightMm); stand(w, Modifier.fillMaxWidth().height(w * b.heightMm / b.widthMm + 74.dp))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth().sheet(28.dp).padding(22.dp, 24.dp), content = info)
    }
    RoundButton(if (wide && b.rtl) Icons.ahead else Icons.back, "Back", Modifier.padding(start = if (wide && b.rtl) width - 76.dp else if (wide) 28.dp else 14.dp, top = top + if (wide) 24.dp else 8.dp), onClick = onClose)
}

