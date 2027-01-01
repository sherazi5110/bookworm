package app.bookworm.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** Speech that has been made: one channel of 16-bit sound. */
class Sound(val data: ShortArray, val rate: Int) { val seconds get() = data.size / rate.toFloat() }

/** Makes speech from text. Slow; never called on the main thread. */
interface Engine { suspend fun say(text: String, lang: String, voice: Voice): Sound; fun close(); /** Has [voice] ready before it is asked to speak. */ suspend fun warm(voice: Voice) {} }

/** The voice that came with the device, for languages and devices that no pack suits. */
const val DEVICE = "device"
val DEVICE_VOICE = Voice(DEVICE, "This device’s own voice", "Nothing to download, but less natural", DEVICE, 0, LANGUAGES.keys)

val FAR_VOICE = Voice(FAR, "The voice on your computer", "Set up in Integrations. The tone follows the book", FAR, 0, LANGUAGES.keys)

/** The downloaded voices. One pack is in memory at a time. */
class Engines(private val context: Context, private val voices: Voices) : Engine {
    private var tts: OfflineTts? = null; private var loaded = ""; private var device: TextToSpeech? = null
    /** How carefully the storytellers speak; fewer steps on a slow device, so that the next sentence is always ready in time. */
    private var steps = 8; private var pace = 0f

    private var nawa: Nawa? = null
    /** Loading, speaking and letting go happen one at a time. */
    private val one = kotlinx.coroutines.sync.Mutex()

    override suspend fun warm(voice: Voice) {
        if (voice.id == DEVICE || voice.id == FAR || context.getSystemService(android.app.ActivityManager::class.java).isLowRamDevice) return; val pack = voices.pack(voice.pack)
        one.withLock { if (pack.kind == Kind.Nawa) { if (nawa == null) { drop(); nawa = Nawa(voices.file(pack, pack.parts[0])) } } else load(pack, voice) }
    }

    override suspend fun say(text: String, lang: String, voice: Voice): Sound {
        if (voice.id == DEVICE) return device(text, lang)
        if (voice.id == FAR) {
            val far = Far.now; val local = VOICES.firstOrNull { lang in it.langs && voices.has(it) }
            if (far != null && (local == null || android.os.SystemClock.elapsedRealtime() >= Far.rest)) try { return kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO) { far.say(text, voice.style) }.also { Far.rest = 0; Far.told?.invoke(null) } }
                catch (e: FarTrouble) { if (local == null) throw e; Far.rest = android.os.SystemClock.elapsedRealtime() + 60_000; Far.told?.invoke(e) }
            return say(text, lang, (local ?: throw FarTrouble("The voice on your computer is not set up. Do that in Settings, Integrations.")).slow(voice.pace))
        }
        return one.withLock { made(text, lang, voice) }
    }

    private suspend fun made(text: String, lang: String, voice: Voice): Sound {
        val pack = voices.pack(voice.pack)
        if (pack.kind == Kind.Nawa) { if (nawa == null) { drop(); nawa = Nawa(voices.file(pack, pack.parts[0])) }; return nawa!!.say(text, voice.n, .92f * voice.pace) }
        val t = load(pack, voice); val began = System.nanoTime()
        val a = when (pack.kind) {
            Kind.Story -> t.generateWithConfig(text, GenerationConfig(sid = voice.n, speed = .95f * voice.pace, numSteps = steps, silenceScale = .2f, extra = mapOf("lang" to lang)))
            Kind.Urdu -> t.generate(text.replace(' ', '␣'), 0, .92f * voice.pace)
            Kind.Persian -> t.generate(text, 0, .9f * voice.pace)
            Kind.Piper -> t.generate(text, 0, .94f * voice.pace)
            else -> t.generate(text, voice.n, .92f * voice.pace)
        }
        if (a.samples.isEmpty()) throw IOException("Nothing was said")
        if (pack.kind == Kind.Story) { val took = (System.nanoTime() - began) / 1e9f / (a.samples.size.toFloat() / a.sampleRate); pace = if (pace == 0f) took else pace * .6f + took * .4f; steps = if (pace > .75f) (steps - 1).coerceAtLeast(4) else if (pace < .35f) (steps + 1).coerceAtMost(10) else steps }
        return Sound(even(a.samples, a.sampleRate), a.sampleRate)
    }

    private fun load(pack: Pack, voice: Voice): OfflineTts {
        val british = pack.kind == Kind.Kokoro && voice.n in 20..27; val key = pack.id + if (british) "-gb" else ""
        tts?.let { if (loaded == key) return it }; drop()
        fun f(n: String) = voices.file(pack, pack.parts.first { it.name == n || it.name.endsWith("/$n") }).path
        val model = when (pack.kind) {
            Kind.Story -> OfflineTtsModelConfig(supertonic = OfflineTtsSupertonicModelConfig(durationPredictor = f("duration_predictor.int8.onnx"), textEncoder = f("text_encoder.int8.onnx"), vectorEstimator = f("vector_estimator.int8.onnx"), vocoder = f("vocoder.int8.onnx"), ttsJson = f("tts.json"), unicodeIndexer = f("unicode_indexer.bin"), voiceStyle = f("voice.bin")))
            Kind.Kokoro -> OfflineTtsModelConfig(kokoro = OfflineTtsKokoroModelConfig(model = f("model.onnx"), voices = f("voices.bin"), tokens = f("tokens.txt"), dataDir = sounds(), lexicon = f(if (british) "lexicon-gb-en.txt" else "lexicon-us-en.txt") + "," + f("lexicon-zh.txt")))
            Kind.Persian -> OfflineTtsModelConfig(matcha = OfflineTtsMatchaModelConfig(acousticModel = f("model.onnx"), vocoder = f("vocos22.onnx"), tokens = f("tokens.txt"), dataDir = sounds(), noiseScale = .6f))
            Kind.Urdu -> { label(File(f("matcha_tts.onnx")), pack.parts[0].bytes); OfflineTtsModelConfig(matcha = OfflineTtsMatchaModelConfig(acousticModel = f("matcha_tts.onnx"), vocoder = f("vocos22.onnx"), tokens = asset("urdu-tokens.txt"), lexicon = asset("urdu-lexicon.txt"), noiseScale = .6f)) }
            Kind.Piper -> { val m = File(f("model.onnx")); label(m, pack.parts[0].bytes, PIPER); OfflineTtsModelConfig(vits = OfflineTtsVitsModelConfig(model = m.path, tokens = asset("piper-tokens.txt"), dataDir = sounds(), noiseScale = .5f, noiseScaleW = .7f)) }
            Kind.Letters, Kind.Scribe, Kind.Music, Kind.Nawa, Kind.Comic -> throw IllegalArgumentException()
        }
        model.numThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
        return OfflineTts(null, OfflineTtsConfig(model = model)).also { tts = it; loaded = key }
    }

    private val home = File(context.filesDir, "voices/shared")
    private fun asset(name: String): String { val f = File(home, name); val n = context.assets.open("voice/$name").use { it.available() }; if (f.length() != n.toLong()) { home.mkdirs(); context.assets.open("voice/$name").use { i -> f.outputStream().use { i.copyTo(it) } } }; return f.path }

    /** How letters sound, for the voices that are told so sound by sound. */
    private fun sounds(): String {
        val to = File(home, "espeak-ng-data"); val done = File(home, "espeak-ng-data.ok"); if (done.exists()) return to.path
        fun copy(from: String, f: File) { val l = context.assets.list(from).orEmpty(); if (l.isEmpty()) { f.parentFile!!.mkdirs(); context.assets.open(from).use { i -> f.outputStream().use { i.copyTo(it) } } } else l.forEach { copy("$from/$it", File(f, it)) } }
        copy("voice/espeak-ng-data", to); done.createNewFile(); return to.path
    }

    private fun drop() { tts?.release(); tts = null; loaded = ""; nawa?.close(); nawa = null }
    override fun close() = kotlinx.coroutines.runBlocking { one.withLock { drop() } }
    fun shut() { close(); device?.shutdown(); device = null }

    // ---- the device's own voice, written to a file and read back so that everything after it works the same ----
    private suspend fun device(text: String, lang: String): Sound {
        val t = device ?: run { val ready = CompletableDeferred<Boolean>(); val made = TextToSpeech(context) { ready.complete(it == TextToSpeech.SUCCESS) }; if (!ready.await()) { made.shutdown(); throw IOException("This device has no voice of its own. Download one in Settings, Listening.") }; device = made; made }
        if (t.setLanguage(Locale.forLanguageTag(lang)) < 0) throw IOException("This device cannot speak ${LANGUAGES[lang] ?: "this language"}. Download a voice in Settings, Listening.")
        val f = File(context.cacheDir, "said.wav"); val done = CompletableDeferred<Boolean>()
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() { override fun onStart(id: String?) {}; override fun onDone(id: String?) { done.complete(true) }; @Deprecated("") override fun onError(id: String?) { done.complete(false) }; override fun onError(id: String?, code: Int) { done.complete(false) } })
        if (t.synthesizeToFile(text, null, f, "said") != TextToSpeech.SUCCESS || !done.await()) throw IOException("This device’s voice stopped. Try a downloaded one.")
        val b = f.readBytes(); f.delete(); fun n(i: Int, k: Int) = (0 until k).sumOf { (b[i + it].toInt() and 255) shl (8 * it) }
        var at = 12; var rate = 22050; while (at + 8 < b.size) { val name = String(b, at, 4); val size = n(at + 4, 4); if (name == "fmt ") rate = n(at + 12, 4); if (name == "data") { val k = minOf(size.takeIf { it > 0 } ?: Int.MAX_VALUE, b.size - at - 8) / 2; return Sound(even(FloatArray(k) { n(at + 8 + it * 2, 2).toShort() / 32768f }, rate), rate) }; at += 8 + size }
        throw IOException("This device’s voice stopped. Try a downloaded one.")
    }

    companion object {
        /**
         * The Urdu voices carry no label that says what they are, so one is added at the end of the file:
         * matcha-tts, 22,050 samples a second, one speaker, letters instead of sounds.
         */
        val LABEL: ByteArray = label(listOf("model_type" to "matcha-tts", "language" to "Urdu", "voice" to "ur", "sample_rate" to "22050", "n_speakers" to "1", "jieba" to "1", "has_espeak" to "0", "use_eos_bos" to "0", "pad_id" to "0", "version" to "1", "num_ode_steps" to "10"))
        /** The same for a Piper voice. */
        val PIPER: ByteArray = label(listOf("model_type" to "vits", "comment" to "piper", "language" to "Urdu", "voice" to "ur", "has_espeak" to "1", "n_speakers" to "1", "sample_rate" to "22050"))
        private fun label(l: List<Pair<String, String>>): ByteArray {
            val o = java.io.ByteArrayOutputStream()
            for ((k, v) in l) {
                val a = k.toByteArray(); val b = v.toByteArray(); o.write(0x72); o.write(a.size + b.size + 4); o.write(0x0a); o.write(a.size); o.write(a); o.write(0x12); o.write(b.size); o.write(b)
            }
            return o.toByteArray()
        }
        fun label(f: File, bytes: Long, label: ByteArray = LABEL) { if (f.length() == bytes + label.size) return; RandomAccessFile(f, "rw").use { it.setLength(bytes); it.seek(bytes); it.write(label) } }

        /** Cuts the silence at both ends, brings every sentence to the same loudness and softens the edges, so that nothing clicks or jumps. */
        fun even(x: FloatArray, rate: Int): ShortArray {
            val first = x.indexOfFirst { abs(it) > .008f }.coerceAtLeast(0); val last = x.indexOfLast { abs(it) > .008f }.coerceAtLeast(first); val a = (first - rate * 3 / 100).coerceAtLeast(0); val b = (last + rate / 10).coerceAtMost(x.size)
            if (b <= a) return ShortArray(rate / 10); var sum = 0.0; var n = 0; var top = 0f; for (i in a until b) { val v = abs(x[i]); if (v > .01f) { sum += v * v; n++ }; if (v > top) top = v }
            val loud = sqrt(sum / n.coerceAtLeast(1)).toFloat(); val k = if (loud < .001f) 1f else (.135f / loud).coerceIn(.4f, 4f).coerceAtMost(.93f / top); val soft = rate * 12 / 1000
            return ShortArray(b - a) { i -> val e = minOf(1f, i / soft.toFloat(), (b - a - 1 - i) / soft.toFloat()); (x[a + i] * k * e * 32767).coerceIn(-32767f, 32767f).toInt().toShort() }
        }
    }
}
