package app.bookworm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.drawBehind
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

// ---- awards ----
/** The sets of awards, in three groups, and what each is called there. */
private val GROUPS = listOf("Reading" to listOf(0 to "Minutes in a day", 2 to "Hours", 4 to "Streak", 6 to "Days", 10 to "Pages", 18 to "Weekly goals", 12 to "Mornings", 13 to "Evenings", 14 to "Weekends", 19 to "Months", 17 to "Notes"), "Listening" to listOf(1 to "Minutes in a day", 3 to "Hours", 5 to "Streak", 7 to "Days"), "Finished" to listOf(8 to "Books", 11 to "Long books", 15 to "Genres", 16 to "Authors", 9 to "Heard to the end"))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AwardsScreen(model: AppModel, wide: Boolean, width: Dp, top: Dp, bottom: Dp) {
    val m = model.memory; val set = model.awardSet; val group = GROUPS.indexOfFirst { g -> g.second.any { it.first == set } }.coerceAtLeast(0); val look = LocalLook.current; val best = remember(m.days, m.finished, m.heard) { model.awards.best(m, model.books) }
    val list = model.awards.inSet(set); val got = list.filter { it.n in m.earned }; val left = list.filter { it.n !in m.earned }; val next = left.firstOrNull(); var all by remember(set) { mutableStateOf(false) }; val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val card: @Composable (Modifier) -> Unit = { mod -> Column(mod.sheet(28.dp).padding(if (wide) 26.dp else 20.dp, if (wide) 24.dp else 18.dp), Arrangement.spacedBy(if (wide) 14.dp else 10.dp)) {
        if (next == null) { Words("All 50 are yours", 21.sp, weight = FontWeight.Bold, height = 1.2.em) } else {
            Column { Words("Next award", 15.sp, color = look.soft); Words(next.how, if (wide) 25.sp else 20.sp, weight = FontWeight.Bold, height = 1.2.em) }
            if (set != 15 && set != 19) { Bar(best[set] / next.goal.toFloat()); Words("${"%,d".format(best[set])} so far", 15.sp) }
        }
        val b = m.recent.firstNotNullOfOrNull(model::book); if (wide && b != null) PillButton("Keep reading", Modifier.fillMaxWidth().padding(top = 6.dp), Icons.read) { model.open(b) }
    } }
    val picks: @Composable () -> Unit = {
        val groups: @Composable (Modifier) -> Unit = { mod -> Segments(GROUPS.map { it.first }, group, mod, high = 42.dp) { model.awardSet = GROUPS[it].second[0].first } }; val sets: @Composable (Modifier, Dp) -> Unit = { mod, pad -> Chips(GROUPS[group].second.map { it.second }, GROUPS[group].second.indexOfFirst { it.first == set }, mod, pad) { model.awardSet = GROUPS[group].second[it].first } }
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) { groups(Modifier.width(grown(300.dp))); sets(Modifier.weight(1f), 0.dp) } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { groups(Modifier.fillMaxWidth()); sets(Modifier.requiredWidth(width), 20.dp) }
    }
    val room = if (wide) width - 64.dp - 336.dp else width - 40.dp; val per = if (wide) (room / 118.dp).toInt().coerceAtLeast(4) else (room / 90.dp).toInt().coerceAtLeast(3); val size = if (wide) 92.dp else 76.dp; val rows = got.chunked(per); val cols = if (wide) (room / 124.dp).toInt().coerceAtLeast(3) else 3; val some = if (all) left else left.take(cols * if (wide) 2 else 3)
    val body: @Composable (Modifier, Boolean) -> Unit = { mod, head ->
        LazyColumn(mod.fillMaxSize(), key(set) { androidx.compose.foundation.lazy.rememberLazyListState() }, PaddingValues(start = if (wide) 8.dp else 20.dp, end = if (wide) 32.dp else 20.dp, top = if (wide) 4.dp else 12.dp, bottom = bottom + 24.dp)) {
            if (head) item("card") { card(Modifier.fillMaxWidth().padding(bottom = 16.dp)) }
            item("picks") { picks() }
            item("won") { Row(Modifier.padding(top = 20.dp, bottom = 8.dp).fillMaxWidth().heightIn(min = 40.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Part("Won"); Words("${got.size} of 50", 16.sp, color = look.soft) } }
            if (got.isEmpty()) item("none") { Words("None yet. ${next?.how ?: ""}, and the first one stands here.", 16.sp, Modifier.padding(bottom = 8.dp), look.soft) }
            items(rows, { it.first().n }) { row -> val high = size * 1.16f
                Box(Modifier.fillMaxWidth().height(high + 42.dp)) {
                    Canvas(Modifier.offset(y = high - 60.dp).requiredHeight(150.dp).fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { thinShelf(60.dp.toPx(), density, look, p, this.size.width / density, 0f, 80f) }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { for (i in 0 until per) Box(Modifier.weight(1f), Alignment.Center) { row.getOrNull(i)?.let { a -> Trophy(a, true, size) { model.openAward = a.n } } } }
                }
            }
            if (m.settings.unwon && left.isNotEmpty()) item("left") {
                Row(Modifier.padding(top = 10.dp, bottom = 8.dp).fillMaxWidth().heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Part("Still to win"); if (left.size > some.size || all) Box(Modifier.heightIn(min = 44.dp).tap(if (all) "Show fewer" else "Show all ${left.size}") { all = !all }, Alignment.Center) { Words(if (all) "Show fewer" else "Show all ${left.size}", 16.sp, color = look.title, weight = FontWeight.Bold) } }
            }
            if (m.settings.unwon) items(some.chunked(cols), { "l${it.first().n}" }) { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) { for (i in 0 until cols) Box(Modifier.weight(1f)) { row.getOrNull(i)?.let { a ->
                    Column(Modifier.fillMaxWidth().height(78.dp).drawBehind { drawRoundRect(look.off.copy(alpha = .5f), androidx.compose.ui.geometry.Offset(1.dp.toPx(), 1.dp.toPx()), androidx.compose.ui.geometry.Size(this.size.width - 2.dp.toPx(), this.size.height - 2.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()), androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))) }.tap("${a.big} ${a.small}, not won yet") { model.openAward = a.n }.padding(horizontal = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Words(a.big, 20.sp, weight = FontWeight.Bold, lines = 1, height = 1.15.em); Words(a.small, 14.sp, color = look.soft, lines = 1) }
                } } }
            }
            if (!wide) item("how") { Column(Modifier.padding(top = 10.dp).fillMaxWidth().sheet(26.dp).padding(20.dp, 10.dp)) { AwardChoices(model) } }
        }
    }
    if (wide) Row(Modifier.fillMaxSize().padding(top = top)) {
        Column(Modifier.width(360.dp).verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 28.dp, top = 4.dp, bottom = bottom + 20.dp), Arrangement.spacedBy(16.dp)) {
            card(Modifier.fillMaxWidth()); Column(Modifier.fillMaxWidth().sheet(28.dp).padding(26.dp, 20.dp)) { Heading("${m.earned.size}", 40.sp); Words("awards won out of 1,000", 16.sp, color = look.soft) }
            Column(Modifier.fillMaxWidth().sheet(28.dp).padding(22.dp, 10.dp)) { AwardChoices(model) }
        }
        body(Modifier.weight(1f), false)
    } else body(Modifier.padding(top = top), true)
}
@Composable
private fun AwardChoices(model: AppModel) { val s = model.memory.settings
    Choice("Show awards I have not won", "", s.unwon) { on -> model.settings { it.copy(unwon = on) } }; Choice("Tell me when I win one", "", s.tell) { on -> model.settings { it.copy(tell = on) } } }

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
/** Lets Bookworm look for books on the device: asks Android first, if that is still needed. */
@Composable
fun rememberGather(model: AppModel): () -> Unit {
    val here = androidx.compose.ui.platform.LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) model.gather(true) else model.message = "Android does not let Bookworm look. You can allow it in Android’s settings, Apps, Bookworm." }
    return {
        model.settings { it.copy(gather = true) }; fun go(action: String, own: Boolean) = try { here.startActivity(android.content.Intent(action).apply { if (own) data = android.net.Uri.parse("package:${here.packageName}") }); true } catch (_: android.content.ActivityNotFoundException) { false }
        if (model.scout.allowed()) model.gather(true) else if (android.os.Build.VERSION.SDK_INT < 30) ask.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        else if (!go(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, true) && !go(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, false)) model.message = "This device has no page to allow it. Choose the files yourself."
    }
}
/** What is said about it wherever it can be switched on. */
@Composable
fun gatherNote(model: AppModel) = model.gathering?.let { (n, all) -> "Looking at $n of $all…" } ?: "EPUB, Kindle, FB2 and comics. No PDFs"

@Composable
fun AddScreen(model: AppModel, wide: Boolean, width: Dp, top: Dp, bottom: Dp) {
    val look = LocalLook.current; var find by rememberSaveable { mutableStateOf("") }; var kind by rememberSaveable { mutableIntStateOf(0) }; val side = if (wide) 32.dp else 20.dp
    val keys = model.sectionNames.keys.filter { k -> model.books.any { it.genre == k } }; val kinds = listOf("All") + keys.map { model.sectionNames[it] ?: it }; val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { model.import(it) }
    val choose = { if (!model.importing) pick.launch(arrayOf("*/*")) }
    val found = model.books.filter { (kind == 0 || it.genre == keys.getOrNull(kind - 1)) && (find.isBlank() || it.title.contains(find.trim(), true) || it.author.contains(find.trim(), true)) }
    val gather = rememberGather(model); val own = @Composable { m: Modifier -> Column(m.sheet(28.dp).tap("Find books by itself") { gather() }.padding(22.dp, 20.dp), Arrangement.spacedBy(4.dp)) { Icon(Icons.search, size = 26.dp, width = 2f); Words(if (model.storage && model.memory.settings.gather) "Look again" else "Find books by itself", 18.sp, Modifier.padding(top = 10.dp), weight = FontWeight.Bold); Words(gatherNote(model), 15.sp, color = look.soft) } }
    val way: @Composable (Modifier, String, String, String, Boolean) -> Unit = { mod, icon, name, note, main -> val c = if (main) look.onButton else look.text
        Column(mod.sheetOr(main, look.button).tap(name) { choose() }.padding(22.dp, 20.dp), Arrangement.spacedBy(4.dp)) { Icon(icon, color = c, size = 26.dp, width = 2f); Words(name, 18.sp, Modifier.padding(top = 10.dp), c, FontWeight.Bold); Words(note, 15.sp, color = if (main) c else look.soft) } }
    LazyVerticalGrid(GridCells.Adaptive(if (wide) 128.dp else 96.dp), Modifier.fillMaxSize().padding(top = top), contentPadding = PaddingValues(side, if (wide) 4.dp else 12.dp, side, bottom + 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(if (wide) 22.dp else 14.dp)) {
        item("file", { GridItemSpan(maxLineSpan) }) {
            val files = @Composable { m: Modifier -> way(m, Icons.folder, if (model.importing) "Adding…" else "Files on this device", "PDF, EPUB, Kindle, Word, text and comics", true) }; val cloud = @Composable { m: Modifier -> way(m, Icons.cloud, "Cloud storage", "Choose your online drive in the window that opens", false) }
            if (wide) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) { files(Modifier.weight(1f).fillMaxHeight()); own(Modifier.weight(1f).fillMaxHeight()); cloud(Modifier.weight(1f).fillMaxHeight()) } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { files(Modifier.fillMaxWidth()); own(Modifier.fillMaxWidth()); cloud(Modifier.fillMaxWidth()) }
        }
        if (model.books.isNotEmpty()) item("find", { GridItemSpan(maxLineSpan) }) {
            if (wide) Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Part("Your books"); if (keys.size > 1) Chips(kinds, kind, Modifier.weight(1f)) { kind = it } else Spacer(Modifier.weight(1f)); SearchBox("Title or author", find, Modifier.width(270.dp)) { find = it } }
            else Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) { Part("Your books"); SearchBox("Title or author", find) { find = it }; if (keys.size > 1) Chips(kinds, kind, Modifier.requiredWidth(width), 20.dp) { kind = it } }
        }
        if (found.isEmpty() && model.books.isNotEmpty()) item("none", { GridItemSpan(maxLineSpan) }) { Words("No book matches “${find.trim()}”.", 16.sp) }
        items(found, { it.id }) { b ->
            Column(Modifier.tap(b.title) { model.held = app.bookworm.Held.Volume(b.id) }) {
                Box(Modifier.height(if (wide) 168.dp else 136.dp), Alignment.BottomStart) { Cover(b, (if (wide) 118.dp else 92.dp).coerceAtMost((if (wide) 166.dp else 134.dp) * b.widthMm / b.heightMm)) }
                Words(b.title, 15.sp, Modifier.padding(top = 10.dp), weight = FontWeight.Bold, lines = 2, height = 1.2.em); if (b.author.isNotEmpty()) Words(b.author, 14.sp, color = look.soft, lines = 1)
            }
        }
    }
}
@Composable private fun Modifier.sheetOr(main: Boolean, c: Color) = if (main) clip(RoundedCornerShape(28.dp)).background(c) else sheet(28.dp)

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
fun Bar(p: Float, high: Dp = 8.dp) { val look = LocalLook.current; Box(Modifier.fillMaxWidth().height(high).clip(CircleShape).background(look.track)) { if (p > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(.02f, 1f)).background(look.button, CircleShape)) } }

/** A white pill to search in. */
@Composable
fun SearchBox(hint: String, text: String, modifier: Modifier = Modifier, back: Color = LocalLook.current.panel, onDone: (() -> Unit)? = null, onText: (String) -> Unit) { val look = LocalLook.current
    Row(modifier.fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape).background(back).padding(start = 18.dp, end = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(Icons.search, size = 20.dp, width = 2f)
        Box(Modifier.weight(1f).padding(vertical = 12.dp)) { if (text.isEmpty()) Words(hint, 16.sp, color = look.soft, lines = 1); BasicTextField(text, onText, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true, textStyle = TextStyle(look.text, 16.sp, fontFamily = Type.figtree), cursorBrush = SolidColor(look.text), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onDone?.invoke() })) }
        if (text.isNotEmpty()) Box(Modifier.size(36.dp).tap("Clear") { onText("") }, Alignment.Center) { Icon(Icons.close, size = 16.dp, color = look.soft, width = 2.2f) }
    } }
