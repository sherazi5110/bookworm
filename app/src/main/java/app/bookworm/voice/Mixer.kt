package app.bookworm.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import kotlinx.coroutines.*

/** Where the sounds of a scene go; apart from [Mixer], so that it can be tried without a loudspeaker. */
interface Desk {
    /** What goes on behind the voice from now on; null for nothing. */
    fun bed(name: String?)
    /** Has a sound ready, so that it comes at once when it is wanted. */
    fun ready(name: String)
    fun hit(name: String, gain: Float)
    fun pause(); fun resume(); fun stop()
    /** From 0 to 1, as the slider shows it. */
    var level: Float
}

/** The rain on the roof and the knock at the door: long sounds run into themselves without a seam and change softly, short ones come on time. */
class Mixer(private val context: Context, private val scope: CoroutineScope) : Desk {
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    /** One background: two players take turns, each coming up while the other goes down. */
    private inner class Bed(val name: String) {
        private var a: MediaPlayer? = null; private var b: MediaPlayer? = null; private var job: Job? = null; private var up = 0f; private var goal = 1f
        private fun load(): MediaPlayer? { val p = MediaPlayer(); return try { p.setAudioAttributes(attributes); context.assets.openFd("scenes/$name.ogg").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }; p.prepare(); p.setVolume(0f, 0f); p } catch (_: Exception) { p.release(); null } }
        private fun loud(p: MediaPlayer?, v: Float) { val g = v * up * level * level * BED; try { p?.setVolume(g, g) } catch (_: IllegalStateException) {} }
        fun start() {
            goal = 1f; if (job?.isActive == true) return
            job = scope.launch {
                if (a == null) a = withContext(Dispatchers.IO) { load() } ?: return@launch; try { a?.start(); b?.start() } catch (_: IllegalStateException) {}
                while (isActive) {
                    up = if (up < goal) (up + STEP / 2600f).coerceAtMost(goal) else (up - STEP / 2200f).coerceAtLeast(goal); if (up <= 0f && goal <= 0f) break
                    val p = a ?: break; val left = try { p.duration - p.currentPosition } catch (_: IllegalStateException) { break }
                    if (left < SEAM && b == null) b = withContext(Dispatchers.IO) { load() }?.also { try { it.start() } catch (_: IllegalStateException) {} }
                    val n = b; if (n != null) { val x = ((n.currentPosition) / (SEAM - 300f)).coerceIn(0f, 1f); loud(p, kotlin.math.cos(x * 1.5708f)); loud(n, kotlin.math.sin(x * 1.5708f)); if (x >= 1f || !p.isPlaying) { p.release(); a = n; b = null } } else loud(p, 1f)
                    delay(STEP.toLong())
                }
                free()
            }
        }
        fun leave() { goal = 0f }
        fun rest() { job?.cancel(); job = null; for (p in listOf(a, b)) try { p?.pause() } catch (_: IllegalStateException) {}; up = 0f }
        fun free() { job?.cancel(); job = null; a?.release(); b?.release(); a = null; b = null; beds.remove(this) }
    }

    private val beds = ArrayList<Bed>(); private var going = true
    override var level = .5f
    override fun bed(name: String?) {
        for (b in beds) if (b.name != name) b.leave(); if (name == null) return
        val b = beds.firstOrNull { it.name == name } ?: Bed(name).also { beds += it }; if (going) b.start()
    }

    // ---- short sounds ----
    private var pool: SoundPool? = null; private val known = HashMap<String, Int>(); private val loaded = HashSet<Int>()
    override fun ready(name: String) {
        if (name in known) return; val p = pool ?: SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes).build().also { pool = it; it.setOnLoadCompleteListener { _, id, ok -> if (ok == 0) loaded += id } }
        try { known[name] = context.assets.openFd("scenes/$name.ogg").use { p.load(it, 1) } } catch (_: java.io.IOException) {}
    }
    override fun hit(name: String, gain: Float) { ready(name); val id = known[name] ?: return; if (id !in loaded) return; val v = (level * level * HIT * gain).coerceAtMost(1f); pool?.play(id, v, v, 1, 0, 1f) }

    override fun pause() { going = false; pool?.autoPause(); beds.toList().forEach { it.rest() } }
    override fun resume() { if (going) return; going = true; pool?.autoResume(); beds.toList().forEach { it.start() } }
    override fun stop() { going = true; beds.toList().forEach { it.free() }; pool?.release(); pool = null; known.clear(); loaded.clear() }

    companion object { private const val STEP = 50; private const val SEAM = 3000; /** The loudest a background and a short sound get, beside the voice. */ private const val BED = .9f; private const val HIT = 1.5f }
}
