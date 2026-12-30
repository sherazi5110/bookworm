package app.bookworm.data

import android.content.Context
import android.content.res.AssetManager
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.util.zip.InflaterInputStream

class Meaning(val kind: String, val text: String, val example: String, val same: List<String>, val opposite: List<String>)

/** [asked] is what was looked up when it is only a form of [word], as "mice" is of "mouse". */
class Entry(val word: String, val sound: String, val meanings: List<Meaning>, val asked: String? = null)

/**
 * The dictionary inside the app: 150,000 words, no internet needed. The file is a list of packed blocks in word order with
 * an index of first words, so a look-up opens one small block.
 */
class Dictionary(private val context: Context) {
    private class Block(val first: String, val at: Int, val size: Int)
    private var base = 0
    private val blocks: List<Block> by lazy {
        DataInputStream(context.assets.open(FILE).buffered()).use { d ->
            d.readInt(); val n = d.readInt(); base = 12 + d.readInt()
            List(n) { val b = ByteArray(d.readUnsignedShort()); d.readFully(b); Block(String(b), d.readInt(), d.readInt()) }
        }
    }
    private var open: Pair<Block, Map<String, String>>? = null

    @Synchronized private fun line(word: String): String? {
        val i = blocks.binarySearch { it.first.compareTo(word) }.let { if (it >= 0) it else -it - 2 }; if (i < 0) return null; val b = blocks[i]
        val words = open?.takeIf { it.first === b }?.second ?: context.assets.open(FILE, AssetManager.ACCESS_RANDOM).use { s ->
            var skip = (base + b.at).toLong(); while (skip > 0) { val n = s.skip(skip); if (n <= 0) return null; skip -= n }
            val raw = ByteArray(b.size); DataInputStream(s).readFully(raw); val out = ByteArrayOutputStream(); InflaterInputStream(raw.inputStream()).copyTo(out)
            out.toString("UTF-8").lineSequence().filter { it.isNotEmpty() }.associateBy { it.substringBefore('\t') }
        }.also { open = b to it }
        return words[word]
    }

    fun look(raw: String): List<Entry> {
        val asked = tidy(raw); if (asked.isEmpty()) return emptyList(); val found = LinkedHashMap<String, Entry>()
        fun take(word: String, deep: Boolean) {
            val parts = line(word)?.split('\t') ?: return
            val meanings = parts.drop(3).filter { !it.startsWith(">") }.map { m -> val f = m.split('|'); Meaning(f[0], f[1], f[2], f[3].split(';').filter { it.isNotEmpty() }, f[4].split(';').filter { it.isNotEmpty() }) }
            if (meanings.isNotEmpty()) found.getOrPut(word) { Entry(parts[1], parts[2], meanings, asked.takeIf { it != word }) }
            if (deep) parts.lastOrNull { it.startsWith(">") }?.drop(1)?.split(';')?.forEach { take(it, false) }
        }
        val plain = asked.removeSuffix("'s").removeSuffix("'").ifEmpty { asked }
        for (w in listOf(asked, plain).distinct()) take(w, true)
        for (w in roots(plain)) if (found.size < 3) take(w, false)
        if (found.isEmpty() && '-' in plain) { take(plain.replace("-", ""), true); take(plain.replace('-', ' '), true); if (found.isEmpty()) plain.split('-').filter { it.length > 2 }.forEach { p -> take(p, true); if (found.isEmpty()) roots(p).forEach { take(it, false) } } }
        return found.values.toList()
    }

    companion object {
        private const val FILE = "dictionary.bin"
        fun tidy(s: String) = s.replace('’', '\'').replace('‘', '\'').replace(Regex("[\\u00AD\\s]+"), " ").trim { !it.isLetterOrDigit() && it != '\'' }.trim('\'').lowercase()

        /** Takes ordinary endings off: walked, walking, stories, boxes, bigger. */
        private fun roots(w: String): List<String> {
            val out = ArrayList<String>()
            fun end(e: String, vararg to: String) { if (w.length > e.length + 1 && w.endsWith(e)) { val s = w.dropLast(e.length); to.forEach { out += s + it }; if (e in listOf("ed", "ing", "er", "est") && s.length > 2 && s[s.length - 1] == s[s.length - 2]) out += s.dropLast(1) } }
            end("ies", "y", "ie"); end("ves", "f", "fe"); end("es", "e", ""); if (!w.endsWith("ss")) end("s", ""); end("ied", "y"); end("ed", "", "e"); end("ing", "", "e"); end("ier", "y"); end("iest", "y"); end("er", "", "e"); end("est", "", "e"); end("ily", "y"); end("ly", ""); end("eth", "", "e"); end("est", "", "e")
            return out.distinct()
        }
    }
}
