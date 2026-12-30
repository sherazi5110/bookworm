package app.bookworm.voice

import kotlin.math.abs

/** How a line of a poem is said. [first]: the thought is still open at its end. [last]: the stanza ends here. */
data class Verse(val first: Boolean, val last: Boolean, val pace: Float)

/**
 * Finds the poems in a text and says how to read them: as thoughts, not as a tune. A line that leaves its thought open keeps the voice up and
 * is followed by a short silence; the one that closes it comes to rest, softer, and is given time. Within a long line there is one
 * small breath, where the sense turns.
 */
object Recital {
    private const val ENDS = "۔.:;؛"; private const val QUOTES = "\"“”«»'‘’"
    private fun could(l: String): Boolean {
        val t = l.trim(); if (t.length !in 7..78) return false; val w = t.split(Regex("\\s+")).size; val end = t.trimEnd(*QUOTES.toCharArray()).lastOrNull() ?: return false
        return w in 3..14 && t.any { it.isLetter() } && end !in ENDS && !end.isDigit() && !(t.first() in QUOTES && t.last() in QUOTES)
    }

    /** For each line of [lines], how to say it, or null where it is prose. */
    fun of(lines: List<String>): List<Verse?> {
        val out = arrayOfNulls<Verse>(lines.size); var i = 0; val long = lines.filter(::could).map { it.trim().length }.sorted(); val usual = long.getOrElse(long.size / 2) { 0 }; var poem = false
        fun could(l: String) = Recital.could(l) && !(l.trim().length < usual * .52f && l.trim().split(' ').size < 5) // a heading between two poems
        while (i < lines.size) {
            if (!could(lines[i])) { i++; continue }
            var j = i; var closed = 0; while (j < lines.size && (could(lines[j]) || closed < 1 && j > i + 1 && lines[j].trim().length in 7..78 && lines[j].trim().last() in "۔." && j + 1 < lines.size && could(lines[j + 1])) ) { if (!could(lines[j])) closed++ ; j++ }
            if (j - i >= 4 || poem && j - i >= 2) { poem = true; val odd = pairs(lines.subList(i, j)); for (k in i until j) { val first = (k - i) % 2 == odd && k < j - 1; out[k] = Verse(first, k == j - 1, PACES[(k * 7 + lines[k].length) % PACES.size]) } }
            i = maxOf(j, i + 1)
        }
        return out.asList()
    }
    /** No two lines at quite the same speed, or the metre takes over. */
    private val PACES = floatArrayOf(.88f, .905f, .865f, .895f, .875f)

    /** Where couplets begin: 0 if at the first line, 1 if it is the end of one begun on the page before. Lines that close a couplet rhyme with each other. */
    private fun pairs(l: List<String>): Int {
        fun rhyme(a: String, b: String): Int { val x = Sift.plain(a); val y = Sift.plain(b); var n = 0; while (n < minOf(x.length, y.length, 9) && x[x.length - 1 - n] == y[y.length - 1 - n]) n++; return if (n < 2) 0 else n }
        fun fit(odd: Int): Float { var s = 0f; var n = 0; for (k in odd until l.size - 1 step 2) { s += rhyme(l[k], l[k + 1]); if (k + 3 < l.size) s += rhyme(l[k + 1], l[k + 3]); n++ }; return if (n == 0) 0f else s / n }
        return if (fit(1) > fit(0) * 1.35f + .6f) 1 else 0
    }

    private val TURNS = "کہ مگر لیکن پھر اور جو جب اگر گر تو یا نہ کیوں جہاں and but that when who which if for yet nor or while where though و که اگر چون ولی اما تا".split(' ').toSet()
    private val LEAN = "کا کی کے کو سے میں پر پہ نے تک ہے ہیں ہوں ہو تھا تھی تھے گا گی گے بھی ہی را of the a an to in on at by is are was were his her my thy its".split(' ').toSet()

    /** The line as it is to be said, with its breath and the way it ends. */
    fun say(line: String, v: Verse, lang: String): String {
        val mark = if (lang == "ur" || lang == "fa" || lang == "ar") "،" else ","; val stop = if (lang == "ur") "۔" else if (lang == "hi") "।" else "."
        val end = line.trimEnd().lastOrNull(); val body = line.trimEnd().trimEnd('،', ',', '۔', '.', ';', '؛', ' '); val asks = end != null && end in "?!؟"
        return breath(body, mark) + if (asks) "" else if (v.first) mark else stop
    }
    private fun breath(s: String, mark: String): String {
        val w = s.split(' ').filter { it.isNotEmpty() }; if (w.size < 6 || s.dropLast(1).any { it in ",،;؛:?!؟۔" }) return s
        fun bare(x: String) = x.filter { it.isLetter() }
        val best = (2..w.size - 2).map { k -> val here = bare(w[k - 1]); val next = bare(w[k]).lowercase()
            // never inside what belongs together: "rose of the garden", "in the house"
            val bound = w[k - 1].last().let { it == 'ِ' || it == 'ۂ' || it == 'ٔ' } || next in LEAN || here.lowercase() in setOf("the", "a", "an", "of", "و", "اے", "نہ", "ہر", "یہ", "وہ", "اس", "اِس", "اُس", "تری", "مری", "میری", "تیری", "کی", "کے", "کا")
            k to (if (bound) -9f else 0f) + (if (next in TURNS) 2.2f else 0f) + (if (k == 2 && bare(w[0]) == "اے") 2.5f else 0f) + (if (here in setOf("ہے", "ہیں", "ہوں", "تھا", "گیا")) 1.6f else 0f) - abs(k - w.size / 2f) * .45f }.maxByOrNull { it.second } ?: return s
        return if (best.second < 1f) s else w.take(best.first).joinToString(" ") + mark + " " + w.drop(best.first).joinToString(" ")
    }

    /** The silence after a line. */
    fun rest(v: Verse, asks: Boolean) = if (v.last) 2.1f else if (v.first) (if (asks) .75f else .5f) else 1.25f

    /** Brings a closing line down gently towards its end, so that it settles instead of stopping. */
    fun settle(s: Sound, v: Verse): Sound {
        if (v.first || s.data.isEmpty()) return s; val from = s.data.size * 7 / 10; val n = (s.data.size - from).toFloat(); val low = if (v.last) .3f else .2f
        return Sound(ShortArray(s.data.size) { i -> if (i < from) s.data[i] else { val x = (i - from) / n; (s.data[i] * (1f - low * x * x * (3 - 2 * x))).toInt().toShort() } }, s.rate)
    }
}
