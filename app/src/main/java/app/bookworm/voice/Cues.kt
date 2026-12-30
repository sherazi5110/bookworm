package app.bookworm.voice

import java.text.BreakIterator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.sqrt

/** A word as it is said, [from] and [to] in seconds from the start of its sentence. [gap]: a space follows it. */
data class Spoken(val text: String, val from: Float, val to: Float, val gap: Boolean = true)

/** The few words on the narrator's screen at one time. */
data class Cue(val key: Int, val words: List<Spoken>) { val from get() = words.first().from; val to get() = words.last().to; val text get() = words.joinToString("") { it.text + if (it.gap) " " else "" }.trim() }

/** Sets the words of a sentence against its sound, and shares them out over the screen. */
object Cues {
    private const val STOPS = ".,;:!?…،؛۔؟。、，；：！？।—–"

    /** When each word is said: silence in the sound is not counted, the rest is shared out by the length of the words. */
    fun time(text: String, sound: Sound, lang: String): List<Spoken> {
        val words = split(text, lang); if (words.isEmpty()) return emptyList(); val step = (sound.rate / 50).coerceAtLeast(1); val n = (sound.data.size + step - 1) / step
        val loud = FloatArray(n) { i -> var s = 0.0; val a = i * step; val b = minOf(sound.data.size, a + step); for (k in a until b) s += sound.data[k].toDouble() * sound.data[k]; sqrt(s / (b - a).coerceAtLeast(1)).toFloat() }
        val floor = (loud.maxOrNull() ?: 0f) * .045f; val sum = FloatArray(n + 1); for (i in 0 until n) sum[i + 1] = sum[i] + if (loud[i] > floor) 1f else 0f
        val all = sum[n].takeIf { it > 0 } ?: n.toFloat().also { for (i in 0..n) sum[i] = i.toFloat() }
        fun at(q: Float, late: Boolean): Float { val v = q.coerceIn(0f, 1f) * all; var i = if (late) sum.indexOfLast { it <= v } else sum.indexOfFirst { it >= v }; if (i < 0) i = n; return i * step / sound.rate.toFloat() }
        val weight = words.map { (w, _) -> w.sumOf { c -> if (c.isDigit()) 3.0 else if (c.isLetter()) 1.0 else 0.0 }.toFloat() + .8f }; val whole = weight.sum(); var a = 0f
        return words.mapIndexed { i, (w, gap) -> val b = a + weight[i] / whole; Spoken(w, at(a, true), at(b, false).coerceAtLeast(at(a, true)), gap).also { a = b } }
    }

    fun split(text: String, lang: String): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>(); val t = text.trim().replace(Regex("\\[\\d+]"), "")
        // Chinese and Japanese leave no room between their words
        if (lang == "zh" || lang == "ja") { val b = BreakIterator.getWordInstance(Locale.forLanguageTag(lang)); b.setText(t); var a = b.first(); var z = b.next(); while (z != BreakIterator.DONE) { val w = t.substring(a, z); if (w.isBlank()) Unit else if (w.none { it.isLetterOrDigit() } && out.isNotEmpty()) out[out.size - 1] = out.last().first + w to false else out += w to false; a = z; z = b.next() }; return out }
        for (w in t.split(Regex("\\s+"))) if (w.isEmpty()) Unit else if (w.none { it.isLetterOrDigit() } && out.isNotEmpty()) out[out.size - 1] = "${out.last().first} $w" to true else out += w to true
        return out
    }

    /** At most [most] words at a time, broken where the sentence itself takes a breath, and never one word left over alone if that can be helped. */
    fun share(words: List<Spoken>, most: Int): List<Cue> {
        val clauses = ArrayList<List<Spoken>>(); var now = ArrayList<Spoken>()
        for (w in words) { now += w; if (w.text.last { !(it in "\"'”’»)" ) }.let { it in STOPS } && now.size > 1) { clauses += now; now = ArrayList() } }; if (now.isNotEmpty()) clauses += now
        val joined = ArrayList<List<Spoken>>(); for (c in clauses) { val l = joined.lastOrNull(); if (l != null && l.size + c.size <= most) joined[joined.size - 1] = l + c else joined += c }
        var key = 0
        return joined.flatMap { c -> val n = ceil(c.size / most.toFloat()).toInt(); (0 until n).map { i -> Cue(key++, c.subList(c.size * i / n, c.size * (i + 1) / n)) } }
    }

    /** What is on the screen [at] seconds into the sentence. */
    fun at(cues: List<Cue>, at: Float): Cue? = cues.lastOrNull { it.from <= at + .05f } ?: cues.firstOrNull()
}
