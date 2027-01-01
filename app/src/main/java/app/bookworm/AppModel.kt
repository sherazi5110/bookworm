package app.bookworm

import androidx.compose.runtime.mutableIntStateOf
import app.bookworm.voice.COMIC
import app.bookworm.voice.Ai
import app.bookworm.voice.AiTrouble
import app.bookworm.voice.FAR
import app.bookworm.voice.Far
import app.bookworm.voice.FarTrouble
import app.bookworm.voice.Keys
import app.bookworm.voice.Manner
import app.bookworm.voice.Mood
import app.bookworm.voice.Maker
import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.bookworm.data.Scout
import app.bookworm.data.*
import app.bookworm.ui.Fonts
import app.bookworm.voice.Listener
import app.bookworm.voice.Narrator
import app.bookworm.voice.Need
import app.bookworm.voice.Voices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

enum class Place { History }

enum class Tab { Library, Awards, Add, Settings }

/** A shelf section in the library. */
class Section(val key: String, val name: String, val note: String, val books: List<Book>, val things: List<Thing>, /** Its books show their covers. */ val covers: Boolean = false)

/** The sections a book can stand in. All but the first and last count towards the genre awards. */
val SHELVES = linkedMapOf("Mine" to "My books") + listOf("Novels", "Adventure", "Fantasy", "Mystery", "Ideas", "Poetry", "History", "Science", "Biography", "Children’s", "Plays", "Art").associateWith { it } + ("Comics" to "Comics and manga") + ("Eastern" to "Arabic, Urdu and Persian")

/** What stands on each shelf to begin with, and how far along it. */
private val STANDING = mapOf(
    "Continue" to listOf("alarm" to 1f, "lamp" to 1f), "Mine" to listOf("tulips" to .4f, "lantern" to .75f, "bonsai" to 1f, "candles" to 1f), "Awards" to listOf("brass" to .5f, "fern" to 1f),
    "Eastern" to listOf("diya" to .5f, "amphora" to 1f), "Ideas" to listOf("mantel" to .5f, "snake" to 1f), "Mystery" to listOf("hourglass" to .4f, "candle" to 1f), "Comics" to listOf("mug" to .5f, "globe" to 1f),
)
/** What else can stand about, in the order in which it is dealt out. */
private val POOL = listOf("peony", "globe", "vase", "pot", "cactus", "lamp", "ginger", "rubber", "succulent", "urn", "stones", "snake", "bowl", "candle", "amphora", "fern", "hourglass", "mug", "bonsai", "brass", "mantel", "tulips", "diya", "lantern", "alarm", "candles")
/** The place in the saved order where the shelves the reader has begun are kept. */
private const val ROWS = "#"
/** How well a book must fit to be taken without asking. */
private const val SURE = .84f
private val BLANK = Regex("Spare\\d+")
private fun blank(k: String) = BLANK.matches(k)

sealed interface Held { data class Volume(val id: String) : Held; data class Piece(val section: String, val id: Int) : Held; data class Space(val section: String, val at: Int) : Held; /** A book put on an empty shelf, which needs a name. */ data class Fresh(val id: String, val shelf: String, val from: String) : Held }

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val importer = Importer(app)
    val awards = store.awards()

    var memory by mutableStateOf(store.load()); private set
    private val tabNow = mutableStateOf(Tab.Library)
    var tab: Tab get() = tabNow.value; set(v) { if (v != tabNow.value) { Journal.note("Tab ${v.name}"); Learn.note("use", "tab ${v.name}") }; tabNow.value = v }
    var detail by mutableStateOf<Book?>(null)
    var openAward by mutableStateOf<Int?>(null)
    var reading by mutableStateOf<Book?>(null); private set
    var cameFrom: Rect? = null; private set
    /** Whether it came out of a row, turned and leaning, rather than with its cover to the room. */
    var cameTurned = false; private set
    /** The book being read is not in its place on the shelf of open books: it was taken from there, or is about to be put back there. */
    var away by mutableStateOf(false)
    /** Where the books on the first shelf stand on the screen. */
    val standing = HashMap<String, () -> Rect?>()
    private val told = mutableStateOf<String?>(null)
    var message: String? get() = told.value; set(v) { undo = null; if (v != null && v != told.value) Journal.note("Said: ${named(v)}"); told.value = v }
    /** Takes back what the message tells of. */
    var undo by mutableStateOf<(() -> Unit)?>(null); private set
    /** With the names of books marked, so that the log can be shown to others without them. */
    private fun named(s: String): String { var t = s; for (b in memory.imported.flatMap { listOf(it.title, memory.facts[it.id]?.title.orEmpty(), neat(it, it.format == Format.CBZ), neat(it, true)) }.distinct().filter { it.length > 1 }.sortedByDescending { it.length }) if (b in t && "«" !in t) t = t.replace(b, "«$b»"); return t }
    private fun told(b: Book) = "«${b.title}» (${b.format}, ${b.pages} pages)"
    var importing by mutableStateOf(false); private set
    /** The history, open over the tabs. */
    var place by mutableStateOf<Place?>(null)
    /** Awards just won, shown one after the other. */
    var won by mutableStateOf<List<Award>>(emptyList())

    /** Books just deleted: for a few seconds they can be had back. */
    private var leaving by mutableStateOf<Set<String>>(emptySet())
    val books: List<Book> get() = memory.imported.filter { it.id !in leaving }.map { b -> val f = memory.facts[b.id]; val drawn = b.format == Format.PDF && memory.strips[b.id] == true; val comic = drawn || b.format == Format.CBZ; b.copy(drawn = drawn, title = f?.title?.ifEmpty { null } ?: neat(b, comic), author = f?.author?.ifEmpty { null } ?: b.author, style = memory.covers[b.id], rtl = memory.sides[b.id] ?: b.rtl, genre = memory.homes[b.id] ?: if (comic) "Comics" else memory.found[b.id]?.ifEmpty { null } ?: "Mine") }
    private val names = HashMap<String, String>()
    /** Comics are passed round under names full of notes about the scan; only the title and the number are shown. */
    private fun neat(b: Book, comic: Boolean) = if (b.format != Format.PDF && b.format != Format.CBZ) b.title else names.getOrPut("$comic ${b.title}") { Release.of(b.title, comic)?.title ?: b.title }
    /** [b] under the name it came with. */
    private fun raw(b: Book) = if (memory.facts[b.id]?.title.isNullOrEmpty()) b.copy(title = memory.imported.find { it.id == b.id }?.title ?: b.title) else b
    val fonts = Fonts(app)
    /** The book whose cover is being changed. */
    var editing by mutableStateOf<Book?>(null)
    fun dress(b: Book, s: CoverStyle?) = change { it.copy(covers = if (s == null || s == CoverStyle()) it.covers - b.id else it.covers + (b.id to s)) }
    /** Turns a book round, so that it opens from the other side. */
    fun openFrom(b: Book, right: Boolean) { if (narrator.book?.id == b.id) narrator.stop(); turnRound(b, right) }
    private fun turnRound(b: Book, right: Boolean) = change { it.copy(sides = it.sides + (b.id to right)) }
    suspend fun addFont(uri: Uri): app.bookworm.ui.CoverFont? = try { withContext(Dispatchers.IO) { fonts.add(uri) } } catch (e: IllegalArgumentException) { message = e.message; null }
    /** Copies a picture into the app, small enough for a cover. */
    suspend fun addPicture(uri: Uri): String? = withContext(Dispatchers.IO) { importer.picture(uri) }.also { if (it == null) message = "That picture could not be opened." }

    // ---- what the internet knows about a book ----
    /** Being looked up: a book, whether only a cover is wanted, and who else is told about the new cover. */
    class Finding(val book: Book, val coverOnly: Boolean = false, val onCover: ((String) -> Unit)? = null)
    var finding by mutableStateOf<Finding?>(null)
    var catalogue = Catalogue()
    /** How many books have been looked up, out of how many, while that goes on. */
    var looking by mutableStateOf<Pair<Int, Int>?>(null); private set
    private var search: Job? = null
    suspend fun clue(b: Book) = withContext(Dispatchers.IO) { Clues.of(getApplication(), raw(b)) }
    /** The first of these pictures that can be had, kept in the app. */
    suspend fun fetchCover(a: Art): String? { for (u in a.large + a.small) { val b = catalogue.picture(u) ?: continue; withContext(Dispatchers.IO) { importer.picture(b) }?.let { return it } }; return null }
    fun learn(b: Book, f: Facts) { change { it.copy(facts = it.facts + (b.id to f)) }; sortAgain(b) }
    /** How many books have been sorted, out of how many, while that goes on. */
    var sorting by mutableStateOf<Pair<Int, Int>?>(null); private set
    /** Books nobody has put anywhere. */
    val loose: List<Book> get() = books.filter { it.id !in memory.homes }
    /** Finds the section for every one of [l] that the reader has not placed. */
    fun sort(l: List<Book>, quiet: Boolean = false) {
        val todo = l.filter { it.id !in memory.homes }; if (todo.isEmpty() || sorting != null) return
        viewModelScope.launch {
            sorting = 0 to todo.size; var moved = 0; var last = ""
            try { for ((i, b0) in todo.withIndex()) {
                look(b0); val b = book(b0.id) ?: continue
                val to = withContext(Dispatchers.IO) { val (own, text) = Sorter.open(getApplication(), raw(b)); val f = (memory.facts[b.id] ?: Facts()).or(own); Sorter.section(b.title.takeIf { it.any(Char::isLetter) } ?: own.title, b.author.ifEmpty { f.author }, f, text, b.format, b.rtl, b.comic || Release.of(raw(b).title)?.sure == true) } ?: ""
                sorting = i + 1 to todo.size; if (b.id in memory.homes || memory.imported.none { it.id == b.id }) continue
                if (to.isNotEmpty() && to != b0.genre) { moved++; last = "${b.title} is now in ${SHELVES[to]}." }; change { it.copy(found = it.found + (b.id to to)) }
            } } finally { sorting = null }
            if (!quiet) message = if (moved == 0) "Every book is where it belongs." else if (moved == 1) last else "$moved books have found their section."
        }
    }
    /** Something new is known about [b]: its section may be clearer now. */
    private fun sortAgain(b: Book) { if (memory.settings.sort && b.id !in memory.homes) viewModelScope.launch { while (sorting != null) delay(200); book(b.id)?.let { sort(listOf(it), true) } } }
    fun forgetFacts(b: Book) = change { it.copy(facts = it.facts - b.id) }
    /** Puts a picture on the front. The spine takes its main colour, unless the reader has chosen one. */
    fun wear(b: Book, picture: String) {
        val was = book(b.id)?.style ?: CoverStyle(); val old = was.photo?.let(::mainColour)
        dress(b, was.copy(photo = picture, drawing = true, color = if (was.color == null || was.color == old) mainColour(picture) else was.color))
    }
    private fun mainColour(path: String): Int? = try { android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })?.let(Importer::spineColor) } catch (_: RuntimeException) { null }

    /** Looks up every one of [l] and keeps only what is surely the same book. Titles written into a file stay as they are. */
    fun lookUp(l: List<Book>, quiet: Boolean = false) {
        if (looking != null || l.isEmpty()) return
        search = viewModelScope.launch {
            var found = 0; var asked = 0; var offline = false; looking = 0 to l.size; Journal.note("Looking up ${l.size} books")
            try {
                for (b in l) {
                    val c = clue(b); val m = try { catalogue.search(c).firstOrNull()?.takeIf { it.score >= SURE } } catch (_: Catalogue.Offline) { offline = true; break }; asked++; looking = asked to l.size
                    if (m == null) { if (c.facts != Facts()) learn(b, c.facts); continue }
                    val all = catalogue.more(m); val now = book(b.id) ?: continue; val same = Script.rtl(all.facts.title) == Script.rtl(now.title); found++
                    learn(b, all.facts.copy(title = if (same && b.format in listOf(Format.PDF, Format.CBZ, Format.TXT)) all.facts.title else "", author = if (now.author.isEmpty()) all.facts.author else "").or(c.facts.copy(title = "", author = "")))
                    if (now.coverPath == null && now.style?.photo == null) all.art.firstOrNull()?.let { fetchCover(it) }?.let { wear(b, it) }
                }
                message = if (offline) "The book catalogues could not be reached. Try again when you are online." else if (quiet) null else if (found == 0) "None of these books was found." else if (found == 1) "Found details for 1 book." else "Found details for $found of ${l.size} books."
            } finally { looking = null }
        }
    }
    fun stopLooking() { search?.cancel(); looking = null }

    fun book(id: String) = books.find { it.id == id }

    private var saving: Job? = null
    private fun change(f: (Memory) -> Memory) {
        memory = f(memory)
        saving?.cancel()
        saving = viewModelScope.launch { delay(400); val m = memory; withContext(Dispatchers.IO) { store.save(m) } }
    }

    /** Back to a new app with nothing in it. */
    @androidx.annotation.VisibleForTesting fun forget() { saving?.cancel(); memory = Memory(); reading = null; place = null; won = emptyList(); message = null; held = null; tab = Tab.Library; along = 0f; down = 0 to 0; choice = "All"; full = false; leaving = emptySet(); settingsTab = -1; stage = false; narrator.stop() }

    @androidx.annotation.VisibleForTesting fun fill(books: List<Book>) { memory = memory.copy(settings = memory.settings.copy(met = true, sort = false), imported = books, homes = books.filter { it.genre != "Mine" }.associate { it.id to it.genre }) }

    fun saveNow() { saving?.cancel(); store.save(memory); backUp() }

    // ---- backups ----
    private val backup = Backup(app); val dictionary = Dictionary(app)
    var backups by mutableStateOf(backup.saved); private set
    var working by mutableStateOf(false); private set
    private var copied: LocalDate? = null

    /** Once a day, after some reading or a change, without being asked. */
    private fun backUp() {
        val today = LocalDate.now(); val m = memory; if (!m.settings.daily || copied == today || m == Memory(m.settings)) return; copied = today
        viewModelScope.launch(Dispatchers.IO) {
            try { backup.daily(m); Journal.note("Daily backup made") } catch (e: java.io.IOException) { copied = null; Journal.trouble("Daily backup", e) }
            m.settings.folder?.let { f -> try { backup.toFolder(Uri.parse(f), m) } catch (e: Exception) { Journal.trouble("Backup folder", e); withContext(Dispatchers.Main) { message = "The backup folder could not be reached. Choose it again in Settings." } } }
            val s = backup.saved; withContext(Dispatchers.Main) { backups = s }
        }
    }

    private fun work(done: String, f: suspend () -> Unit) { if (working) return; working = true; viewModelScope.launch { message = try { f(); done } catch (e: CancellationException) { throw e } catch (e: ImportProblem) { e.message } catch (e: Exception) { Journal.trouble(done, e); "That did not work. Check that there is enough room, then try again." } finally { working = false } } }
    fun backUpTo(uri: Uri) = work("Backup saved.") { val m = memory; withContext(Dispatchers.IO) { (getApplication<Application>().contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException()).use { backup.write(it, m) } } }
    private suspend fun become(get: () -> Memory) {
        val now = memory; val m = withContext(Dispatchers.IO) { get().also { app.bookworm.ui.Own.load(getApplication()) } }; narrator.stop(true)
        reading = null; detail = null; saving?.cancel(); memory = m.copy(settings = m.settings.copy(folder = now.settings.folder), open = null); fonts.refresh(); withContext(Dispatchers.IO) { store.save(memory) }
    }
    fun restore(uri: Uri) = work("Everything is back.") { become { (getApplication<Application>().contentResolver.openInputStream(uri) ?: throw ImportProblem("That file could not be opened.")).use(backup::read) } }
    fun restore(day: LocalDate) = work("Everything is back as it was that day.") { become { backup.daily(day) } }
    fun useFolder(uri: Uri?) {
        val r = getApplication<Application>().contentResolver; val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        memory.settings.folder?.let { try { r.releasePersistableUriPermission(Uri.parse(it), flags) } catch (_: SecurityException) {} }
        if (uri != null) try { r.takePersistableUriPermission(uri, flags) } catch (_: SecurityException) { message = "That folder cannot be used."; return }
        settings { it.copy(folder = uri?.toString()) }; if (uri != null) work("A copy is in that folder. A new one is saved there each day you read.") { val m = memory; withContext(Dispatchers.IO) { backup.toFolder(uri, m) } }
    }

    fun settings(f: (Settings) -> Settings) { val was = memory.settings; change { it.copy(settings = f(it.settings)) }; if (memory.settings != was) changed(was) }
    private var before: Settings? = null; private var noting: Job? = null
    /** Notes which settings were changed, once the finger has left the slider; what was typed in stays out of it. */
    private fun changed(was: Settings) {
        if (before == null) before = was; noting?.cancel(); noting = viewModelScope.launch { delay(1200); val a = Store.settings(before ?: return@launch); val b = Store.settings(memory.settings); before = null
            val l = (a.keys().asSequence() + b.keys().asSequence()).distinct().filter { a.opt(it)?.toString() != b.opt(it)?.toString() }.map { k -> when (val v = b.opt(k)) { is Number, is Boolean -> "$k = $v"; null -> "$k = none"; else -> k } }.toList(); if (l.isNotEmpty()) Journal.note("Settings: ${l.joinToString()}") }
    }

    // ---- when something is wrong ----
    var canReport by mutableStateOf(false); private set; var reporting by mutableStateOf(false); private set; /** Whether it was sent, and where it is or why not. */ var reported by mutableStateOf<Pair<Boolean, String>?>(null)
    @androidx.annotation.VisibleForTesting var post: (String, String, String) -> String = { k, t, b -> Report.send(k, t, b) }
    private fun facts(): String { val a = getApplication<Application>(); val m = android.app.ActivityManager.MemoryInfo().also { a.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(it) }; val d = a.resources.displayMetrics; val s = memory.settings
        return "Bookworm ${Journal.version(a)}, Android ${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\nScreen ${d.widthPixels} × ${d.heightPixels} at ${d.densityDpi}, memory ${m.availMem / 1_000_000} of ${m.totalMem / 1_000_000} MB free, room ${a.filesDir.usableSpace / 1_000_000} MB\n" +
            "Books ${memory.imported.groupingBy { it.format }.eachCount().entries.joinToString { "${it.key} ${it.value}" }.ifEmpty { "none" }}; voices and packs ${voices.here.joinToString().ifEmpty { "none" }}; reading with an AI ${if (s.ai) "on" else "off"}, voice on a computer ${if (s.farBase.isEmpty()) "off" else "on"}" }
    private fun logged(log: Boolean) = if (log) Journal.read().takeLast(600) else emptyList()
    fun report(said: String, log: Boolean) = Report.title(said, Journal.crash) + "\n\n" + Report.body(said, facts(), logged(log))
    fun reportLink(said: String, log: Boolean, then: (String, String) -> Unit) { viewModelScope.launch { val (l, all) = withContext(Dispatchers.IO) { val g = logged(log); Report.link(said, facts(), g, Journal.crash) to Report.body(said, facts(), g) }; Journal.note("A report is opened on GitHub"); then(l, all) } }
    fun sendReport(said: String, log: Boolean) { if (reporting) return; if (said.isBlank() && Journal.crash == null) { reported = false to "Write a few words about what went wrong first."; return }; reporting = true; reported = null
        viewModelScope.launch { try { val u = withContext(Dispatchers.IO) { val k = keys.get(Report.KEY) ?: throw ReportTrouble("The key could not be opened any more. Paste it again."); post(k, Report.title(said, Journal.crash), Report.body(said, facts(), logged(log))) }; Journal.crash = null; Journal.note("A report was sent"); reported = true to u } catch (e: ReportTrouble) { Journal.trouble("Sending a report: ${e.message}"); reported = false to e.message.orEmpty() } finally { reporting = false } } }
    fun keepReportKey(k: String) { canReport = keys.put(Report.KEY, k); reported = null; if (!canReport) message = "The key could not be kept on this device." }
    fun dropReportKey() { keys.drop(Report.KEY); canReport = false; reported = null }
    fun saveLog(u: Uri) = work("The log is saved.") { withContext(Dispatchers.IO) { val t = Journal.read().joinToString("\n"); (getApplication<Application>().contentResolver.openOutputStream(u, "wt") ?: throw java.io.IOException()).use { it.write(t.toByteArray()) } } }
    /** Day or night by the clock. It changes only when one turns into the other, so that the reader can have it differently until then. */
    fun sun() { val h = LocalTime.now().hour; setNight(h < 7 || h >= 19) }
    fun setNight(on: Boolean) = settings { it.copy(night = on, darkPages = on) }

    /** The ornaments a shelf has to begin with: those of its own, then others from the pool, none of them already [used] on the same screen. */
    private fun deal(key: String, n: Int, used: Set<String>): List<Pair<String, Float>> {
        val own = STANDING[key].orEmpty(); val rest = POOL.indices.map { POOL[(2 * (n % 5) + it) % POOL.size] }.filter { k -> k !in used && own.none { it.first == k } }
        return if (own.isEmpty()) rest.take(6).mapIndexed { i, k -> k to if (i == 0) .5f else 1f } else own + rest.take(4).map { it to 1f }
    }
    private fun shelf(key: String, name: String, note: String, books: List<Book>, count: Int = books.size, free: Float = 0f, n: Int = key.hashCode() and 0xffff, used: Set<String> = emptySet(), gone: Set<String> = emptySet()): Section {
        val all = deal(key, n, used); val own = STANDING[key]?.size ?: 2
        // a long shelf with few books has room for a few more
        val some = if (key == "Continue" || key == "Awards") all.take(own) else all.take((free / 330).toInt().coerceIn(own, own + 4))
        return Section(key, name, note, books, memory.things[key] ?: some.mapIndexed { i, (kind, part) -> Thing(i, kind, if (count == 0) 1 else (count * part).roundToInt(), gap = Thing.AUTO) }.filter { it.kind !in gone })
    }

    /** What the library has on its shelves now. */
    private var shown: List<Section> = emptyList()

    /** The choices above the shelves: every section that has books, and the finished ones if they are kept apart. */
    val choices: List<Pair<String, String>> get() { val by = books.filterNot(::apart); return listOf("All" to "All") + sectionNames.filter { (k, _) -> by.any { it.genre == k } }.toList() + if (memory.settings.hideDone && books.any(::apart)) listOf("Done" to "Finished") else emptyList() }
    private fun apart(b: Book) = memory.settings.hideDone && b.id in memory.finished
    /** The books of one choice, in the order that was asked for. */
    fun chosen(key: String): List<Book> {
        val all = if (key == "Done") books.filter(::apart) else books.filterNot(::apart); val by = all.groupBy { it.genre }
        val l = if (key == "All" || key == "Done") sectionNames.keys.flatMap { k -> ordered(k, by[k].orEmpty()) } else ordered(key, by[key].orEmpty())
        val name = java.text.Collator.getInstance(); fun bare(t: String) = t.removePrefix("The ").removePrefix("A ").removePrefix("An ")
        return when (memory.settings.sortBy) { 1 -> { val last = HashMap<String, Long>(); memory.visits.forEach { v -> last[v.book] = maxOf(last[v.book] ?: 0, v.start) }; l.sortedByDescending { last[it.id] ?: 0 } }; 2 -> l.sortedWith(compareBy(name) { bare(it.title) }); 3 -> l.sortedWith(compareBy(name) { it.author.ifEmpty { "\uffff" } }); 4 -> { val at = memory.imported.withIndex().associate { it.value.id to it.index }; l.sortedBy { at[it.id] } }; else -> l }
    }
    /**
     * Puts the books of one choice on shelves [view] long, [wide] being how much room each needs. The first shelf keeps some of it free for ornaments, if it is a long one.
     * Ornaments nobody has placed stand behind the last book; the ones the reader had on other shelves come along.
     */
    fun shelve(key: String, view: Float, covers: Boolean, wide: (Book) -> Float): List<Section> {
        val l = chosen(key); val rows = ArrayList<List<Book>>(); val set = memory.settings; val roomy = view > 900 && set.plants < 2; var row = ArrayList<Book>(); var w = 0f
        for (b in l) { val n = wide(b); if (row.isNotEmpty() && w + n > view - if (rows.isEmpty() && roomy) 250f else 24f) { rows += row; row = ArrayList(); w = 0f }; row += b; w += n }
        if (row.isNotEmpty() || rows.isEmpty()) rows += row
        val name = if (key == "All") "All books" else if (key == "Done") "Finished" else sectionNames[key] ?: key; val note = if (l.size == 1) "1 book" else "${l.size} books"
        val brought = if (key == "All") memory.things.filterKeys { it.substringBefore('#') !in listOf("All", "Awards", "Continue") }.values.flatten().distinctBy { it.kind } else emptyList()
        val out = rows.mapIndexed { i, r ->
            val k = if (i == 0) key else "$key#${i + 1}"; val last = i == rows.lastIndex || i == 0 && roomy; val free = view - 24 - r.sumOf { wide(it).toDouble() }.toFloat()
            val dealt = if (!last && set.plants != 1 || free < 120) emptyList() else if (brought.isNotEmpty() && i == rows.lastIndex && rows.indices.none { j -> memory.things.containsKey(if (j == 0) key else "$key#${j + 1}") }) brought.take(6).mapIndexed { n, t -> t.copy(id = n, at = Thing.LAST, gap = Thing.AUTO) }
                else deal(if (key == "All") "#$i" else key, i + 3 * (key.hashCode() and 3), emptySet()).take(if (set.plants == 1) 4 else if (free > 900) 3 else 2).mapIndexed { n, (kind, _) -> Thing(n, kind, Thing.LAST, gap = Thing.AUTO) }
            Section(k, name, note, r, if (set.plants == 2) emptyList() else memory.things[k] ?: dealt, covers)
        }
        shown = shown.filter { it.key.substringBefore('#') != key } + out; return out
    }
    /** Stands a book beside others on a shelf that holds several sections, or on any other shelf. It joins the section of its neighbour. */
    fun stand(id: String, from: String, to: String, after: String?, before: String?, things: List<Thing>? = null) {
        val k = to.substringBefore('#'); if (k == "Continue") { putBook(id, from, to, after, before, things); return }
        if (memory.settings.sortBy != 0 && from.substringBefore('#') == k) { carried = true; message = "Books are sorted for you. Choose “As I place them” in Settings, Library, to move them yourself."; return }
        if (k != "All" && k != "Done") { putBook(id, from, to, after, before, things); return }
        val b = book(id) ?: return; val near = listOfNotNull(after, before).mapNotNull(::book); val z = (near.find { it.genre == b.genre } ?: near.firstOrNull() ?: b).genre
        if (things != null) arrange(to, things); putBook(id, from, z, after?.takeIf { book(it)?.genre == z }, before?.takeIf { book(it)?.genre == z })
    }

    /** The books of a section in the order the reader has stood them in, with new ones in front. */
    private fun ordered(section: String, l: List<Book>): List<Book> { val o = memory.order[section] ?: return l; val at = o.withIndex().associate { it.value to it.index }; return l.sortedBy { at[it.id] ?: -1 } }

    val sections: List<Section> get() {
        val all = books; val by = all.groupBy { it.genre }; val begun = memory.order[ROWS].orEmpty().filter { it in by }
        fun put(key: String, name: String, note: String, books: List<Book>, count: Int = books.size) = shelf(key, name, note, books, count)
        fun own(k: String): Section { val l = ordered(k, by[k].orEmpty()); return put(k, sectionNames.getValue(k), if (l.isEmpty()) "Your books will stand here" else if (l.size == 1) "1 book" else "${l.size} books", l) }
        val recent = memory.recent.mapNotNull { id -> all.find { it.id == id } }.take(20)
        return (if (recent.isEmpty()) emptyList() else listOf(put("Continue", "Continue reading", "Tap a book to carry on", recent))) +
            ((if (all.isEmpty() || "Mine" in by) listOf("Mine") else emptyList()) + sectionNames.keys.filter { it != "Mine" && it in by && it !in begun }).map(::own) +
            put("Awards", "Your awards", if (memory.earned.isEmpty()) "The first ones to win" else "Tap a trophy to see them all", emptyList(), 6) + begun.filter { it != "Mine" }.map(::own)
    }

    /** Every section a book can stand in: the usual ones, then those the reader has made. */
    val sectionNames: Map<String, String> get() = SHELVES + memory.homes.values.filter { it !in SHELVES }.distinct().associateWith { it }

    // ---- moving things about on the shelves ----
    /** What was held: a book, an ornament, or an empty place on a shelf. */
    var held by mutableStateOf<Held?>(null)
    /** A question is open inside a tab, so the navigation bar steps aside. */
    var asking by mutableStateOf(false)
    /** How far along the books being read the reader was, and how far down the library. */
    var along = 0f; var down = 0 to 0
    /** Which books the library shows, and whether all of them. */
    var choice by mutableStateOf("All"); var full by mutableStateOf(false)

    /** Forgets where the reader has put [b], and finds its section again. */
    fun release(b: Book) { change { it.copy(homes = it.homes - b.id) }; book(b.id)?.let { sort(listOf(it)) } }
    fun moveTo(b: Book, section: String) = (if (section == "Comics" && b.format == Format.PDF) isComic(b, true) else Unit).let { change { it.copy(homes = it.homes + (b.id to section)) } }.also { message = "${b.title} is now in ${sectionNames[section]}." }
    fun things(section: String) = memory.things[section] ?: (shown + sections).find { it.key == section }?.things.orEmpty()
    /** How many books stand on a shelf. */
    fun standing(section: String) = if (section == "Awards") 6 else (shown + sections).find { it.key == section }?.books?.size ?: 0
    /** What stands behind the last book stays there when more books come. */
    private fun last(things: List<Thing>, books: Int) = things.map { if (it.at >= books) it.copy(at = Thing.LAST) else it }
    fun arrange(section: String, things: List<Thing>) = change { it.copy(things = it.things + (section to last(things, standing(section)))) }
    fun changeThing(section: String, id: Int, f: (Thing) -> Thing) = arrange(section, things(section).map { if (it.id == id) f(it) else it })
    fun removeThing(section: String, id: Int) = arrange(section, things(section).filter { it.id != id })
    /** Stands something new after [at] books, or right beside the ornament [beside]. */
    fun addThing(section: String, kind: String, at: Int, beside: Int? = null) { val l = things(section); val new = Thing((l.maxOfOrNull { it.id } ?: -1) + 1, kind, at); val i = l.indexOfFirst { it.id == beside }; arrange(section, if (i < 0) l + new else l.take(i + 1) + new + l.drop(i + 1)) }
    /** Puts a new picture on the front of a book. */
    fun coverPhoto(b: Book, uri: Uri) { viewModelScope.launch { addPicture(uri)?.let { p -> wear(b, p) } } }
    fun resetThings() = change { it.copy(things = emptyMap()) }

    /** A book has just been carried off by hand, so the library must not turn back to the first screen for it. */
    var carried = false
    /**
     * Stands a book that came from the shelf [from] on the shelf [to]: after the book [after], before the book [before], or at the end.
     * On the first shelf it is only listed as being read; taken from there it is no longer listed.
     */
    fun putBook(id: String, from: String, to: String, after: String?, before: String?, things: List<Thing>? = null) {
        val b = book(id) ?: return; val a = from.substringBefore('#'); val z = to.substringBefore('#'); carried = true
        // the ornaments of both shelves stay between the books where they stood
        fun fixed(k: String) = k.substringBefore('#') != "Continue" || memory.things.containsKey(k)
        if (from != to && fixed(from)) { val i = shown.find { it.key == from }?.books?.indexOfFirst { it.id == id } ?: -1; if (i >= 0) arrange(from, things(from).map { if (it.at > i && it.at < Thing.LAST) it.copy(at = it.at - 1) else it }) }
        if (things != null && fixed(to)) arrange(to, things)
        fun into(l: List<String>): List<String> { val rest = l - id; val i = after?.let { rest.indexOf(it) + 1 }?.takeIf { it > 0 } ?: before?.let { rest.indexOf(it) }?.takeIf { it >= 0 } ?: rest.size; return rest.take(i) + id + rest.drop(i) }
        if (z == "Continue") { change { it.copy(recent = into(it.recent)) }; return }
        val there = ordered(z, books.filter { it.genre == z }).map { it.id }
        change { it.copy(homes = if (b.genre == z) it.homes else it.homes + (id to z), order = it.order + (z to into(there)), recent = if (a == "Continue") it.recent - id else it.recent) }
        if (z == "Comics" && b.format == Format.PDF) isComic(b, true)
        if (b.genre != z) message = "${b.title} is now in ${sectionNames[z]}."
    }
    /** Begins a shelf called [name] where the empty shelf [spare] is, with one book on it. */
    fun beginShelf(name: String, id: String, spare: String, from: String) {
        val key = sectionNames.entries.find { it.value.equals(name, true) }?.key ?: name; val n = spare.removePrefix("Spare").toIntOrNull()
        if (n == null || key == "Mine" || sections.any { it.key == key }) { putBook(id, from, key, null, null); return }
        val rows = memory.order[ROWS].orEmpty().filter { k -> blank(k) || sections.any { it.key == k } }; val at = rows.indexOf(spare)
        // the empty shelves above it stay where they are, and those below it move up by one name
        val list = if (at >= 0) rows.take(at) + key + rows.drop(at + 1) else rows.dropLastWhile { blank(it) } + (1 until n).map { "Spare$it" }.filter { it !in rows } + key
        val kept = things(spare).map { it.copy(at = 1) }; val touched = memory.things.containsKey(spare); val moved = memory.things.filterKeys { blank(it) && it.removePrefix("Spare").toInt() > n && at < 0 }
        change { m -> m.copy(order = m.order + (ROWS to list), things = m.things - spare - moved.keys + moved.mapKeys { "Spare${it.key.removePrefix("Spare").toInt() - 1}" } + if (touched) mapOf(key to kept) else emptyMap()) }
        putBook(id, from, key, null, null)
    }
    /** Stands ornament [id] of the shelf [from] on the shelf [to], where [there] is everything that stands on it then and [left] what stays behind. */
    fun putThing(from: String, to: String, left: List<Thing>, there: List<Thing>) = change { it.copy(things = it.things + (from to last(left, standing(from))) + (to to last(there, standing(to)))) }

    // ---- highlights and words ----
    fun highlight(b: Book, h: Highlight) = change { m ->
        val had = m.highlights[b.id].orEmpty(); val today = LocalDate.now().toEpochDay(); val d = m.days[today] ?: Day(); val fresh = had.none { it.from < h.to && it.to > h.from }
        // a new one swallows those it runs across, so colours never lie over each other
        m.copy(highlights = m.highlights + (b.id to (had.filter { it.to <= h.from || it.from >= h.to } + h).sortedBy { it.from }), days = if (fresh) m.days + (today to d.copy(notes = d.notes + 1)) else m.days)
    }
    fun unlight(id: String, h: Highlight) = change { it.copy(highlights = it.highlights + (id to it.highlights[id].orEmpty() - h)) }
    fun looked(word: String) = change { it.copy(words = (listOf(word) + (it.words - word)).take(300)) }
    fun forgetWord(word: String) = change { it.copy(words = it.words - word) }
    fun clearHistory() = change { it.copy(visits = emptyList(), words = emptyList()) }

    /** Takes [b] off the shelves. It can be had back while the message about it is there. */
    fun discard(b: Book) {
        detail = null; if (narrator.book?.id == b.id) narrator.stop(true); leaving = leaving + b.id; message = "“${b.title}” is deleted."
        val job = viewModelScope.launch { delay(5600); remove(b); leaving = leaving - b.id }
        undo = { job.cancel(); leaving = leaving - b.id; message = null }
    }
    /** Says that a book has been read to the end, or that it has not. */
    fun finish(b: Book, on: Boolean) { change { m -> val today = LocalDate.now().toEpochDay(); if (on) m.copy(finished = m.finished + (b.id to (m.finished[b.id] ?: today)), progress = m.progress + (b.id to 1f), recent = m.recent - b.id) else m.copy(finished = m.finished - b.id, progress = m.progress + (b.id to (if (b.format == Format.PDF || b.format == Format.CBZ) ((m.position[b.id] ?: 0) / b.pages.coerceAtLeast(1).toFloat()).coerceAtMost(.99f) else 0f))) }; message = if (on) "${b.title} is finished." else "${b.title} is not finished any more."; checkAwards() }

    fun remove(b: Book) {
        Journal.note("Removed ${told(b)}")
        if (narrator.book?.id == b.id) narrator.stop(true) else narrator.letGo()
        change { it.copy(imported = it.imported.filter { x -> x.id != b.id }, recent = it.recent - b.id, position = it.position - b.id, progress = it.progress - b.id, marks = it.marks - b.id, covers = it.covers - b.id, sides = it.sides - b.id, homes = it.homes - b.id, found = it.found - b.id, highlights = it.highlights - b.id, tunes = it.tunes - b.id, tongues = it.tongues - b.id, heard = it.heard - b.id, within = it.within - b.id, facts = it.facts - b.id, strips = it.strips - b.id, order = it.order.mapValues { (_, l) -> l - b.id }) }
        detail = null
        viewModelScope.launch(Dispatchers.IO) { scout.gone(b.id); importer.delete(b); app.bookworm.reader.Shelved.forget(getApplication(), b); app.bookworm.voice.Print.forget(getApplication(), b) }
    }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true; var added = 0; var problem: String? = null; var last: Book? = null; val fresh = ArrayList<Book>()
            for (u in uris) try {
                val b = withContext(Dispatchers.IO) { importer.import(u) }; last = b; Journal.note("Added ${told(b)}")
                if (memory.imported.none { it.id == b.id }) { change { it.copy(imported = listOf(b) + it.imported) }; added++; fresh += b; if (b.format == Format.CBZ) withContext(Dispatchers.IO) { try { java.util.zip.ZipFile(b.filePath!!).use(Comics::info) } catch (_: java.io.IOException) { null } }?.let { f -> learn(b, f) } }
            } catch (e: CancellationException) { throw e } catch (e: ImportProblem) { problem = e.message; Journal.trouble("Adding a book", e) } catch (e: Exception) { problem = "That file could not be opened."; Journal.trouble("Adding a book", e) }
            importing = false; if (memory.settings.lookUp) lookUp(fresh.mapNotNull { book(it.id) }, true)
            if (memory.settings.sort) sort(fresh.mapNotNull { book(it.id) }, true) else fresh.forEach { look(it) }
            message = problem ?: when { added == 0 -> "That book is already on your shelf."; added == 1 -> "${last?.let { book(it.id) }?.title} is on your shelf."; else -> "$added books are on your shelf." }
            if (added == 1) detail = last?.let { book(it.id) }
        }
    }

    // ---- books that are already on the device ----
    val scout = Scout(app)
    /** Whether Android lets Bookworm look through the storage; and how many books it has looked at, out of how many, while it does. */
    var storage by mutableStateOf(false); private set
    var gathering by mutableStateOf<Pair<Int, Int>?>(null); private set
    private var round: Job? = null
    /** Brings in the books on the device that are not here yet. [told] says so too when there are none. */
    fun gather(told: Boolean = false) {
        storage = scout.allowed(); if (!storage || !memory.settings.gather || round?.isActive == true) return
        round = viewModelScope.launch { try {
            val found = withContext(Dispatchers.IO) { scout.find() }; val fresh = ArrayList<Book>(); var full = false
            if (found.isNotEmpty()) { Journal.note("Found ${found.size} book files on the device"); gathering = 0 to found.size }
            for ((i, part) in found.chunked(6).withIndex()) {
                val (got, done) = withContext(Dispatchers.IO) { val got = ArrayList<Book>(); val done = ArrayList<java.io.File>()
                    for (f in part) { if (!scout.fits(f)) { full = true; break }
                        try { if (!scout.isPdf(f)) { val b = f.inputStream().use { importer.import(it, f.name) }; if (memory.imported.any { it.id == b.id }) Unit else if (b.format !in Scout.BOOKS || scout.isGone(b.id)) importer.delete(b) else if (got.none { it.id == b.id }) got += b } }
                        catch (e: CancellationException) { throw e } catch (e: Exception) { Journal.trouble("A book on the device", e) } catch (e: OutOfMemoryError) { Journal.trouble("A book on the device", e) }
                        done += f }
                    got to done }
                val new = got.filter { b -> memory.imported.none { it.id == b.id } }
                if (new.isNotEmpty()) { change { it.copy(imported = new.reversed() + it.imported) }; fresh += new; for (b in new) if (b.format == Format.CBZ) withContext(Dispatchers.IO) { try { java.util.zip.ZipFile(b.filePath!!).use(Comics::info) } catch (_: java.io.IOException) { null } }?.let { f -> learn(b, f) } }
                withContext(Dispatchers.IO) { scout.looked(done) }; gathering = minOf((i + 1) * 6, found.size) to found.size; if (full || !memory.settings.gather) break
            }
            gathering = null; val l = fresh.mapNotNull { book(it.id) }
            if (l.isNotEmpty()) { if (memory.settings.lookUp) lookUp(l, true); if (memory.settings.sort) sort(l, true) else l.forEach { look(it) } }
            val n = if (fresh.size == 1) "1 book from this device is" else "${fresh.size} books from this device are"
            if (full && (told || fresh.isNotEmpty())) message = if (fresh.isEmpty()) "There is not enough free space to add the books on this device." else "$n on your shelf. There is no space for the rest." else if (fresh.isNotEmpty()) message = "$n on your shelf." else if (told) message = "No new books on this device."
        } finally { gathering = null } }
    }

    // ---- reading ----
    fun open(b: Book, from: Rect? = null, turned: Boolean = false) {
        cameFrom = from; Journal.note("Opened ${told(b)} at ${memory.position[b.id] ?: 0}"); cameTurned = turned && from != null; away = from != null && !turned; reading = b
        // a book that has been listened to is likely to be listened to again
        if (b.id in memory.heard) narrator.warm(b); Learn.note("use", "open", null, "kind" to b.format.name, "comic" to b.comic)
        change { it.copy(open = b.id) }; if (b.format == Format.PDF && b.id !in memory.strips) viewModelScope.launch { look(b) }
    }
    /** The book lies open and hides the shelves: now it can move to the front of the first one. */
    fun began(b: Book) { if (memory.recent.firstOrNull() != b.id) change { it.copy(recent = (listOf(b.id) + (it.recent - b.id)).take(20)) } }

    private var ahead: Job? = null
    /** Gets the pages of [l] ready while nobody is waiting for them. */
    fun prepare(l: List<Pair<Book, app.bookworm.reader.PageStyle>>, wait: Long = 0) {
        ahead?.cancel(); ahead = viewModelScope.launch(Dispatchers.Default) { delay(wait); for ((b, s) in l) try { app.bookworm.reader.Pages.prepare(getApplication(), b, s) } catch (e: CancellationException) { throw e } catch (_: Exception) {} catch (_: OutOfMemoryError) {} }
    }

    /** What the reader shares to make the app better, and whether they were asked. */
    var shares by mutableStateOf(Learn.on to Learn.ai); private set
    var asked by mutableStateOf(Learn.asked(getApplication())); private set
    fun share(problems: Boolean, better: Boolean) { Learn.choose(getApplication(), problems, better); shares = Learn.on to Learn.ai; asked = true; Journal.note("Sharing problems $problems, what the AI set right $better") }
    fun forgetShared() { viewModelScope.launch { val ok = withContext(Dispatchers.IO) { Learn.forget(getApplication()) }; message = if (ok) "Everything sent from this device is deleted." else "That needs the internet. Try again later." } }

    fun closeBook() { reading?.let { Journal.note("Closed ${told(it)} at ${memory.position[it.id] ?: 0}") }; reading = null; change { it.copy(open = null) }; checkAwards() }

    /** Opens a book at a marked place. */
    fun openAt(b: Book, position: Int) { change { it.copy(position = it.position + (b.id to position)) }; open(b) }

    /** Adds to this sitting, or starts a new one after half an hour away. */
    private fun visit(m: Memory, b: Book, seconds: Int, pages: Int): List<Visit> {
        val now = System.currentTimeMillis() / 1000; val v = m.visits.firstOrNull()
        return if (v != null && v.book == b.id && now - (v.start + v.seconds) < 1800) listOf(v.copy(seconds = v.seconds + seconds, pages = v.pages + pages)) + m.visits.drop(1) else (listOf(Visit(b.id, b.title, now - seconds, seconds, pages)) + m.visits).take(3000)
    }

    fun turnedTo(b: Book, position: Int, progress: Float, pages: Int) {
        change { m ->
            val today = LocalDate.now().toEpochDay(); val d = m.days[today] ?: Day()
            val done = pages > 0 && progress >= 1f && b.id !in m.finished
            m.copy(
                position = m.position + (b.id to position), progress = m.progress + (b.id to progress),
                days = if (pages > 0) m.days + (today to d.copy(pages = d.pages + pages)) else m.days,
                visits = if (pages > 0) visit(m, b, 0, pages) else m.visits,
                finished = if (done) m.finished + (b.id to today) else m.finished,
            )
        }
        if (progress >= 1f) checkAwards()
    }

    fun readFor(b: Book, seconds: Int, aloud: Boolean = false) = change { m ->
        val today = LocalDate.now().toEpochDay(); val d = m.days[today] ?: Day(); val hour = LocalTime.now().hour
        m.copy(days = m.days + (today to d.copy(seconds = d.seconds + seconds, early = d.early || hour in 4..7, late = d.late || hour >= 21, heard = d.heard + if (aloud) seconds else 0)), visits = visit(m, b, seconds, 0))
    }.also { checkAwards() }

    fun mark(b: Book, position: Int) = change { m ->
        val had = m.marks[b.id].orEmpty(); val on = position !in had
        val today = LocalDate.now().toEpochDay(); val d = m.days[today] ?: Day()
        m.copy(marks = m.marks + (b.id to if (on) had + position else had - position), days = m.days + (today to d.copy(notes = (d.notes + if (on) 1 else -1).coerceAtLeast(0))))
    }

    private fun checkAwards() {
        val got = awards.earned(memory, books); val fresh = got - memory.earned.keys
        if (fresh.isEmpty()) return
        val today = LocalDate.now().toEpochDay()
        change { it.copy(earned = it.earned + fresh.associateWith { today }) }
        if (memory.settings.tell) won = won + fresh.sorted().map { awards.all[it] }
    }

    // ---- reading aloud ----
    val voices = Voices(app, viewModelScope)
    var narrator by mutableStateOf(Narrator(app, voices, viewModelScope, { memory.settings })); private set
    /** Whether the narrator's own screen is up. */
    var stage by mutableStateOf(false)
    /** Which page of the settings is open. */
    /** Which set of awards is on show. */
    var awardSet by mutableStateOf(0)
    /** The open page of the settings; before any was chosen a phone shows the list of them. */
    var settingsTab by mutableStateOf(-1)
    private var letters = 0

    @androidx.annotation.VisibleForTesting fun rememberHeard(b: Book, position: Int) = change { it.copy(heard = it.heard + (b.id to position)) }
    @androidx.annotation.VisibleForTesting fun lend(n: Narrator) { narrator.stop(); narrator = n; wire() }

    init {
        wire(); voices.arrived = { p -> val n = narrator.need; if (n != null && (if (n is Need.Comics) p.id == COMIC.id else n.lang in p.langs)) carryOn() }
    }

    /** Makes ornaments of what is on one of the reader's own pictures. */
    suspend fun addOwn(uri: Uri): List<String> = withContext(Dispatchers.IO) { app.bookworm.ui.Own.add(getApplication(), uri) }.also { if (it.isEmpty()) message = "That picture could not be opened." }
    /** Throws such an ornament away, wherever it stands. */
    fun dropOwn(key: String) { change { m -> m.copy(things = m.things.mapValues { (_, l) -> l.filter { it.kind != key } }) }; viewModelScope.launch(Dispatchers.IO) { app.bookworm.ui.Own.remove(getApplication(), key) } }

    private fun wire() {
        app.bookworm.ui.Own.load(getApplication())
        narrator.tongue = { memory.tongues[it.id] }; narrator.about = { b -> memory.facts[b.id]?.let { "${it.language} ${it.title} ${it.author}" }.orEmpty() }; narrator.tune = { memory.tunes[it.id] }; narrator.skips = { memory.skips[it.id].orEmpty() }
        // what the reader has chosen is not changed again
        narrator.turned = { b, right -> if (b.id !in memory.sides && b.rtl != right) { turnRound(b, right); if (reading?.id == b.id) reading = book(b.id); if (detail?.id == b.id) detail = book(b.id); message = if (right) "This one is read from right to left, so its pages turn that way now." else "This one is read from left to right, so its pages turn that way now." } }
        narrator.listener = object : Listener {
            override fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int) {
                val was = memory.heard[book.id]; change { it.copy(heard = it.heard + (book.id to position), within = it.within + (book.id to within)) }
                // with the book open its pages turn, and count, by themselves
                if (reading?.id != book.id) { this@AppModel.letters += letters; val pages = if (drawn(book)) (if (was != null && position == was + 1) 1 else 0) else this@AppModel.letters / 1500; this@AppModel.letters %= 1500; turnedTo(book, position, done, pages) }
            }
            override fun listened(book: Book, seconds: Int) = readFor(book, seconds, true)
            override fun ended(book: Book) { if (reading?.id != book.id) turnedTo(book, memory.position[book.id] ?: 0, 1f, 1); message = "That was ${book.title}." }
        }
    }

    // ---- an AI on the internet that reads scanned pages ----
    @androidx.annotation.VisibleForTesting var keys = Keys(getApplication())
    val maker get() = Maker.entries.firstOrNull { it.name == memory.settings.aiFrom } ?: Maker.Gemini
    /** The companies whose key is here. */
    var keyed by mutableStateOf(Maker.entries.filter { keys.has(it) }.toSet()); private set
    var aiModels by mutableStateOf<List<String>>(emptyList()); private set
    var aiBusy by mutableStateOf(false); private set
    /** How the last try went, and what to tell the reader about it. */
    var aiSaid by mutableStateOf<Pair<Boolean, String>?>(null); private set
    private val counts = getApplication<Application>().getSharedPreferences("counts", android.content.Context.MODE_PRIVATE); var aiPages by mutableIntStateOf(counts.getInt("ai", 0)); private set
    private var aiJob: Job? = null; private var complained = ""

    private fun setAi() { val s = memory.settings; val m = maker; if (!s.ai || s.aiModel.isEmpty() || m !in keyed) { Ai.now = null; return }
        Ai.told = { e -> if (e != null) Journal.trouble("AI: ${e.message}"); viewModelScope.launch { if (e == null) { complained = ""; aiPages++; counts.edit().putInt("ai", aiPages).apply() } else if (e.message != complained) { complained = e.message.orEmpty(); message = "${e.message} Reading on without the AI." } } }
        viewModelScope.launch { val k = withContext(Dispatchers.IO) { keys.get(m) }; Ai.rest = 0; Ai.now = k?.let { Ai(m, it, s.aiModel, s.aiBase) } } }
    init { setAi(); canReport = keys.has(Report.KEY); if (Journal.crash != null) message = "Bookworm stopped by itself last time. You can report it under Settings, About and help." }
    fun pickMaker(m: Maker) { if (m == maker) return; aiJob?.cancel(); aiBusy = false; aiSaid = null; aiModels = emptyList(); settings { it.copy(ai = false, aiFrom = m.name, aiModel = "") }; setAi() }
    fun pickAi(name: String) { aiSaid = null; settings { it.copy(aiModel = name) }; setAi() }
    fun useAi(on: Boolean) { if (on && memory.settings.aiModel.isEmpty()) { aiSaid = false to "Try it first, so that you know it works."; return }; settings { it.copy(ai = on) }; setAi() }
    fun dropKey() { aiJob?.cancel(); aiBusy = false; keys.drop(maker); keyed = keyed - maker; aiSaid = null; aiModels = emptyList(); settings { it.copy(ai = false, aiModel = "") }; setAi() }
    /** Saves the key, asks what it can use, and has it read a line. */
    fun tryAi(key: String?, base: String, name: String) {
        val m = maker; aiBusy = true; aiSaid = null; aiJob = viewModelScope.launch {
            try {
                val k = key ?: withContext(Dispatchers.IO) { keys.get(m) }; if (k == null) { dropKey(); aiSaid = false to "The key could not be opened any more. Paste it again."; return@launch }
                var model = name.ifEmpty { memory.settings.aiModel }; val other = m == Maker.Other
                val l = try { withContext(Dispatchers.IO) { Ai(m, k, "", base).models() } } catch (e: AiTrouble) { if (other && model.isNotEmpty()) emptyList() else throw e }; if (model.isEmpty() || !other && model !in l) model = l.firstOrNull().orEmpty()
                if (model.isEmpty()) { aiSaid = false to if (other) "Write the name of the model as well." else "This key has no model that can read pictures."; return@launch }
                val saw = withContext(Dispatchers.IO) { Ai(m, k, model, base).read(sampleLine(), "en") }
                if (!withContext(Dispatchers.IO) { keys.put(m, k) }) { aiSaid = false to "This device could not lock the key away, so it was not saved."; return@launch }
                keyed = keyed + m; aiModels = l; val ok = "lighthouse" in saw.lowercase(); settings { it.copy(aiModel = model, aiBase = if (other) base else "", ai = ok) }; setAi()
                aiSaid = ok to if (ok) "It works. Scanned pages are now read with $model." else "$model answered, but it could not read the picture. Choose another model."
            } catch (e: AiTrouble) { aiSaid = false to e.message.orEmpty() } finally { aiBusy = false }
        }
    }
    // ---- the voice on the reader's own computer ----
    var farBusy by mutableStateOf(false); private set
    var farSaid by mutableStateOf<Pair<Boolean, String>?>(null); private set
    var farVoices by mutableStateOf<List<String>>(emptyList()); private set
    var farKey by mutableStateOf(keys.has(FAR)); private set
    private var farJob: Job? = null; private var farTold = false; private var farSet: Job? = null
    private fun setFar() { val s = memory.settings; farSet?.cancel(); Far.rest = 0; farTold = false; if (s.farBase.isEmpty()) { Far.now = null; return }
        Far.told = { e -> if (e != null) Journal.trouble("Voice on a computer: ${e.message}"); viewModelScope.launch { if (e == null) farTold = false else if (!farTold) { farTold = true; message = "${e.message} Another voice reads on until it is back." } } }
        farSet = viewModelScope.launch { val k = withContext(Dispatchers.IO) { keys.get(FAR) }.orEmpty(); Far.now = Far(s.farBase, k, s.farModel, s.farVoice, s.farStyle) } }
    init { setFar() }
    /** Has the computer say a line. Only what has worked once is kept. */
    fun tryFar(base: String, name: String, voice: String, key: String?) {
        if (farBusy) return; farBusy = true; farSaid = null; farJob = viewModelScope.launch {
            try {
                val k = key ?: withContext(Dispatchers.IO) { keys.get(FAR) }.orEmpty(); val far = Far(base, k, name, voice, memory.settings.farStyle)
                val l = withContext(Dispatchers.IO) { far.voices() }; farVoices = l
                val began = System.nanoTime(); val s = withContext(Dispatchers.IO) { far.say("The harbour was quiet that evening, and the last of the light rested on the water.", Manner.of(Mood.Calm)) }; val took = (System.nanoTime() - began) / 1e9f / s.seconds
                if (key != null && !withContext(Dispatchers.IO) { keys.put(FAR, key) }) { farSaid = false to "This device could not lock the key away, so nothing was saved."; return@launch }
                farKey = keys.has(FAR); settings { it.copy(farBase = Far.tidy(base), farModel = name, farVoice = voice) }; setFar(); farSet?.join(); if (narrator.voice?.id == FAR) narrator.changed()
                farSaid = true to if (took > .9f) "It works, but your computer is slower than speech, so there will be waits." else "It works. Choose it as the voice for a language below."
            } catch (e: FarTrouble) { farSaid = false to e.message.orEmpty() } finally { farBusy = false }
        }
    }
    fun styleFar(on: Boolean) { settings { it.copy(farStyle = on) }; setFar() }
    fun dropFar() { farJob?.cancel(); farSaid = null; farVoices = emptyList(); keys.drop(FAR); farKey = false; val was = narrator.voice?.id == FAR; settings { s -> s.copy(farBase = "", farModel = "", farVoice = "", voices = s.voices.filterValues { it != FAR }) }; setFar(); if (was) narrator.changed() }

    private fun sampleLine(): ByteArray { val b = android.graphics.Bitmap.createBitmap(900, 200, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(-1); c.drawText("The lighthouse stood alone.", 50f, 120f, android.graphics.Paint(1).apply { color = 0xFF000000.toInt(); textSize = 58f; typeface = android.graphics.Typeface.SERIF }); val o = java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, o); b.recycle(); return o.toByteArray() }

    /** Reads aloud from the page that begins at [position] and ends before [until]; if the narrator stopped somewhere on it, from the very sentence. */
    fun listen(b: Book, position: Int, until: Int = position) { val was = memory.heard[b.id]; if (was != null && was in position until maxOf(until, position + 1)) goOn(b) else narrator.start(b, position) }
    /** Reads on from the sentence the narrator stopped at. */
    fun goOn(b: Book) { val was = memory.heard[b.id]; if (was == null) narrator.start(b, memory.position[b.id] ?: 0) else narrator.start(b, was, if (drawn(b)) memory.within[b.id] else null) }
    private fun drawn(b: Book) = b.format == Format.PDF || b.format == Format.CBZ
    /** What was missing has come. */
    fun carryOn() { narrator.need = null; narrator.book?.let { b -> narrator.again() ?: goOn(b) } }
    fun pickVoice(lang: String, id: String) { settings { it.copy(voices = it.voices + (lang to id)) }; if (narrator.lang == lang) { if (narrator.need is Need.AVoice) carryOn() else narrator.changed() } }
    fun pickMusic(b: Book?, pick: String) { if (b != null) change { it.copy(tunes = it.tunes + (b.id to pick)) } else { settings { it.copy(music = pick) } }; narrator.tunes() }
    /** Pages or chapters of [b] that the narrator leaves out, from now on. */
    fun leaveOut(b: Book, l: List<IntRange>) {
        val tidy = ArrayList<IntRange>(); for (r in l.filter { !it.isEmpty() }.sortedBy { it.first }) { val p = tidy.lastOrNull(); if (p != null && r.first <= p.last + 1) tidy[tidy.size - 1] = p.first..maxOf(p.last, r.last) else tidy += r }
        change { it.copy(skips = if (tidy.isEmpty()) it.skips - b.id else it.skips + (b.id to tidy)) }; if (narrator.book?.id == b.id && narrator.need == null) narrator.changed()
    }
    fun speaks(b: Book, lang: String) { change { it.copy(tongues = it.tongues + (b.id to lang)) }; if (narrator.book?.id == b.id) { if (narrator.need != null) carryOn() else narrator.changed() } }
    /** Keeps the right to open the reader's own music later. */
    fun ownMusic(b: Book?, uri: Uri) { try { getApplication<Application>().contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}; pickMusic(b, uri.toString()) }

    init { memory.open?.let { id -> if (memory.settings.resume) book(id)?.let { open(it) } else change { it.copy(open = null) } } }

    /** Books from before the app could sort them find their place the first time it starts. */
    fun sortNew() { viewModelScope.launch {
        for (b in books) if (b.format == Format.PDF && b.id !in memory.strips) { look(b); delay(60) }
        if (memory.settings.sort) sort(loose.filter { it.id !in memory.found }) } }

    // ---- comics that come as a PDF ----
    private val looks = kotlinx.coroutines.sync.Mutex()
    /** Finds out from its pages, once, whether a PDF is a comic. */
    private suspend fun look(b: Book) { if (b.format != Format.PDF) return; looks.lock(); try { if (b.id in memory.strips) return; val yes = withContext(Dispatchers.IO) { Comics.drawn(getApplication(), raw(b)) } ?: return; if (memory.imported.any { it.id == b.id } && b.id !in memory.strips) isComic(b, yes) } finally { looks.unlock() } }
    /** Treats a PDF as a comic from now on, or no longer. */
    fun isComic(b: Book, yes: Boolean) { if (b.format != Format.PDF || memory.strips[b.id] == yes) return; if (narrator.book?.id == b.id && b.comic != yes) narrator.stop(); change { it.copy(strips = it.strips + (b.id to yes)) }; if (reading?.id == b.id) reading = book(b.id); if (detail?.id == b.id) detail = book(b.id) }
    /** Shows a book that is being read aloud: a comic on its own pages, which fill the screen, any other on the narrator's. */
    /** Turns a page of the open book, forward or back; says whether it did. */
    var leaf: ((Boolean) -> Boolean)? = null
    fun show(b: Book) { if (!b.comic) { stage = true; return }; stage = false; if (reading?.id != b.id) openAt(b, memory.heard[b.id] ?: memory.position[b.id] ?: 0) }

    override fun onCleared() { narrator.stop(); saving?.cancel(); store.save(memory) }
}
