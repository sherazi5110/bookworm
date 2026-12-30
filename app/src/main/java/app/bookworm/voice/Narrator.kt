package app.bookworm.voice

import kotlin.math.min
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RectF
import android.media.*
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.bookworm.data.Book
import app.bookworm.data.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.io.IOException

/** What is being said now: from place [from] to [to] in the book (or on [page], for drawn pages, with boxes), lasting [seconds]. */
data class Saying(val part: Int, val from: Int, val to: Int, val page: Int, val boxes: List<Pair<Int, RectF>>, val seconds: Float, val words: List<Spoken> = emptyList(), /** What is heard behind it, and what happens in it and when. */ val bed: String? = null, val hits: List<Pair<Float, Hit>> = emptyList())

/** What a place to start from means: about there; the sentence of a word that was tapped; or the first sentence that begins on a page. */
enum class Aim { Near, Word, Page }

/** What has to be fetched before a book can be read aloud. */
sealed interface Need { val lang: String; data class AVoice(override val lang: String) : Need; data class Letters(override val lang: String) : Need; /** The page is a comic. */ data class Comics(override val lang: String) : Need; /** The pages are pictures and nothing says what language they are in. */ data class Tongue(override val lang: String) : Need }

/** Where speech goes: a line of sound that can be paused, slowed and emptied. */
interface Outlet {
    fun open(rate: Int); fun write(b: ShortArray, from: Int, n: Int): Int
    /** How many samples have been heard since [open] or [empty]. */
    val heard: Long
    fun pause(); fun play(); fun empty(); fun close(); fun pace(speed: Float, tone: Float)
    /** From 0 to 1. */
    fun loud(v: Float) {}
}

private class Loudspeaker : Outlet {
    @Volatile private var t: AudioTrack? = null; private var rate = 0; private var speed = 1f; private var tone = 1f; private var loud = 1f
    override fun open(rate: Int) {
        if (t != null && this.rate == rate) return; close(); this.rate = rate
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        t = AudioTrack.Builder().setAudioAttributes(ATTRIBUTES).setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min * 2, rate * 2 * 2 / 5)).build()
        pace(speed, tone); t?.play()
    }
    /** 0 when the line was closed or replaced meanwhile, which happens when the reader stops or goes elsewhere: that is no trouble. */
    override fun write(b: ShortArray, from: Int, n: Int): Int { val x = t ?: return 0; return try { x.write(b, from, n).let { if (it < 0 && x !== t) 0 else it } } catch (_: IllegalStateException) { if (x !== t) 0 else -1 } }
    override val heard get() = (try { t?.playbackHeadPosition } catch (_: IllegalStateException) { null } ?: 0).toLong() and 0xFFFFFFFFL
    override fun pause() { try { t?.pause() } catch (_: IllegalStateException) {} }
    override fun play() { try { t?.play() } catch (_: IllegalStateException) {} }
    override fun empty() { val r = rate; close(); if (r > 0) open(r) }
    override fun close() { val x = t; t = null; rate = 0; x?.let { try { it.pause(); it.flush() } catch (_: IllegalStateException) {}; it.release() } }
    override fun pace(speed: Float, tone: Float) { this.speed = speed; this.tone = tone; try { t?.playbackParams = PlaybackParams().setSpeed(speed).setPitch(tone).setAudioFallbackMode(PlaybackParams.AUDIO_FALLBACK_MODE_DEFAULT) } catch (_: RuntimeException) {} }
    override fun loud(v: Float) { loud = v; try { t?.setVolume(v) } catch (_: IllegalStateException) {} }
}

val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

/** What the narrator tells the rest of the app. */
interface Listener { /** [within] is how far into its part of the book the sentence begins. */ fun heard(book: Book, position: Int, within: Int, done: Float, letters: Int); fun listened(book: Book, seconds: Int); fun ended(book: Book) }

/**
 * Reads a book aloud. Sentences are made a little ahead of the one being heard, so that there is never a gap between them;
 * the pauses between them are the narrator's own.
 */
class Narrator(private val context: Context, val voices: Voices, private val scope: CoroutineScope, private val settings: () -> Settings, private val engine: Engine = Engines(context, voices), private val outlet: Outlet = Loudspeaker(), private val open: (Context, Book) -> Tale = ::tale, desk: Desk? = null) {
    var book by mutableStateOf<Book?>(null); private set
    var playing by mutableStateOf(false); private set
    /** The first sentence is still being made. */
    var waiting by mutableStateOf(false); private set
    var now by mutableStateOf<Saying?>(null); private set
    var problem by mutableStateOf<String?>(null)
    private var looking by mutableStateOf<Int?>(null)
    /** What it is busy with before it speaks. */
    val waits: String get() = looking?.let { "Looking for the words on page ${it + 1}…" } ?: "Getting ready…"
    private val lacks = mutableStateOf<Need?>(null)
    /** What is missing before it can read. */
    var need: Need? get() = lacks.value; set(v) { if (v != null && v != lacks.value) app.bookworm.data.Journal.note("The narrator needs $v"); lacks.value = v }
    var lang by mutableStateOf("en"); private set
    /** Everyone who speaks in the comic that is being read; [met] goes up when someone joins or gets another voice. */
    val cast: Cast? get() = tale?.cast
    var met by mutableStateOf(0); private set
    /** Those of the voices here that can stand beside the narrator's. */
    fun company(): List<Voice> = voice?.let { v -> VOICES.filter { it.pack == v.pack && lang in it.langs && voices.has(it) } }.orEmpty()
    /** Gives someone in a comic another voice; null for the one Bookworm would choose. */
    fun give(who: Int, id: String?) { cast?.choose(who, id); met++; if (need == null) changed() }
    var voice by mutableStateOf<Voice?>(null); private set
    var mood by mutableStateOf(Mood.Calm); private set
    /** When to fall silent, in this clock's milliseconds; [CHAPTER] for the end of the chapter. */
    var sleep by mutableStateOf<Long?>(null)
    /** Which voice is saying its sample line. */
    var trying by mutableStateOf<String?>(null); private set
    var listener: Listener? = null
    /** Whether the language of the book is known. */
    private var sure = true
    var tongue: (Book) -> String? = { null }; var about: (Book) -> String = { "" }; /** Parts of a book the reader wants left out. */ var skips: (Book) -> List<IntRange> = { emptyList() }; var tune: (Book) -> String? = { null }
    /** Told when a comic turns out to be read from the other side. */
    var turned: (Book, Boolean) -> Unit = { _, _ -> }

    val desk: Desk = desk ?: Mixer(context, scope); private var stir: Job? = null
    val music = Music(context, scope) { m -> TRACKS[m].orEmpty().map { voices.at(it.part) to it.gain }.filter { it.first.isFile } }; private var tale: Tale? = null; private var job: Job? = null; private var at = 0 to 0; private val paused = MutableStateFlow(false)
    @OptIn(ExperimentalCoroutinesApi::class) private val work = Dispatchers.Default.limitedParallelism(1)

    // ---- kept at hand for a while, so that going on is quick ----
    private var rested: Tale? = null; private var idle: Job? = null; private val guesses = context.getSharedPreferences("tongues", Context.MODE_PRIVATE)
    /** When the reader asked to be read to, and how long each step took. */
    private var asked = 0L; private val steps = ArrayList<Pair<String, Long>>()
    private fun step(what: String) { if (asked > 0) steps += what to SystemClock.elapsedRealtime() - asked }
    /** After some minutes without a word, the voice and the book are let go. */
    private fun later() { idle?.cancel(); idle = scope.launch { delay(REST); if (book == null) { drop(); withContext(work) { engine.close() } } } }
    fun letGo() = drop()
    private fun drop() { rested?.let { t -> scope.launch(Dispatchers.IO + NonCancellable) { t.close() } }; rested = null }
    /** Has the voice for [b] ready, because the reader has it open and is likely to listen. */
    fun warm(b: Book) { if (playing || book != null) return; val v = (tongue(b) ?: guesses.getString(b.id, null))?.let(::best) ?: return; scope.launch(Dispatchers.IO) { try { engine.warm(v) } catch (e: CancellationException) { throw e } catch (e: Exception) { app.bookworm.data.Journal.trouble("Getting the voice ready", e) } }; later() }

    /** The chapters of the book, for books that have them. */
    val chapters: List<String> get() = tale?.names.orEmpty()
    /** Whether part [i] is passed over: because the reader said so, or because it is no part of the text itself. */
    private fun pass(t: Tale, i: Int): Boolean {
        val l = skips(t.book); if (l.any { i in it }) return (0 until t.parts).any { k -> l.none { k in it } }
        val s = settings(); return when (if (s.skim || s.skipBefore) t.sort(i) else Sort.Body) { Sort.Body -> false; Sort.Before -> s.skipBefore; else -> s.skim }
    }

    // ---- which voice ----
    fun best(l: String): Voice? { val chosen = settings().voices[l]; if (chosen == DEVICE) return DEVICE_VOICE; if (chosen == FAR && settings().farBase.isNotEmpty()) return FAR_VOICE; val fit = VOICES.filter { l in it.langs && voices.has(it) }; return fit.firstOrNull { it.id == chosen } ?: fit.firstOrNull() }

    // ---- starting and stopping ----
    /** Starts at [position]; with [within], at the sentence around that letter of the part. */
    /** A word or a page the reader has asked for is read even if such pages are left out. */
    fun start(b: Book, position: Int, within: Int? = null, aim: Aim = Aim.Near) {
        asked = SystemClock.elapsedRealtime(); steps.clear(); idle?.cancel(); val sure = aim != Aim.Near; chosen = null; if (sure) chosen = position
        wanted = Triple(b, position, within); hush(); rested?.let { if (it.book.id == b.id && (it is ComicTale) == b.comic && it.book.filePath == b.filePath) { shut(); tale = it; book = b; rested = null } else drop() }; val again = tale?.takeIf { book?.id == b.id && (it is ComicTale) == b.comic }; if (again == null) { shut(); book = b }; (again as? ComicTale)?.right = b.rtl; problem = null; need = null; waiting = true; playing = true; paused.value = false; ask(); ListenService.start(context)
        job = scope.launch {
            try {
                // the voice is loaded while the book is opened
                val before = tongue(b) ?: guesses.getString(b.id, null); if (again == null) before?.let(::best)?.let { v -> launch(Dispatchers.IO) { try { engine.warm(v) } catch (e: CancellationException) { throw e } catch (_: Exception) {}; step("voice") } }
                val t = again ?: withContext(Dispatchers.IO) { open(context, b) }.also { tale = it; if (it is ComicTale) { it.first = position; it.looks = { p -> looking = p }; it.turned = { r -> scope.launch { turned(b, r) } } } }; step("open")
                if (again == null && before != null && guesses.contains(b.id + "~mood") && (t is ComicTale || t is TextTale || tongue(b) != null)) { lang = before; known = true; mood = Mood.named(guesses.getString(b.id + "~mood", "").orEmpty()) ?: Mood.of(b, "") } else if (again == null) { val s = withContext(work) { t.sample() }; val l = tongue(b) ?: if (t.pictures) Speech.guess("${b.title} ${b.author} ${b.filePath?.substringAfterLast('/').orEmpty()} ${about(b)}") else Speech.language(s.ifBlank { b.title }); known = l != null; lang = l ?: if (b.rtl) "ur" else "en"; mood = Mood.of(b, s); if (l != null) guesses.edit().putString(b.id, l).putString(b.id + "~mood", mood.name).apply() } else tongue(b)?.let { lang = it; known = true }
                if (t is ComicTale && COMIC.id !in voices.here) throw ComicTale.NoEye(lang); if (!known) { need = Need.Tongue(lang); rest(); return@launch }
                step("language"); t.lang = lang; val v = best(lang); voice = v; if (v == null) { need = Need.AVoice(lang); rest(); return@launch }; company = company(); app.bookworm.data.Journal.note("Narrator reads «${b.title}» (${b.format}) from $position, voice ${v.id}, language $lang, sounds ${if (settings().scenes) "on" else "off"}, music ${settings().music}")
                val (part, from) = withContext(work) { t.find(position) }; at = part to (within?.let { if (sure) withContext(work) { t.bare = settings().bare; t.near(part, it) } else it } ?: from); if (sure) chosen = part; inside = within != null || aim == Aim.Word; fresh = aim == Aim.Page; tunes(); tell(t, v)
            } catch (e: CancellationException) { throw e } catch (e: ComicTale.NoEye) { need = Need.Comics(e.lang); rest() } catch (e: Print.NoLetters) { need = Need.Letters(e.lang); rest() } catch (e: Throwable) { if (!isActive) throw CancellationException(); fail(e) }
        }
    }

    private var wanted: Triple<Book, Int, Int?>? = null
    /** The last start once more, now that what it lacked is there. */
    fun again() = wanted?.takeIf { it.first.id == book?.id }?.let { (b, p, w) -> start(b, p, w) }

    private fun fail(e: Throwable) { android.util.Log.w("Bookworm", "The narrator stopped", e); app.bookworm.data.Journal.trouble("The narrator stopped at $at, voice ${voice?.id}, language $lang", e); problem = (e as? IOException)?.message?.takeIf { it.endsWith(".") } ?: if (e is OutOfMemoryError) "This voice needs more memory than is free. Try another one." else "The narrator stopped. Try again, or choose another voice."; rest() }
    private fun rest() { playing = false; waiting = false; now = null; quiet(); music.pause(); ListenService.update() }

    fun toggle() = if (playing) pause() else resume()
    fun pause() { if (!playing) return; app.bookworm.data.Journal.note("Narrator pauses at $at"); playing = false; paused.value = true; outlet.pause(); desk.pause(); music.pause(); ListenService.update() }
    fun resume() {
        val b = book ?: return; if (playing) return; if (job?.isActive != true) { tale?.let { start(b, it.place(at.first, at.second)) } ?: start(b, 0); return }
        if (sleep.let { it != null && it != CHAPTER && it <= SystemClock.elapsedRealtime() }) sleep = null
        playing = true; ask(); outlet.play(); desk.resume(); paused.value = false; tunes(); ListenService.start(context)
    }
    private fun hush() { job?.cancel(); job = null; outlet.close(); now = null; stir?.cancel(); desk.resume(); trial?.cancel(); trying = null }
    private fun quiet() { stir?.cancel(); desk.stop() }
    private fun shut() { tale?.let { t -> scope.launch(Dispatchers.IO + NonCancellable) { t.close() } }; tale = null }
    /** With [wholly], nothing of the book is kept at hand: its file may be about to go. */
    fun stop(wholly: Boolean = false) { if (playing) app.bookworm.data.Journal.note("Narrator stops at $at"); hush(); drop(); if (wholly) shut() else { rested = tale; tale = null }; playing = false; waiting = false; book = null; sleep = null; need = null; quiet(); music.stop(); unask(); ListenService.stop(context); later() }

    /** Goes back or on by a sentence. */
    fun skip(by: Int) { val l = lines; val b = book ?: return; val i = index + by; val t = tale ?: return
        if (i in l.indices) at = at.first to l[i].from else if (i < 0) at = (at.first - 1).coerceAtLeast(0).let { it to if (at.first == 0) 0 else Int.MAX_VALUE / 2 } else at = (at.first + 1).coerceAtMost(t.parts - 1) to 0
        restart(b) }
    /** After another voice or language was chosen, the sentence starts again in the new one. */
    fun changed() { val b = book ?: return; if (job?.isActive == true || playing) restart(b) else { tongue(b)?.let { lang = it }; voice = best(lang) } }
    private fun restart(b: Book) { asked = 0; val p = at; val t = tale ?: return; hush(); playing = true; paused.value = false; waiting = true; ask(); ListenService.start(context)
        job = scope.launch { try { tongue(b)?.let { lang = it }; t.lang = lang; val v = best(lang); voice = v; if (v == null) { wanted = Triple(b, t.place(p.first, p.second), if (t is TextTale) null else p.second); need = Need.AVoice(lang); rest() } else { company = company(); at = p; inside = true; fresh = false; tunes(); tell(t, v) } } catch (e: CancellationException) { throw e } catch (e: ComicTale.NoEye) { need = Need.Comics(e.lang); rest() } catch (e: Print.NoLetters) { wanted = Triple(b, t.place(p.first, p.second), if (t is TextTale) null else p.second); need = Need.Letters(e.lang); rest() } catch (e: Throwable) { if (!isActive) throw CancellationException(); fail(e) } } }

    fun tunes() {
        val b = book ?: return; val s = settings(); music.level = s.level; val pick = tune(b) ?: s.music
        if (!playing) return; when { pick == NONE -> music.stop(); pick.startsWith("content:") || pick.startsWith("file:") -> music.play(null, android.net.Uri.parse(pick)); else -> music.play(Mood.named(pick) ?: mood, null) }
    }
    fun paced() { outlet.pace(settings().pace, voice?.tone ?: 1f); outlet.loud(settings().loud.let { it * it }) }

    // ---- how far it is ----
    @Volatile private var mark = 0L; @Volatile private var hz = 0
    /** How fast it reads, as chosen. */
    val rate: Float get() = settings().pace
    /** Seconds of the sentence that have been heard. */
    val spot: Float get() = if (hz <= 0) 0f else try { ((outlet.heard - mark) / hz.toFloat()).coerceAtLeast(0f) } catch (_: IllegalStateException) { 0f }

    // ---- the telling ----
    private class Line(val part: Int, val i: Int, val phrase: Phrase, val sound: Sound?, val rest: Float, val saying: Saying?, val lines: List<Phrase>)
    private var lines: List<Phrase> = emptyList(); private var index = 0; private var inside = false; private var fresh = false; private var chosen: Int? = null; private var known = true; @Volatile private var company: List<Voice> = emptyList()
    /** Words in the voice of whoever says them. */
    private suspend fun speak(t: Tale, part: Int, p: Phrase, v: Voice): Sound {
        val c = t.cast ?: return engine.say(p.say, lang, v); val who = t.role(part, p.from); val (w, up) = c.voice(who, v, company); val k = up * w.tone / v.tone
        return Cast.tint(engine.say(p.say, lang, if (w === v && up == 1f) v else w.slow(1 / k)), k)
    }

    private suspend fun tell(t: Tale, v: Voice) = coroutineScope {
        val queue = Channel<Line>(Channel.UNLIMITED); val ahead = MutableStateFlow(0f); val first = at
        launch(work) {
            var part = first.first; var from = first.second; var broken = 0; val director = Director(); val scenes = Director.knows(lang); var rate = 22050
            while (part < t.parts) {
                val opening = part == first.first; if (t is ComicTale) t.patience = { ((ahead.value - 5) * 1000).toLong().coerceIn(if (opening) 3500L else 1500L, 40_000L) }; t.bare = settings().bare; if (part != chosen && part < t.parts - 1 && pass(t, part)) { part++; from = 0; inside = false; continue }
                val told = t.text(part); if (opening) step("page"); if (t is ComicTale && told.text.isBlank()) { silent(t, part, rate)?.let { l -> l.saying!!.hits.takeIf { settings().scenes }?.let { ready(it) }; ahead.first { it < AHEAD }; queue.send(l); ahead.value += l.sound!!.seconds }; part++; from = 0; continue }; var all = Speech.cut(told.text, lang, told.title, settings().recite, told.skip); if (all.isNotEmpty() || part == t.parts - 1) {
                    // a page the reader begins with is read from its very top, even if a sentence of the page before ends there
                    val top = if (opening && from <= 0 && !inside) 0 else told.skip; var i = all.indexOfFirst { it.from >= from - 1 && it.from >= top }.let { if (it >= 0) it else if (from > 0 && all.isNotEmpty() && !(fresh && part < t.parts - 1)) all.size - 1 else all.size }
                    // stopped inside a sentence: that sentence again, unless the reader has only just come to this page
                    if (!fresh && from > 0 && i > 0 && first.first == part && all[i - 1].let { it.to > from && (inside || from - it.from < 60) && it.from >= told.skip }) i--; inside = false; fresh = false
                    if (opening && asked > 0) all = Speech.brief(all, i, told.text, lang)
                    // the scene was set before this place: what was said of rain a few sentences ago still holds
                    fun scene(k: Int) = director.hear(told.text.substring(all[k].from, all[k].to), k == 0 || told.text.substring(all[k - 1].to, all[k].from).contains('\n'))
                    if (scenes) { if (t is TextTale) director.fresh(); if (t !is ComicTale) for (k in (i - Director.LASTS).coerceAtLeast(0) until i) scene(k) }
                    while (i < all.size) {
                        ahead.first { it < AHEAD }; ensureActive(); val p = all[i]; val scene = if (scenes && (t !is ComicTale || t.told(part, p.from))) scene(i) else null; val around = (t as? ComicTale)?.stage(part, p.from, p.to)
                        if (p.say.isEmpty()) { if (p.rest > 0) queue.send(Line(part, i, p, null, p.rest, null, all)); i++; continue }
                        val how = if (v.id == FAR) v.like(Manner.of(mood, told.text.substring(p.from, p.to), lang, p.verse != null)) else v
                        val s = try { (if (p.verse == null) speak(t, part, p, how) else Recital.settle(engine.say(p.say, lang, how.slow(p.verse.pace)), p.verse)).also { broken = 0 } } catch (e: CancellationException) { throw e } catch (e: Exception) { app.bookworm.data.Journal.trouble("A sentence could not be said, voice ${how.id}", e); if (++broken > 3 || e is FarTrouble) throw e; null }  // one sentence it cannot say must not end the book
                        if (s != null) { val end = i == all.size - 1; val whole = t is TextTale; val x = told.text.substring(p.from, p.to); val words = Cues.time(x, s, lang)
                            val hits = scene?.hits.orEmpty().mapNotNull { h -> words.getOrNull(Cues.split(x.substring(0, h.at), lang).size)?.let { it.from to h } } + around?.after.orEmpty().take(3).mapIndexed { k, n -> s.seconds + .1f + .5f * k to Hit(0, n) }; val bed = around?.bed ?: scene?.bed; val heard = settings().scenes; if (heard) ready(hits); rate = s.rate
                            val place = if (whole) t.place(part, p.from) else p.from; val until = if (whole) t.place(part, p.to) else p.to; val boxes = t.boxes(part, p.from, p.to)
                            // what is heard before anybody speaks, and the time that a noise takes afterwards
                            around?.before.orEmpty().take(3).takeIf { heard && it.isNotEmpty() }?.let { l -> val h = l.mapIndexed { k, n -> .1f + .5f * k to Hit(0, n) }; ready(h); val z = Sound(ShortArray((s.rate * (.35f + .5f * l.size)).toInt()), s.rate); queue.send(Line(part, i, p, z, 0f, Saying(part, place, until, part, boxes, z.seconds, bed = bed, hits = h), all)); ahead.value += z.seconds }
                            val more = if (heard && around != null && around.after.isNotEmpty()) .35f + .5f * min(3, around.after.size) else 0f
                            queue.send(Line(part, i, p, s, p.rest * settings().rest + (if (end && whole) 1.2f else 0f) + more, Saying(part, place, until, if (whole) -1 else part, boxes, s.seconds, words, bed, hits), all)); ahead.value += s.seconds }
                        i++
                    }
                }
                part++; from = 0
            }
            queue.close()
        }
        withContext(Dispatchers.IO) {
            var rate = 0; var written = 0L; val marks = ArrayDeque<Pair<Long, Line>>(); var counted = SystemClock.elapsedRealtime(); var time = 0L; var part = first.first
            suspend fun tick() {
                while (marks.isNotEmpty() && outlet.heard >= marks.first().first) { val (start, l) = marks.removeFirst(); mark = start; hz = rate; withContext(Dispatchers.Main.immediate) { say(t, l) } }
                val n = SystemClock.elapsedRealtime(); if (n - counted < 1000) time += n - counted; counted = n; if (time >= 10_000) { time -= 10_000; withContext(Dispatchers.Main.immediate) { book?.let { listener?.listened(it, 10) } } }
                val z = sleep; if (z != null && z != CHAPTER) { val left = z - n; if (left <= 0) withContext(Dispatchers.Main.immediate) { sleep = null; pause() } }
                if (paused.value) { paused.first { !it }; counted = SystemClock.elapsedRealtime() }
            }
            var broke = 0
            suspend fun put(b: ShortArray) { var o = 0; val step = rate / 20; while (o < b.size) { tick(); ensureActive(); val n = outlet.write(b, o, minOf(step, b.size - o)); if (n == 0) delay(10)
                if (n < 0) { // Android took the line away, as it does when headphones come or go: a new one, from here on
                    if (++broke > 3) throw IOException("The sound stopped. Try again."); app.bookworm.data.Journal.trouble("The line of sound broke ($n) and was opened again"); val w = written
                    withContext(Dispatchers.Main.immediate) { outlet.close(); outlet.open(rate); paced() }; for (i in marks.indices) marks[i] = (marks[i].first - w) to marks[i].second; mark -= w; written = 0; delay(100L * broke); continue }
                if (n > 0 && written > rate * 10L) broke = 0; o += n; written += n } }
            /** The next sentence. While it is not ready the reader is told so, and how long the silence was is noted. */
            suspend fun next(): Line? {
                var dry = 0L; val late = { if (dry > 0) SystemClock.elapsedRealtime() - dry else 0L }
                while (true) { val r = queue.tryReceive(); if (r.isClosed) { r.exceptionOrNull()?.let { throw it }; return null }
                    r.getOrNull()?.let { l -> late().takeIf { it > 700 && rate > 0 }?.let { ms -> app.bookworm.data.Journal.note("Silence of ${"%.1f".format(java.util.Locale.ROOT, ms / 1000f)} s before (${l.part}, ${l.phrase.from})"); app.bookworm.data.Learn.speed("narrator.gap", ms, "book" to kindOf(t), "voice" to v.pack, "newPage" to (l.i == 0), "ai" to (Ai.now != null)) }; return l }
                    if (rate > 0 && outlet.heard >= written - rate / 20) { if (dry == 0L) dry = SystemClock.elapsedRealtime() else if (late() > 900 && !waiting) withContext(Dispatchers.Main.immediate) { waiting = true } }
                    tick(); if (paused.value) dry = 0; delay(25) } }
            while (true) { val l = next() ?: break
                if (l.part != part) { part = l.part; if (sleep == CHAPTER && t is TextTale) { while (outlet.heard < written) { tick(); delay(30) }; withContext(Dispatchers.Main.immediate) { sleep = null; at = l.part to 0; pause() }; tick() } }
                val s = l.sound
                if (s != null) { if (s.rate != rate) { while (rate != 0 && outlet.heard < written - rate / 20) { tick(); delay(20) }; rate = s.rate; written = 0; withContext(Dispatchers.Main.immediate) { outlet.close(); outlet.open(rate); paced() } }; marks += written to l; put(s.data); ahead.value -= s.seconds }
                if (rate > 0 && l.rest > 0) put(ShortArray((rate * l.rest).toInt()))
            }
            while (rate > 0 && outlet.heard < written - rate / 10 && !paused.value) { tick(); delay(40) }
        }
        val b = book; at = 0 to 0; rest(); if (b != null) listener?.ended(b); sleep = null; Unit
    }

    private suspend fun ready(l: List<Pair<Float, Hit>>) { if (l.isNotEmpty()) withContext(Dispatchers.Main) { l.forEach { desk.ready(it.second.sound) } } }
    /** A page of a comic on which nobody speaks: it is shown for a moment, with what can be heard on it. */
    private fun silent(t: ComicTale, part: Int, rate: Int): Line? { val s = t.stage(part, 0, 0); val l = s.after.take(4).mapIndexed { k, n -> .5f + .7f * k to Hit(0, n) }; val z = Sound(ShortArray((rate * (2.4f + .4f * l.size)).toInt()), rate); return Line(part, 0, Phrase(0, 0, "", 0f), z, 0f, Saying(part, 0, 0, part, emptyList(), z.seconds, bed = s.bed, hits = l), emptyList()) }

    private fun kindOf(t: Tale) = when (t) { is ComicTale -> "comic"; is PageTale -> "pages"; else -> "text" }
    /** The first words are being heard: how long that took, step by step. */
    private fun begun(t: Tale) { if (asked == 0L) return; val ms = SystemClock.elapsedRealtime() - asked; asked = 0; val l = steps.toList(); app.bookworm.data.Journal.note("First words after ${"%.1f".format(java.util.Locale.ROOT, ms / 1000f)} s" + l.joinToString("") { (n, x) -> ", $n ${"%.1f".format(java.util.Locale.ROOT, x / 1000f)}" })
        app.bookworm.data.Learn.speed("narrator.start", ms, "book" to kindOf(t), "voice" to voice?.pack, "lang" to lang, "ai" to (Ai.now != null), *l.map { (n, x) -> n to x }.toTypedArray()) }
    private fun say(t: Tale, l: Line) { begun(t); looking = null; if (t.cast != null) met++; waiting = false; lines = l.lines; index = l.i; at = l.part to l.phrase.from; now = l.saying; act(l.saying); book?.let { listener?.heard(it, t.place(l.part, l.phrase.from), l.phrase.from, t.done(l.part, l.phrase.to), l.phrase.to - l.phrase.from) } }

    // ---- the scene around it ----
    private fun act(s: Saying?) {
        val on = settings(); stir?.cancel(); if (!on.scenes) { desk.bed(null); return }; desk.level = on.stir; val wanted = { n: String -> Sounds.kind(n) !in on.mute }; desk.bed(s?.bed?.takeIf(wanted)); val l = s?.hits.orEmpty().filter { wanted(it.second.sound) }; if (l.isEmpty()) return
        stir = scope.launch { for ((at, h) in l) { while (spot < at) delay(25); desk.hit(h.sound, h.gain) } }
    }
    /** After the sounds were turned on, off, up or down. */
    fun staged() { val s = settings(); desk.level = s.stir; if (!s.scenes) desk.stop() else if (playing) act(now?.copy(hits = emptyList())) }
    /** Lets the reader hear what the sounds are like. */
    fun tryScene() { val s = settings(); desk.level = s.stir; if (!s.scenes || playing) return; taste?.cancel(); desk.ready("thunder"); desk.bed("rain-window"); taste = scope.launch { delay(3500); desk.hit("thunder", 1f); delay(7000); desk.bed(null); delay(2600); if (!playing) desk.stop() } }

    /** One sound by itself, from the list in the settings. */
    fun hear(sound: String) {
        val s = settings(); if (!s.scenes || playing) return; taste?.cancel(); desk.stop(); desk.level = s.stir
        taste = scope.launch { if (Sounds.long(sound)) { desk.bed(sound); delay(8000); desk.bed(null); delay(2600) } else { desk.ready(sound); delay(500); desk.hit(sound, 1f); delay(12000) }; if (!playing) desk.stop() }
    }

    // ---- a sample of a voice, or of some music ----
    private var trial: Job? = null; private var taste: Job? = null
    /** A few seconds of a kind of music, when no book is being read. */
    fun tryTune(m: Mood) { if (playing) return; taste?.cancel(); tasting = m; music.level = settings().level.coerceAtLeast(.3f); music.play(m, null); taste = scope.launch { delay(20_000); tasting = null; if (!playing) music.stop() } }
    /** The kind of music that is being tried. */
    var tasting by mutableStateOf<Mood?>(null); private set
    fun hushTune() { taste?.cancel(); tasting = null; if (!playing) music.stop() }
    fun tryOut(v: Voice, l: String) {
        val same = trying == v.id; trial?.cancel(); trying = null; if (same) { outlet.close(); return }; if (playing) pause(); job?.cancel(); outlet.close(); trying = v.id
        trial = scope.launch { try { val s = withContext(work) { engine.say(Speech.say(SAMPLES[l] ?: SAMPLES.getValue("en"), l), l, v) }; ask(); withContext(Dispatchers.IO) { outlet.open(s.rate); outlet.pace(settings().pace, v.tone); outlet.loud(settings().loud.let { it * it }); var o = 0; while (o < s.data.size) { ensureActive(); val n = outlet.write(s.data, o, minOf(s.rate / 20, s.data.size - o)); if (n <= 0) break; o += n }; while (isActive && outlet.heard < s.data.size - s.rate / 20) delay(40) } } catch (e: CancellationException) { throw e } catch (e: Throwable) { app.bookworm.data.Journal.trouble("Trying a voice", e); problem = (e as? IOException)?.message?.takeIf { it.endsWith(".") } ?: "This voice could not speak." } finally { if (trying == v.id) { trying = null; outlet.close(); if (!playing) unask() } } }
    }

    // ---- living with the other sounds on the device ----
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager; private var again = false
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(ATTRIBUTES).setWillPauseWhenDucked(true).setOnAudioFocusChangeListener { c -> when (c) { AudioManager.AUDIOFOCUS_GAIN -> if (again) { again = false; resume() }; AudioManager.AUDIOFOCUS_LOSS -> { again = false; pause() }; else -> if (playing) { pause(); again = true } } }.build()
    private val unplugged = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { again = false; pause() } }; private var listening = false
    private fun ask() { again = false; audio.requestAudioFocus(focus); if (!listening) { listening = true; context.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)) } }
    private fun unask() { again = false; audio.abandonAudioFocusRequest(focus); if (listening) { listening = false; context.unregisterReceiver(unplugged) } }

    init { current = this }

    companion object {
        const val CHAPTER = -1L; const val NONE = "none"; const val AUTO = "auto"; private const val AHEAD = 40f; private const val REST = 4 * 60_000L
        /** For the notification, which outlives screens. */
        @Volatile var current: Narrator? = null; private set

        val SAMPLES = mapOf(
            "en" to "The house stood at the edge of the wood, and nobody had lived there for a hundred years. But every evening, a single window would glow.", "fr" to "Il était une fois, dans une ville lointaine, un vieil homme qui aimait les livres plus que tout au monde.", "es" to "Había una vez, en una ciudad lejana, un anciano que amaba los libros más que nada en el mundo.",
            "it" to "C’era una volta, in una città lontana, un vecchio che amava i libri più di ogni altra cosa al mondo.", "de" to "Es war einmal, in einer fernen Stadt, ein alter Mann, der Bücher mehr liebte als alles auf der Welt.", "pt" to "Era uma vez, numa cidade distante, um velho que amava os livros mais do que tudo no mundo.", "el" to "Μια φορά κι έναν καιρό, σε μια μακρινή πόλη, ζούσε ένας γέρος που αγαπούσε τα βιβλία περισσότερο από όλα.",
            "ur" to "ایک دفعہ کا ذکر ہے کہ ایک دور دراز شہر میں ایک بوڑھا آدمی رہتا تھا۔ اسے کتابوں سے بہت محبت تھی۔", "hi" to "एक समय की बात है, एक दूर के शहर में एक बूढ़ा आदमी रहता था, जिसे किताबों से बहुत प्यार था।", "fa" to "یکی بود، یکی نبود. در شهری دور، پیرمردی زندگی می‌کرد که کتاب‌ها را بسیار دوست داشت.", "ar" to "كان يا ما كان، في مدينة بعيدة، رجل عجوز يحب الكتب أكثر من أي شيء في العالم.",
            "zh" to "从前，在一座遥远的城市里，住着一位老人，他非常喜欢看书。", "ja" to "むかしむかし、遠い町に、本が大好きなおじいさんが住んでいました。", "ko" to "옛날 옛적, 먼 도시에 책을 무척 사랑하는 노인이 살고 있었습니다.", "tr" to "Bir varmış bir yokmuş, uzak bir şehirde kitapları her şeyden çok seven yaşlı bir adam yaşarmış.", "ru" to "Давным-давно, в далёком городе жил старик, который любил книги больше всего на свете.",
            "nl" to "Er was eens, in een verre stad, een oude man die meer van boeken hield dan van wat ook ter wereld.", "pl" to "Dawno, dawno temu, w dalekim mieście, żył stary człowiek, który kochał książki ponad wszystko.", "sv" to "Det var en gång, i en avlägsen stad, en gammal man som älskade böcker mer än allt annat.", "da" to "Der var engang, i en fjern by, en gammel mand, som elskede bøger mere end alt andet.", "fi" to "Olipa kerran, kaukaisessa kaupungissa, vanha mies, joka rakasti kirjoja enemmän kuin mitään muuta.",
            "cs" to "Byl jednou jeden starý muž, který žil v dalekém městě a miloval knihy nade všechno.", "hu" to "Egyszer volt, hol nem volt, egy távoli városban élt egy öregember, aki mindennél jobban szerette a könyveket.", "ro" to "A fost odată, într-un oraș îndepărtat, un bătrân care iubea cărțile mai mult decât orice.", "uk" to "Давним-давно, у далекому місті жив старий чоловік, який любив книги понад усе.", "bg" to "Имало едно време, в далечен град, един старец, който обичал книгите повече от всичко.",
            "id" to "Pada suatu masa, di sebuah kota yang jauh, hiduplah seorang lelaki tua yang sangat mencintai buku.", "vi" to "Ngày xửa ngày xưa, ở một thành phố xa xôi, có một ông lão yêu sách hơn mọi thứ trên đời.",
        )
    }
}
