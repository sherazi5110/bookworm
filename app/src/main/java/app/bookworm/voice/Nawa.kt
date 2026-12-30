package app.bookworm.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer

/** A small Urdu voice that goes straight from letters to sound. It knows letters only: vowel signs are left out, as its makers do. */
class Nawa(file: File) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)); env.createSession(file.path, o) }

    fun say(text: String, who: Int, pace: Float): Sound {
        val t = letters(text); if (t.none { it.isLetter() }) throw IOException("Nothing was said")
        val ids = LongArray(t.length) { i -> KNOWN.indexOf(t[i]).let { if (it < 0) 1L else it + 2L } }
        return OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).use { a -> OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(who.toLong())), longArrayOf(1)).use { b -> OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(pace)), longArrayOf(1)).use { c ->
            session.run(mapOf("tokens" to a, "speaker" to b, "pace" to c)).use { r -> val o = (r.get(0) as OnnxTensor).floatBuffer; val x = FloatArray(o.remaining()); o.get(x); Sound(Engines.even(x, RATE), RATE) }
        } } }
    }
    override fun close() { session.close() }

    companion object {
        private const val RATE = 22050
        /** What it was taught, in its own order, after "nothing" and "unknown". */
        private const val KNOWN = " !،؟ءآأؤإئابتثجحخدذرزسشصضطظعغفقلمنوٴٹپچڈڑژکگںھہۂۃیے۔"
        private val SAME = mapOf('ي' to 'ی', 'ى' to 'ی', 'ك' to 'ک', 'ه' to 'ہ', 'ە' to 'ہ', 'ة' to 'ۃ', 'ۀ' to 'ۂ', '.' to '۔', '…' to '۔', '?' to '؟', ',' to '،', '؛' to '،', ';' to '،', ':' to '،', '–' to '،', '—' to '،')

        /** The text in the letters it knows, with every stop against the word before it. */
        fun letters(s: String): String = Normalizer.normalize(Normalizer.normalize(s, Normalizer.Form.NFKC), Normalizer.Form.NFC).filter { it !in "\u0640\u200c\u200d\u200e\u200f\ufeff" && Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            .map { SAME[it] ?: it }.map { if (it in KNOWN) it else ' ' }.joinToString("").replace(Regex(" +"), " ").replace(Regex(" ([۔،؟!])"), "$1").replace(Regex("([۔،؟!])(?:[۔،؟!])+"), "$1").replace(Regex("([۔،؟!])(?=[^ ۔،؟!])"), "$1 ").trim().trimStart('۔', '،', '؟', '!', ' ')
    }
}
