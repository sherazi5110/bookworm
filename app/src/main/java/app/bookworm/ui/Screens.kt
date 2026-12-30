package app.bookworm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.bookworm.AppModel
import app.bookworm.data.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

fun Modifier.tap(label: String, onTap: () -> Unit) = composed { clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onTap).semantics { contentDescription = label } }

@Composable
fun Trophy(a: Award, got: Boolean, size: Dp, onTap: (() -> Unit)?) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    // a big one takes a moment to draw, so a small one stands in for it
    val fine = picture("award${a.n}w$px") { award(a, px) }; val img = fine ?: if (px > 360) picture("award${a.n}w180") { award(a, 180) } else null
    val j = rememberJelly(); val light = LocalLight.current
    Box(Modifier.size(size, size * 1.16f).jelly(j, .15f).then(if (onTap != null) Modifier.tap("${a.big} ${a.small}" + if (got) ", won" else ", not won yet", onTap) else Modifier.semantics { contentDescription = "${a.big} ${a.small}" })) {
        if (img != null) Image(img, null, Modifier.fillMaxSize().graphicsLayer { alpha = if (got) 1f else .66f; compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent() // a glint slides over the glass as the lamp moves
            val m = this.size.width * (.36f + light.x * .5f + j.lean.x * .3f); val w = this.size.width * .16f
            drawRect(Brush.linearGradient(0f to Color.Transparent, .5f to Color.White.copy(alpha = if (got) .34f else .12f), 1f to Color.Transparent, start = androidx.compose.ui.geometry.Offset(m - w, 0f), end = androidx.compose.ui.geometry.Offset(m + w, w * .8f)), blendMode = BlendMode.SrcAtop)
        }, colorFilter = if (got) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(.22f) }))
    }
}

@Composable
private fun Page(width: Dp, top: Dp, wide: Boolean, title: String, note: String, night: Boolean, onNight: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().padding(top = top + if (wide) 78.dp else 6.dp)) {
    val side = if (wide) 34.dp else 22.dp
    Row(Modifier.fillMaxWidth().padding(horizontal = side).heightIn(min = 60.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Heading(title, if (wide) 38.sp else 33.sp); if (note.isNotEmpty()) Words(note, 16.sp, Modifier.padding(top = 3.dp)) }
        NightSwitch(night, "Dark theme") { onNight(it) }
    }
    Spacer(Modifier.height(10.dp)); content()
}

// ---- awards ----
@Composable
fun AwardsScreen(model: AppModel, wide: Boolean, width: Dp, top: Dp, bottom: Dp) {
    val m = model.memory; var set by rememberSaveable { mutableIntStateOf(0) }; val best = remember(m.days, m.finished) { model.awards.best(m, model.books) }
    val names = remember { model.awards.sets }; val rowsAt = androidx.compose.foundation.lazy.rememberLazyListState(); LaunchedEffect(set) { rowsAt.scrollToItem(0) }; val look = LocalLook.current
    Page(width, top, wide, "Awards", "${m.earned.size} of 1,000 won", m.settings.night, model::setNight) {
        Chips(names, set, padding = if (wide) 34.dp else 20.dp) { set = it }
        val list = model.awards.inSet(set); val got = list.count { it.n in m.earned }; val next = list.firstOrNull { it.n !in m.earned }
        val side = if (wide) 28.dp else 10.dp; val per = ((width - side * 2 - 56.dp) / if (wide) 150.dp else 92.dp).toInt().coerceAtLeast(2); val rows = remember(set, per, m.earned) { list.chunked(per) }; val wall = LocalBackdrop.current
        LazyColumn(Modifier.fillMaxSize(), rowsAt, PaddingValues(side, 10.dp, side, bottom + 24.dp), verticalArrangement = Arrangement.spacedBy(if (wide) 30.dp else 22.dp)) {
            item {
                Column(Modifier.padding(horizontal = 10.dp)) {
                    Words("$got of 50 won", 17.sp, weight = FontWeight.SemiBold)
                    if (next != null) Words(if (set == 1 || set == 3) "Audiobooks are not in the app yet, so these cannot be won for now." else if (set == 15 || set == 19) "Next: ${next.how}" else "Next: ${next.how}. You are at ${"%,d".format(best[set])}.", 16.sp, Modifier.padding(top = 2.dp), LocalLook.current.soft)
                }
            }
            items(rows, { it.first().n }) { row ->
                // trophies stand behind a sheet of ribbed glass, which is screwed to the wall and carries their names
                val scene = rememberBackdrop(wall); val rail = if (wide) 66.dp else 58.dp; val size = if (wide) 132.dp else 94.dp
                Box(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().backdrop(scene).padding(start = 28.dp, end = 28.dp, bottom = rail - if (wide) 26.dp else 18.dp)) { for (i in 0 until per) Box(Modifier.weight(1f), Alignment.Center) { row.getOrNull(i)?.let { a -> Trophy(a, a.n in m.earned, size) { model.openAward = a.n } } } }
                    CompositionLocalProvider(LocalBackdrop provides scene) {
                        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(rail).glass(16.dp, look.glass.copy(alpha = if (look.isNight) .30f else .26f), 0.dp, kind = Kind.Fluted).screws(if (wide) 21.dp else 17.dp).padding(horizontal = 28.dp), verticalAlignment = Alignment.Bottom) {
                            for (i in 0 until per) Words(row.getOrNull(i)?.let { "${it.big} ${it.small}" } ?: "", 14.sp, Modifier.weight(1f).padding(horizontal = 3.dp, vertical = 9.dp), weight = FontWeight.SemiBold, align = TextAlign.Center, lines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AwardCard(model: AppModel, n: Int, onClose: () -> Unit) {
    val a = model.awards.all[n]; val day = model.memory.earned[n]
    Column(Modifier.padding(22.dp).widthIn(max = 420.dp).fillMaxWidth().sheet(38.dp, LocalLook.current.panel, blur = 5.dp).solid().padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Trophy(a, day != null, 230.dp, null)
        Heading("${a.big} ${a.small}", 28.sp, Modifier.padding(top = 10.dp), TextAlign.Center)
        Words(a.how, 17.sp, Modifier.padding(top = 6.dp), align = TextAlign.Center)
        Words(if (day != null) "Won on ${LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))}" else "Not won yet", 16.sp, Modifier.padding(top = 4.dp, bottom = 20.dp), LocalLook.current.soft, align = TextAlign.Center)
        MainButton("Close", Modifier.fillMaxWidth(), onClick = onClose)
    }
}

// ---- add books ----
@Composable
fun AddScreen(model: AppModel, wide: Boolean, width: Dp, top: Dp, bottom: Dp) {
    val look = LocalLook.current; var find by rememberSaveable { mutableStateOf("") }; var kind by rememberSaveable { mutableIntStateOf(0) }
    val keys = model.books.map { it.genre }.distinct(); val kinds = listOf("All") + keys.map { model.sectionNames[it] ?: it }; val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { model.import(it) }
    val choose = { pick.launch(arrayOf("*/*")) }
    val found = model.books.filter { (kind == 0 || it.genre == keys.getOrNull(kind - 1)) && (find.isBlank() || it.title.contains(find.trim(), true) || it.author.contains(find.trim(), true)) }
    Page(width, top, wide, "Add books", "", model.memory.settings.night, model::setNight) {
        LazyVerticalGrid(GridCells.Adaptive(if (wide) 150.dp else 102.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(if (wide) 34.dp else 20.dp, 4.dp, if (wide) 34.dp else 20.dp, bottom + 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            item("file", { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().sheet(32.dp).padding(22.dp), Arrangement.spacedBy(10.dp)) {
                    Heading("From this device", 22.sp)
                    Words("PDF, EPUB, Kindle (MOBI, AZW3), FB2, Word (DOCX), ODT, RTF, HTML, Markdown, text and comics (CBZ, CBR, CB7). The book's size and thickness come from the file.", 16.sp)
                    MainButton(if (model.importing) "Adding…" else "Choose files", icon = Icons.file) { if (!model.importing) choose() }
                }
            }
            if (model.books.isNotEmpty()) item("find", { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp)) {
                    Heading("Your books", 22.sp)
                    Row(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape).background(look.panel).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Icon(Icons.search, size = 21.dp)
                        Box(Modifier.weight(1f).padding(vertical = 12.dp)) { if (find.isEmpty()) Words("Title or author", 16.sp, color = look.soft); BasicTextField(find, { find = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Search by title or author" }, singleLine = true, textStyle = TextStyle(look.text, 16.sp, fontFamily = Type.figtree), cursorBrush = SolidColor(look.text)) }
                    }
                    if (keys.size > 1) Chips(kinds, kind) { kind = it }
                }
            }
            if (found.isEmpty() && model.books.isNotEmpty()) item("none", { GridItemSpan(maxLineSpan) }) { Words("No book matches “${find.trim()}”.", 16.sp) }
            items(found, { it.id }) { b ->
                Column(Modifier.tap(b.title) { model.detail = b }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(if (wide) 190.dp else 146.dp), Alignment.BottomCenter) { Cover(b, (if (wide) 120.dp else 92.dp).coerceAtMost((if (wide) 186.dp else 142.dp) * b.widthMm / b.heightMm)) }
                    Words(b.title, 15.sp, Modifier.padding(top = 12.dp), weight = FontWeight.SemiBold, align = TextAlign.Center, lines = 2, height = 1.2.em)
                }
            }
        }
    }
}

/** How much was read this week, and today. */
@Composable
fun ThisWeek(model: AppModel) {
    val m = model.memory; val today = LocalDate.now().toEpochDay(); val monday = today - Math.floorMod(today + 3, 7L)
    val week = m.days.filterKeys { it >= monday }.values.sumOf { it.seconds } / 60; val day = (m.days[today]?.seconds ?: 0) / 60
    val read = m.days.filterValues { it.seconds >= 60 }.keys; val run = generateSequence(if (today in read) today else today - 1) { it - 1 }.takeWhile { it in read }.count()
    Words("$week of ${Awards.WEEK_GOAL} minutes this week", 17.sp, weight = androidx.compose.ui.text.font.FontWeight.SemiBold); Bar(week / Awards.WEEK_GOAL.toFloat())
    Words("$day ${if (day == 1) "minute" else "minutes"} today" + if (run > 1) ", $run days in a row" else "", 16.sp)
}

fun done(b: Book, p: Float) = (if (p >= 1f) "Finished" else if (p <= 0f) "Just started" else "${(p * 100).roundToInt().coerceIn(1, 99)}% read")

@Composable
fun Bar(p: Float) { val look = LocalLook.current; Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(look.track)) { if (p > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(.02f, 1f)).background(Brush.horizontalGradient(listOf(look.bar1, look.bar2)))) } }
