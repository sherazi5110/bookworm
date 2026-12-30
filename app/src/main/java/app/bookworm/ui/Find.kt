package app.bookworm.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bookworm.AppModel
import app.bookworm.data.Art
import app.bookworm.data.Catalogue
import app.bookworm.data.Clue
import app.bookworm.data.Facts
import app.bookworm.data.Format
import app.bookworm.data.Match
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val seen = android.util.LruCache<String, ImageBitmap>(90)

/** A small picture from the internet. [onGone] is called when there is none after all. */
@Composable
private fun Online(model: AppModel, url: String, modifier: Modifier, onGone: () -> Unit = {}) {
    val look = LocalLook.current
    val img by produceState(seen[url], url) {
        if (value == null) value = model.catalogue.picture(url)?.let { b -> withContext(Dispatchers.Default) { val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o); if (o.outWidth < 40) null else BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = (o.outWidth / 300).coerceAtLeast(1) })?.asImageBitmap() } }?.also { seen.put(url, it) }
        if (value == null) onGone()
    }
    Box(modifier.drawBehind { softShadow(5.dp.toPx(), look.shadow, 8.dp.toPx(), 4.dp.toPx(), .4f) }.clip(RoundedCornerShape(5.dp)).background(look.chip)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** Finds out about a book, or finds it another cover, in the open catalogues on the internet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FindCard(model: AppModel, f: AppModel.Finding, room: Dp, onClose: () -> Unit) {
    val b = model.book(f.book.id) ?: f.book; val scope = rememberCoroutineScope(); val look = LocalLook.current; val now = model.memory.facts[b.id]
    var clue by remember { mutableStateOf<Clue?>(null) }; var title by remember { mutableStateOf("") }; var author by remember { mutableStateOf("") }; var asked by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf<List<Match>?>(null) }; var busy by remember { mutableStateOf(true) }; var trouble by remember { mutableStateOf<String?>(null) }; var chosen by remember { mutableStateOf<Match?>(null) }; var writing by remember { mutableStateOf<Facts?>(null) }
    var covers by remember { mutableStateOf<List<Pair<Art, String>>>(emptyList()) }; var taking by remember { mutableStateOf(false) }; val gone = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(Unit) { val c = model.clue(b); clue = c; title = c.title; author = c.author; asked = 1 }
    LaunchedEffect(asked) {
        if (asked == 0) return@LaunchedEffect; busy = true; trouble = null; hits = null; covers = emptyList()
        val c = clue?.takeIf { it.title == title && it.author == author } ?: Clue(title.trim(), author.trim(), "", comic = if (b.comic) app.bookworm.data.Release.of(title.trim(), true)?.let { if (it.year.isEmpty()) it.copy(year = clue?.comic?.year.orEmpty()) else it } else null)
        try {
            val l = model.catalogue.search(c); hits = l; if (l.isEmpty()) trouble = "Nothing was found. Try fewer words, or only the title."
            if (f.coverOnly) { covers = l.flatMap { m -> m.art.map { it to m.facts.title } }.distinctBy { it.first.small }; for (m in l.filter { it.work != null && it.score > .6f }.take(3)) covers = (covers + model.catalogue.more(m).art.map { it to m.facts.title }).distinctBy { it.first.small } }
        } catch (_: Catalogue.Offline) { trouble = "The book catalogues could not be reached. Check that this device is online." }
        busy = false
    }
    fun take(a: Art, then: () -> Unit) { if (taking) return; taking = true; scope.launch { try { val p = model.fetchCover(a); if (p == null) model.message = "That cover could not be fetched." else { f.onCover?.invoke(p) ?: model.wear(b, p); then() } } finally { taking = false } } }
    val back = { if (writing != null) writing = null else if (chosen != null) chosen = null else onClose() }; BackHandler { back() }

    Sheet(room, 680.dp) {
        val one = chosen; val own = writing
        Top(if (own != null) "Write the details" else if (one != null) one.facts.title else if (f.coverOnly) "Find a cover" else "Find details", if (own != null) b.title else if (one != null) one.facts.author else if (b.comic) "In a catalogue of comics and two of books" else "In three open catalogues", onClose) { if (one == null) Cover(b, 58.dp) else one.art.firstOrNull()?.let { Online(model, it.small, Modifier.size(58.dp, 87.dp)) } }
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), Arrangement.spacedBy(14.dp)) {
            if (own != null) {
                Field("Title", own.title) { writing = own.copy(title = it) }; Field("Author", own.author) { writing = own.copy(author = it) }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Box(Modifier.weight(.4f)) { Field("Year", own.year) { t -> writing = own.copy(year = t.take(12)) } }; Box(Modifier.weight(.6f)) { Field("Publisher", own.publisher) { writing = own.copy(publisher = it) } } }
                Field("About the book", own.about) { writing = own.copy(about = it) }
                MainButton("Save", Modifier.fillMaxWidth()) { model.learn(b, own.copy(title = own.title.trim(), author = own.author.trim(), year = own.year.trim(), publisher = own.publisher.trim(), about = own.about.trim())); onClose() }
            } else if (one != null) Chosen(model, one, b, clue, taking, onBack = { chosen = null }) { facts, art -> if (art == null) { model.learn(b, facts); onClose() } else take(art) { model.learn(b, facts); onClose() } }
            else {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Box(Modifier.weight(.58f)) { Field("Title", title) { title = it } }; Box(Modifier.weight(.42f)) { Field("Author", author) { author = it } } }
                MainButton(if (busy) "Searching…" else "Search again", Modifier.fillMaxWidth(), Icons.search) { if (!busy && (title.isNotBlank() || author.isNotBlank())) asked++ }
                trouble?.let { Words(it, 16.sp, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                if (f.coverOnly) {
                    val l = covers.filter { it.first.small !in gone }
                    if (l.isNotEmpty()) Words(if (taking) "Fetching the cover…" else "Tap a cover to put it on the book", 16.sp, weight = FontWeight.SemiBold) else if (!busy && trouble == null) Words("No covers were found for this book.", 16.sp)
                    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(16.dp)) { l.forEachIndexed { i, (a, n) -> key(a.small) { val j = rememberJelly(); Online(model, a.small, Modifier.size(92.dp, 138.dp).jelly(j, .06f).tap("Cover ${i + 1}, $n") { take(a) { model.message = "${b.title} has a new cover."; onClose() } }) { gone[a.small] = true } } } }
                } else {
                    hits?.forEach { m -> key(m) {
                        val j = rememberJelly()
                        Row(Modifier.fillMaxWidth().jelly(j, .03f).clip(RoundedCornerShape(20.dp)).background(look.chip).tap("${m.facts.title}, ${m.facts.author}") { chosen = m }.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            if (m.art.isNotEmpty()) Online(model, m.art[0].small, Modifier.size(48.dp, 72.dp)) else Box(Modifier.size(48.dp, 72.dp).clip(RoundedCornerShape(5.dp)).background(look.chip), Alignment.Center) { Icon(Icons.book, color = look.soft, size = 22.dp) }
                            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Words(m.facts.title, 17.sp, weight = FontWeight.SemiBold, lines = 2); if (m.facts.author.isNotEmpty()) Words(m.facts.author, 15.sp, lines = 1); Words(listOf(m.facts.year, m.facts.publisher).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { m.facts.source }, 14.sp, color = look.soft, lines = 1) }
                            Icon(Icons.ahead, color = look.soft, size = 20.dp)
                        }
                    } }
                    if (!busy) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                        Flat("Write them myself", icon = Icons.pen, radius = 24.dp) { writing = (now ?: Facts()).let { it.copy(title = it.title.ifEmpty { b.title }, author = it.author.ifEmpty { b.author }) } }
                        if (now != null) Flat("Remove the details", icon = Icons.bin, radius = 24.dp) { model.forgetFacts(b); onClose() }
                    }
                }
                Words(if (b.comic) "Only the title and number of this comic are sent, never the comic itself." else "Only the title, author and ISBN of this book are sent, never the book itself.", 14.sp, color = look.soft)
            }
        }
    }
}

/** One of the books that were found, and what of it to keep. */
@Composable
private fun ColumnScope.Chosen(model: AppModel, m: Match, b: app.bookworm.data.Book, clue: Clue?, taking: Boolean, onBack: () -> Unit, onSave: (Facts, Art?) -> Unit) {
    var full by remember(m) { mutableStateOf(m) }; LaunchedEffect(m) { full = model.catalogue.more(m) }; val f = full.facts; val look = LocalLook.current
    val differs = f.title != b.title || f.author.isNotEmpty() && f.author != b.author; var names by remember(m) { mutableStateOf(b.author.isEmpty() || b.format in listOf(Format.PDF, Format.CBZ, Format.TXT)) }
    var pic by remember(m) { mutableStateOf(b.coverPath == null && b.style?.photo == null) }; var art by remember(m) { mutableStateOf<Art?>(null) }; val gone = remember(m) { mutableStateMapOf<String, Boolean>() }
    Told(f)
    if (differs) Choice("Use this title and author", "Now: ${b.title}${if (b.author.isEmpty()) "" else ", ${b.author}"}", names) { names = it }
    val l = full.art.filter { it.small !in gone }
    if (l.isNotEmpty()) {
        Choice("Use a cover from here", if (l.size > 1) "Pick one of ${l.size}" else "", pic) { pic = it }
        if (pic) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp)) { l.forEachIndexed { i, a -> key(a.small) {
            val on = (art ?: l[0]) == a; Box(Modifier.background(if (on) look.bar1 else Color.Transparent, RoundedCornerShape(9.dp)).padding(4.dp)) { Online(model, a.small, Modifier.size(80.dp, 120.dp).tap("Cover ${i + 1}") { art = a }.semantics { selected = on }) { gone[a.small] = true } }
        } } }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Flat("Back", Modifier.weight(1f).height(54.dp), radius = 27.dp, onClick = onBack)
        MainButton(if (taking) "Fetching…" else "Save", Modifier.weight(1f)) { onSave(f.copy(title = if (names) f.title else "", author = if (names) f.author else "").or((clue?.facts ?: Facts()).copy(title = "", author = "")), if (pic) art ?: l.firstOrNull() else null) }
    }
}

/** What is known about a book, as words. A long description is cut short until it is asked for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Told(f: Facts) {
    val look = LocalLook.current; var all by remember(f.about) { mutableStateOf(false) }; val long = f.about.length > 420
    val line = listOf(if (f.year.isEmpty()) "" else "First published ${f.year}".let { if (f.source.contains("Open Library")) it else "Published ${f.year}" }, f.publisher, f.language).filter { it.isNotEmpty() }.joinToString(", ")
    if (line.isNotEmpty()) Words(line, 16.sp, color = look.soft)
    if (f.about.isNotEmpty()) { Words(if (long && !all) f.about.take(400).substringBeforeLast(' ') + "…" else f.about, 16.sp, height = androidx.compose.ui.unit.TextUnit(1.5f, androidx.compose.ui.unit.TextUnitType.Em)); if (long) Flat(if (all) "Show less" else "Show more", radius = 24.dp) { all = !all } }
    if (f.subjects.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { f.subjects.forEach { Words(it, 14.sp, Modifier.background(look.chip, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) } }
    val from = listOf(if (f.isbn.isEmpty()) "" else "ISBN ${f.isbn}", if (f.source.isEmpty()) "" else "From ${f.source}").filter { it.isNotEmpty() }.joinToString(". "); if (from.isNotEmpty()) Words(from, 14.sp, color = look.soft)
}

/** In Settings: books that find their own section. */
@Composable
internal fun ColumnScope.SortSettings(model: AppModel) {
    val at = model.sorting; val l = model.loose
    Words("Bookworm looks at what the catalogues say about a book, at its title and author, and at its first pages, all on this device. A book you have moved yourself stays where you put it.", 16.sp)
    Choice("Sort books by themselves", "New books go to the section they belong in", model.memory.settings.sort) { on -> model.settings { it.copy(sort = on) }; if (on) model.sortNew() }
    if (at != null) { Words("Sorting ${(at.first + 1).coerceAtMost(at.second)} of ${at.second} books", 16.sp, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, weight = FontWeight.SemiBold); Bar(at.first / at.second.toFloat()) }
    else if (l.isNotEmpty()) MainButton(if (l.size == 1) "Sort 1 book now" else "Sort ${l.size} books now", Modifier.fillMaxWidth(), Icons.library) { model.sort(l) }
}

/** In Settings: the switch for new books, and the search for all of them. */
@Composable
internal fun ColumnScope.LookUpSettings(model: AppModel) {
    val set = model.memory.settings; val at = model.looking; val rest = model.books.filter { it.id !in model.memory.facts }
    Words("Bookworm can find the author, year, description and cover of a book in Open Library, Google Books and the Internet Archive. They are free and need no account. Only a book's title, author and ISBN are sent.", 16.sp)
    Choice("Look up new books", "By itself, whenever you add one", set.lookUp) { on -> model.settings { it.copy(lookUp = on) } }
    if (at != null) { Words("Looking up ${(at.first + 1).coerceAtMost(at.second)} of ${at.second} books", 16.sp, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, weight = FontWeight.SemiBold); Bar(at.first / at.second.toFloat()); Flat("Stop", radius = 24.dp) { model.stopLooking() } }
    else if (rest.isNotEmpty()) MainButton(if (rest.size == 1) "Find details for 1 book" else "Find details for ${rest.size} books", Modifier.fillMaxWidth(), Icons.search) { model.lookUp(rest) }
    else if (model.books.isNotEmpty()) Words("All your books have been looked up.", 16.sp)
}
