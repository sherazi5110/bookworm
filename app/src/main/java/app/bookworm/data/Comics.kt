package app.bookworm.data

import android.content.Context
import android.graphics.Bitmap
import app.bookworm.voice.Panels
import app.bookworm.voice.Print
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One part of a comic: "Venom #19", or a whole volume. [sure] if its name could not be that of any other kind of book. */
data class Issue(val series: String, val number: String = "", val volume: String = "", val year: String = "", val sure: Boolean = false) {
    val title get() = series + if (number.isNotEmpty()) " #$number" else if (volume.isNotEmpty()) ", volume $volume" else ""
}

/** Reads the names that comics are passed round under, such as "Venom 019 (2023) (Digital) (Shan-Empire)". */
object Release {
    private val BRACKETS = Regex("\\(([^()]*)\\)|\\[([^\\[\\]]*)]|\\{([^{}]*)\\}")
    private val YEAR = Regex("(?<!\\d)(19[3-9]\\d|20[0-3]\\d)(?!\\d)")
    /** What only stands in the brackets behind a comic: how it was scanned, by whom, and who brought it out. */
    private val MARK = Regex("(?i)^(digital\\b.*|web-?rip\\b.*|c2c\\b.*|f|no-?ads|fixed|hybrid|hd|.*\\bupscaled.*|of \\d{1,3}|\\d{1,2} covers?|.*-?\\b(empire|minutemen|dcp|cps|novus|dungeon)\\b.*|son of ultron.*|tpb|ogn|gn|one-?shot|marvel\\b.*|dc( comics)?|image( comics)?|dark horse\\b.*|idw\\b.*|viz\\b.*|kodansha\\b.*|yen press|boom!?( studios)?|dynamite\\b.*|vertigo|titan comics|webtoons?|manga|manhwa|manhua)$")
    private val VOLUME = Regex("(?i)^(.*?\\p{L}.*?)[\\s,:-]+(?:v|vol\\.?|volume|tome|band)\\s*0*(\\d{1,3})\\b(.*)$")
    private val SPAN = Regex("^(.*?\\p{L}.*?)[\\s,:-]+#?\\s*0*(\\d{1,4})\\s*[-–]\\s*#?0*(\\d{1,4})\\s*$")
    private val NUMBER = Regex("(?i)^(.*?\\p{L}.*?)[\\s,:-]+(#\\s*|no\\.?\\s+|issue\\s+|ch(?:apter|\\.)?\\s*|ep(?:isode|\\.)?\\s*)?(\\d{1,4}(?:\\.\\d{1,2})?)(\\s*(?:of|/)\\s*\\d+)?\\s*(?:[-–:]\\s.*)?$")
    private fun tidy(s: String) = s.replace(Regex("\\s+"), " ").trim(' ', '-', ',', ';', '.', '_', '–', ':', '#')
    private fun bare(n: String) = n.trimStart('0').let { if (it.isEmpty() || it[0] == '.') "0$it" else it }

    /** Takes [name] apart; null if there is nothing of a comic in it. With [comic], it is known to be one. */
    fun of(name: String, comic: Boolean = false): Issue? {
        var s = name.replace('_', ' ').replace('+', ' ').replace(Regex("(?i)\\.(cb[rz7]|pdf|zip)$"), ""); if (' ' !in s.trim()) s = s.replace(Regex("(?<!\\d)\\.|\\.(?!\\d)"), " ")
        val notes = BRACKETS.findAll(s).map { m -> m.groupValues.drop(1).joinToString("").trim() }.toList(); val part = notes.any { Regex("(?i)of \\d{1,3}").matches(it) }; val sure = notes.any { MARK.matches(it) }; if (!sure && !comic) return null
        val year = notes.firstNotNullOfOrNull { YEAR.find(it)?.value } ?: ""; val head = tidy(BRACKETS.replace(s.substring(0, BRACKETS.find(s)?.range?.first?.takeIf { it > 0 } ?: s.length), " ")); if (head.none { it.isLetter() }) return null
        val v = VOLUME.find(head); val rest = v?.let { "x " + it.groupValues[3].trim(' ', ',', '-') }; val inside = rest?.let { NUMBER.find(it) }
        if (v != null) return Issue(tidy(v.groupValues[1]), inside?.let { bare(it.groupValues[3]) } ?: "", bare(v.groupValues[2]), year, sure)
        SPAN.find(head)?.let { m -> val (n, a, z) = m.destructured; if (a.toInt() < z.toInt() && !YEAR.matches(a)) return Issue(tidy(n), "${bare(a)}–${bare(z)}", "", year, sure) }
        NUMBER.find(head)?.let { m -> val n = m.groupValues[3]; val said = m.groupValues[2].isNotEmpty() || m.groupValues[4].isNotEmpty() || part
            if (YEAR.matches(n) && !said) return Issue(tidy(m.groupValues[1]), "", "", year.ifEmpty { n }, sure); if (said || n.startsWith("0") || n.length < 4) return Issue(tidy(m.groupValues[1]), bare(n), "", year, sure) }
        return Issue(head, "", "", year, sure)
    }
}

/** Tells comics from other books, and reads what they say about themselves. */
object Comics {
    /** The note that many comics carry: ComicInfo.xml. */
    fun info(z: ZipFile): Facts? {
        val e = z.entries().asSequence().firstOrNull { it.name.substringAfterLast('/').equals("ComicInfo.xml", true) && it.size < 1_000_000 } ?: return null
        val x = z.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) }
        fun of(k: String) = Regex("(?s)<$k(?:\\s[^>]*)?>(.*?)</$k>").find(x)?.groupValues?.get(1)?.removePrefix("<![CDATA[")?.removeSuffix("]]>")?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&#39;", "'")?.replace("&amp;", "&")?.trim().orEmpty()
        val series = of("Series"); val own = of("Title"); val n = of("Number"); val v = of("Volume").takeIf { it.length < 4 }.orEmpty()
        val title = if (series.isEmpty()) own else Issue(series, n, v).title; if (title.isEmpty() && of("Summary").isEmpty()) return null
        return Facts(title, of("Writer").split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(", "), of("Year").takeIf { it.length == 4 }.orEmpty(), of("Publisher"), Catalogue.words(of("Summary")), of("Genre").split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(6), Catalogue.tongue(of("LanguageISO")), source = "the comic itself")
    }

    /** How much of a page is drawing, from 0 to 1, and how many pictures it is made of. [b] is small: about 500 dots wide. */
    fun look(b: Bitmap): Pair<Float, Int> {
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        // the paper is what most of the page is; letters on it are thin, drawings are not
        val paper = HashMap<Int, Int>().also { m -> for (i in px.indices step 7) { val c = px[i]; val k = (c shr 20 and 15 shl 8) or (c shr 12 and 15 shl 4) or (c shr 4 and 15); m[k] = (m[k] ?: 0) + 1 } }.entries.filter { (k, _) -> (k shr 8) + (k shr 4 and 15) + (k and 15) > 26 }.maxByOrNull { it.value }?.key ?: 0xFFF
        val pr = (paper shr 8) * 16 + 8; val pg = (paper shr 4 and 15) * 16 + 8; val pb = (paper and 15) * 16 + 8; val s = 14; val cols = w / s; val rows = h / s; if (cols < 4 || rows < 4) return 0f to 1
        val art = BooleanArray(cols * rows) { i -> var sum = 0; val x0 = i % cols * s; val y0 = i / cols * s; for (y in y0 until y0 + s) for (x in x0 until x0 + s) { val c = px[y * w + x]; sum += min(160, max(abs((c shr 16 and 255) - pr), max(abs((c shr 8 and 255) - pg), abs((c and 255) - pb))).let { if (it < 26) 0 else it }) }; sum > s * s * 58 }
        val panels = Panels.find(b).filter { r -> var n = 0; var all = 0; for (y in (r.top * rows).toInt() until min(rows, (r.bottom * rows).toInt())) for (x in (r.left * cols).toInt() until min(cols, (r.right * cols).toInt())) { all++; if (art[y * cols + x]) n++ }; all > 6 && n > all * .28f }
        return art.count { it } / art.size.toFloat() to panels.size
    }

    /** Whether the pages of a PDF are those of a comic; null if they could not be looked at. Slow. */
    fun drawn(c: Context, b: Book): Boolean? = try {
        val named = Release.of(File(b.title).name)?.sure == true
        Print(c, b).use { p ->
            val n = p.count; if (n < 4) return@use named; val some = (0 until 9).map { 1 + (n - 2) * it / 9 }.distinct(); var full = 0; var many = 0; var seen = 0
            for (i in some) {
                seen++; if (p.own(i).count { it.isLetter() } > 1500) { if (seen == 3 && full == 0) return@use false; continue }
                val x = p.picture(i, 760) ?: continue; val (art, panels) = try { look(x) } finally { x.recycle() }
                if (art > .34f) full++; if (panels > 1 && art > .22f) many++; if (seen == 4 && full == 0 && many == 0 && !named) return@use false
            }
            if (named) full * 2 >= seen || many * 3 >= seen else full * 10 >= seen * 6 && many * 10 >= seen * 3
        }
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
}
