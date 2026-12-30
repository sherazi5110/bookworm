package app.bookworm.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import app.bookworm.data.Book
import kotlinx.coroutines.*

/** A kind of music, and the pieces it goes through. */
enum class Mood(val label: String, val note: String, val pieces: List<String>) {
    Calm("Calm", "Soft piano", listOf("calm", "sleep")), Rain("Rain", "A slow piano behind a wet window", listOf("rain")), Fire("Fireside", "Guitar and cello by the fire", listOf("fire")), Romance("Romance", "Piano and cello", listOf("romance", "calm")),
    Fantasy("Fantasy", "Harp, flute and strings", listOf("fantasy", "adventure")), Adventure("Adventure", "Strings and a horn on the move", listOf("adventure", "fantasy")), Mystery("Mystery", "Plucked bass and clarinet", listOf("mystery", "suspense")), Suspense("Suspense", "Low strings, a heartbeat", listOf("suspense", "mystery")),
    Horror("Horror", "Cold wind, a broken music box", listOf("horror", "suspense")), Space("Space", "Wide, slow sounds", listOf("space")), History("History", "Harpsichord, oboe and strings", listOf("history")), Eastern("Eastern", "Oud and flute", listOf("eastern")),
    Children("Children’s", "Light and playful", listOf("children")), Sleep("Sleep", "Slow waves, for the last pages of the day", listOf("sleep")),
    // these come only as downloads
    Jazz("Jazz", "A small band in a late café", emptyList()), Lofi("Lo-fi", "Soft beats from an old record", emptyList()), Epic("Epic", "A great orchestra, for battles and heroes", emptyList());

    companion object {
        private val SHELF = mapOf("Adventure" to Adventure, "Fantasy" to Fantasy, "Mystery" to Mystery, "Ideas" to Calm, "Poetry" to Calm, "History" to History, "Science" to Space, "Biography" to Fire, "Children’s" to Children, "Plays" to Suspense, "Art" to Calm, "Comics" to Adventure, "Eastern" to Eastern)
        private val WORDS = mapOf(
            Horror to "horror ghost ghosts ghostly vampire vampires corpse corpses coffin grave graves haunted scream screamed dracula demon demons monster monsters werewolf zombie blood terror ghastly hideous undead crypt witchcraft nightmare جن بھوت خوف قبر شیطان",
            Mystery to "mystery detective inspector murder murdered murderer clue clues suspect suspects alibi crime criminal sherlock holmes poirot police witness case investigation thief stolen sleuth قتل جاسوس مجرم سراغ",
            Suspense to "suspense thriller conspiracy assassin agent spy spies gun bomb hostage kidnapped escape chase fbi cia terrorist danger secret",
            Adventure to "adventure adventures treasure island ship ships captain pirate pirates voyage jungle expedition explorer sea sail sailor desert mountain crew journey cannon",
            Fantasy to "fantasy magic magical wizard wizards witch dragon dragons elf elves dwarf dwarves sword swords kingdom sorcerer spell spells prophecy quest throne enchanted hobbit fairy جادو پری دیو",
            Romance to "love loved lover lovers kiss kissed romance heart marry marriage married wedding darling bride passion beloved engagement محبت عشق دل",
            Space to "space planet planets galaxy spaceship starship alien aliens robot robots orbit mars stars universe laser android physics cosmos quantum atom atoms",
            History to "history war empire emperor century king queen army battle roman ancient revolution soldiers regiment treaty dynasty general سلطان بادشاہ جنگ تاریخ",
            Children to "bunny rabbit teddy puppy kitten mummy daddy nursery giggled squirrel hedgehog alice peter fairy tale tales bear",
            Fire to "memoir autobiography biography childhood letters diary", Calm to "poem poems poetry meditation mindfulness prayer essays philosophy soul", Eastern to "غزل شاعر دیوان نظم",
        ).mapValues { it.value.split(' ').toSet() }

        /** The mood of a book, from its shelf, its title and the words it uses most. */
        fun of(b: Book, sample: String): Mood {
            SHELF[b.genre]?.let { return it }
            fun words(s: String) = Regex("\\p{L}+").findAll(s.lowercase()).map { it.value }
            val title = words(b.title).toList(); val body = words(sample).toList(); val all = body.size.coerceAtLeast(400)
            val best = WORDS.mapValues { (_, w) -> title.count { it in w } * 14f + body.filter { it in w }.let { hits -> hits.groupingBy { it }.eachCount().values.sumOf { minOf(it, 6) } * 2500f / all } }.maxByOrNull { it.value }
            return if (best != null && best.value > 7f) best.key else if (b.rtl) Eastern else Calm
        }
        fun named(s: String) = entries.firstOrNull { it.name == s }
    }
}

/** Plays quietly behind the voice. Pieces run into each other, and everything fades in and out. */
class Music(private val context: Context, private val scope: CoroutineScope, private val more: (Mood) -> List<Pair<java.io.File, Float>> = { emptyList() }) {
    private var player: MediaPlayer? = null; private var list: List<String> = emptyList(); private var own: Uri? = null; private var at = 0; private var gain = 0f; private val even = HashMap<String, Float>(); private var going = false; private var job: Job? = null
    /** From 0 to 1, as the slider shows it. */
    var level = .35f; set(v) { field = v; if (going) apply(player, gain) }
    /** Lowered while something else on the device speaks. */
    var hushed = false; set(v) { field = v; apply(player, gain) }

    /** How much each player is turned down to be as loud as the rest. */
    private val tuned = java.util.WeakHashMap<MediaPlayer, Float>()

    private fun apply(p: MediaPlayer?, g: Float) { val v = level * level * .9f * g * (p?.let { tuned[it] } ?: 1f) * if (hushed) .3f else 1f; try { p?.setVolume(v, v) } catch (_: IllegalStateException) {} }

    fun play(mood: Mood?, file: Uri?) {
        val next = if (file != null) listOf(file.toString()) else mood?.let { m -> val l = more(m); l.forEach { (f, g) -> even[f.path] = g }; val a = l.map { it.first.path }; val b = m.pieces
            // what comes with the app is spread among what was downloaded
            if (a.isEmpty()) b else a.flatMapIndexed { i, x -> if (i == 0 && b.isNotEmpty()) listOf(x, b[0]) else listOf(x) } }.orEmpty()
        if (next.isEmpty()) { stop(); return }
        if (next != list) { val old = player; val g = gain; player = null; if (old != null) scope.launch { fade(old, g, 0f, 900); old.release() }; list = next; own = file; at = 0; gain = 0f }
        if (player == null) next()
        resume()
    }

    private fun next() {
        player = null; if (list.isEmpty()) return
        val p = MediaPlayer(); try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            val u = own; if (u != null) p.setDataSource(context, u) else { val name = list[at % list.size]; if (name.startsWith("/")) { p.setDataSource(name); tuned[p] = even[name] ?: 1f } else context.assets.openFd("music/$name.ogg").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) } }
            p.prepare(); player = p; at++; apply(p, gain)
        } catch (_: Exception) { p.release(); list = emptyList() }
    }

    private suspend fun fade(p: MediaPlayer, from: Float, to: Float, ms: Int) { val n = (ms / 40).coerceAtLeast(1); for (i in 1..n) { apply(p, from + (to - from) * i / n); delay(40) } }

    fun resume() {
        if (going || player == null) return; going = true; job?.cancel()
        job = scope.launch {
            try { player?.start() } catch (_: IllegalStateException) { return@launch }
            while (isActive) {
                if (gain < 1f) { gain = (gain + .03f).coerceAtMost(1f); apply(player, gain); delay(50); continue }
                val p = player ?: break; val left = try { p.duration - p.currentPosition } catch (_: IllegalStateException) { break }
                // the pieces fade by themselves at both ends, so the next one starts under the last notes of this one
                if (left < 2600) { next(); try { player?.start() } catch (_: IllegalStateException) {}; scope.launch { delay(left.toLong().coerceAtLeast(0) + 200); p.release() } }
                delay(400)
            }
        }
    }

    fun pause() { if (!going) return; going = false; job?.cancel(); val p = player ?: return; job = scope.launch { val g = gain; val n = 14; for (i in 1..n) { gain = g * (1 - i / n.toFloat()); apply(p, gain); delay(40) }; try { p.pause() } catch (_: IllegalStateException) {} } }
    fun stop() { going = false; job?.cancel(); job = null; val p = player; val g = gain; player = null; list = emptyList(); gain = 0f; if (p != null) scope.launch(NonCancellable) { fade(p, g, 0f, 500); p.release() } }
}
