package app.bookworm.voice

import app.bookworm.data.Script

/** One stretch of text that is said in one breath: where it stands in its part, how it is said, and the rest after it in seconds. */
data class Phrase(val from: Int, val to: Int, val say: String, val rest: Float, val verse: Verse? = null)

/** Turns printed text into what a reader would say: sentence by sentence, with the pauses, and without what is only there for the eye. */
object Speech {
    /** The language of a text, from its letters and its commonest small words. */
    fun language(sample: String): String {
        val s = sample.take(6000); val letters = s.count { it.isLetter() }.coerceAtLeast(1); fun part(r: CharRange) = s.count { it in r } / letters.toFloat()
        if (part('\u3040'..'\u30FF') > .08f) return "ja"
        if (part('\u4E00'..'\u9FFF') > .3f) return "zh"
        if (part('\uAC00'..'\uD7AF') > .3f) return "ko"
        if (part('\u0370'..'\u03FF') > .4f) return "el"
        if (part('\u0900'..'\u097F') > .4f) return "hi"
        if (part('\u0590'..'\u05FF') > .4f) return "he"
        if (part('\u0400'..'\u04FF') > .4f) return if (s.count { it in "іїєґІЇЄҐ" } > letters / 200) "uk" else if (s.count { it == 'ъ' } > letters / 100 || letters > 60 && s.none { it in "ыэЫЭ" }) "bg" else "ru"
        if (part('\u0600'..'\u06FF') > .4f) return if (Script.urdu(s)) "ur" else if (s.any { it in "پچژگ" } && s.count { it in "پچژگی" } > s.count { it in "يةىإأؤ" }) "fa" else "ar"
        val words = Regex("\\p{L}+").findAll(s.lowercase()).map { it.value }.toList(); val all = words.size.coerceAtLeast(1)
        return SMALL.maxByOrNull { (_, w) -> words.count { it in w } }?.takeIf { (_, w) -> words.count { it in w } > all / 25 }?.key ?: "en"
    }

    /** The language of a book whose pages are pictures, from what is written about it. Null when that says nothing. */
    fun guess(about: String): String? {
        if (about.count { it.isLetter() && it.code > 0x36F } >= 3) return language(about.filter { !it.isLetter() || it.code > 0x36F })
        val t = about.lowercase(); val words = Regex("[a-zà-ž]+").findAll(t).map { it.value }.toList()
        NAMES.entries.firstOrNull { (_, n) -> n.any { it in words } }?.let { return it.key }
        // file names are often written without spaces
        for (n in listOf("urdu", "farsi", "persian", "arabic", "hindi")) if (n in t) return NAMES.entries.first { n in it.value }.key
        return SMALL.map { (l, w) -> l to words.count { it.length > 1 && it in w } }.sortedByDescending { it.second }.let { (a, b) -> a.first.takeIf { a.second > b.second } }
    }

    private val NAMES = mapOf("ur" to "urdu ghazal ghazals", "fa" to "farsi persian parsi irani", "ar" to "arabic arabi quran qur", "hi" to "hindi", "en" to "english", "fr" to "french français francais", "es" to "spanish español espanol", "it" to "italian italiano", "de" to "german deutsch", "pt" to "portuguese português", "el" to "greek", "tr" to "turkish türkçe", "ru" to "russian", "zh" to "chinese", "ja" to "japanese").mapValues { it.value.split(' ').toSet() }

    private val SMALL = mapOf(
        "en" to "the and of to in was he that it his her with as had for she not at but be", "fr" to "le la les de des et un une il elle que qui dans était pas pour sur au du est", "es" to "el la los las de y que en un una se no con por su para como más era del",
        "it" to "il la le di e che un una non per in si era con del della gli come ma sono", "de" to "der die das und ich nicht ein eine zu den mit sich war er sie es auf dem ist von", "pt" to "o a os as de e que em um uma não se com por para mais do da era como",
        "nl" to "de het een en van ik niet dat die in te was op hij ze met is aan voor er", "tr" to "bir ve bu da de için ne ile gibi çok ama daha o ben mi var kadar sonra diye her", "pl" to "i w nie na się z do że to jak ale był co o po jego za od tylko już",
        "sv" to "och det att i en som han på är av för med den till var inte hon sig ett om", "id" to "yang dan di itu dengan untuk tidak ini dari dalam akan pada juga saya ke karena ada orang dia mereka", "ro" to "și de a în la cu nu o că un pe mai din se era care să ce lui",
        "cs" to "a se v na je že to s z do by jsem byl ale jako jak za si když po", "hu" to "a az és hogy nem egy is volt azt de ha csak meg már mint ez el még ki mert", "da" to "og i det at en den til er som på de med han af for ikke der var sig et", "fi" to "ja on ei se hän oli että mutta niin kun joka kuin olla sen myös ne hänen nyt minä vain", "vi" to "và của là có không một cho được trong người với những đã các tôi này anh khi đó cô",
    ).mapValues { it.value.split(' ').toSet() }

    private const val ENDS = ".!?…؟۔।。！？"
    private const val CLOSERS = "\"'”’»)]」』）"
    private val SHORTENED = setOf("mr", "mrs", "ms", "dr", "st", "prof", "rev", "gen", "col", "capt", "lieut", "lt", "sgt", "hon", "jr", "sr", "vs", "etc", "e.g", "i.e", "no", "vol", "fig", "pp", "p", "m", "mme", "mlle", "sra", "srta", "dott", "sig", "hr", "fr", "bzw", "usw", "z.b", "cf", "al", "inc", "co", "ltd", "a.m", "p.m", "messrs", "esq", "viz", "ch")
    private const val LONG = 230

    /** [title] is how many letters at the start are a heading. */
    fun cut(text: String, lang: String, title: Int = 0, recite: Boolean = false, /** What stands before this belongs to the page before, and no sentence reaches over it. */ skip: Int = 0): List<Phrase> {
        val out = ArrayList<Phrase>(); var at = 0; var row = 0; val rows = text.split('\n'); val old = if (recite && lang == "en") Olde.verse(rows.let { r -> var x = 0; r.map { l -> (if (x < title) "" else l).also { x += l.length + 1 } } }) else emptyList(); val poem = if (recite && old.isEmpty()) Recital.of(rows) else emptyList()
        while (at < text.length) {
            val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            // English verse goes over the ends of its lines, where the sentence does
            old.firstOrNull { it.from == row && at >= title }?.let { b -> var to = at; for (k in b.from..b.to) to += rows[k].length + 1; to--; val raw = text.substring(at, to); val say = say(raw, lang)
                if (say.isNotEmpty()) { val x = at + raw.length - raw.trimStart().length; val y = at + raw.trimEnd().length; out += Phrase(x, y, if (b.verse.first && raw.trimEnd().last().isLetter()) say.dropLast(1) + "," else say, Olde.rest(b.verse, raw), b.verse) }
                row = b.to + 1; at = to + 1 }?.let { continue }
            val verse = poem.getOrNull(row++)?.takeIf { at >= title }
            if (verse != null) { val raw = text.substring(at, end); val say = say(raw, lang); if (say.isNotEmpty()) { val a = at + raw.length - raw.trimStart().length; val b = at + raw.trimEnd().length; out += Phrase(a, b, Recital.say(say, verse, lang), Recital.rest(verse, say.last() in "?!؟"), verse) } }
            else if (at < end) { val head = at < title; val bits = if (skip in at + 1 until end) sentences(text, at, skip, lang) + sentences(text, skip, end, lang) else sentences(text, at, end, lang)
                bits.forEachIndexed { i, (a, b) -> pieces(text, a, b).let { p -> p.forEachIndexed { k, (x, y) -> val last = k == p.size - 1; val say = say(text.substring(x, y), lang, head)
                    out += Phrase(x, y, say, if (say.isEmpty()) (if (i == bits.size - 1) .7f else 0f) else if (!last) .16f else if (head) 1.1f else if (i == bits.size - 1) .8f else if (text.substring(x, y).trimEnd().trimEnd(*CLOSERS.toCharArray()).lastOrNull() in setOf('?', '!', '؟')) .5f else .42f) } } }
                if (bits.isEmpty()) out.lastOrNull()?.let { out[out.size - 1] = it.copy(rest = maxOf(it.rest, 1.1f)) } }
            at = end + 1
        }
        return out
    }

    /** With the first sentence of [l] from [i] on cut at an early comma or dash, if it is long: so the first words are heard sooner. */
    fun brief(l: List<Phrase>, i: Int, text: String, lang: String): List<Phrase> {
        val p = l.getOrNull(i)?.takeIf { it.verse == null && it.say.isNotEmpty() && it.to - it.from > 70 && it.to <= text.length } ?: return l
        val at = (p.from + 18 until minOf(p.from + 100, p.to - 18)).firstOrNull { text[it] in ",;:،؛—–" && text[it + 1].isWhitespace() } ?: return l; var on = at + 1; while (on < p.to && text[on].isWhitespace()) on++
        val a = say(text.substring(p.from, at + 1), lang); val b = say(text.substring(on, p.to), lang); if (a.isEmpty() || b.isEmpty()) return l
        return l.subList(0, i) + Phrase(p.from, at + 1, a, .14f) + p.copy(from = on, say = b) + l.subList(i + 1, l.size)
    }

    /** Whole sentences between [from] and [to]; very short ones stay with the next, since a voice says "No." better with company. */
    private fun sentences(t: String, from: Int, to: Int, lang: String): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>(); var a = from; var i = from
        fun put(b: Int) { var x = a; var y = b; while (x < y && t[x].isWhitespace()) x++; while (y > x && t[y - 1].isWhitespace()) y--; if (y > x && (x until y).any { t[it].isLetterOrDigit() }) { val l = out.lastOrNull(); if (l != null && (l.second - l.first < 14 || y - x < 8) && y - l.first < 170) out[out.size - 1] = l.first to y else out += x to y }; a = b }
        while (i < to) {
            val c = t[i]; if (c !in ENDS) { i++; continue }
            var j = i + 1; while (j < to && t[j] in ENDS) j++; while (j < to && t[j] in CLOSERS) j++
            val wide = c in "。！？"; val next = (j until to).firstOrNull { !t[it].isWhitespace() && t[it] !in "\"'“‘«([—–-" }
            val stop = when {
                j >= to -> true
                wide -> true
                !t[j].isWhitespace() -> false
                next != null && t[next].isLowerCase() -> false  // "No!" she said
                c == '.' && j == i + 1 -> { val w = t.substring(t.lastIndexOfAny(charArrayOf(' ', '\n', '(', '“', '"', '‘'), i - 1).coerceAtLeast(from - 1) + 1, i).lowercase(); w !in SHORTENED && !(w.length == 1 && w[0].isLetter() && w != "i") }
                else -> true
            }
            if (stop) put(j); i = j
        }
        if (a < to) put(to); return out
    }

    /** A sentence too long for one breath is cut at a comma or a dash near its middle. */
    private fun pieces(t: String, from: Int, to: Int): List<Pair<Int, Int>> {
        if (to - from <= LONG) return listOf(from to to); val mid = (from + to) / 2
        fun near(marks: String) = (from + 40 until to - 40).filter { t[it] in marks && (marks == " " || t.getOrNull(it + 1)?.isWhitespace() == true || t[it] in "，、；：—") }.minByOrNull { kotlin.math.abs(it - mid) }?.takeIf { kotlin.math.abs(it - mid) < (to - from) * .36f }
        val cut = near(";:；：") ?: near(",،，、—–") ?: near(" ") ?: return listOf(from to to)
        return pieces(t, from, cut + 1) + pieces(t, cut + 1, to)
    }

    /** The same words as they are spoken. */
    fun say(raw: String, lang: String, title: Boolean = false): String {
        var s = raw.replace('\u00A0', ' ').replace("\u00AD", "").replace("\u200B", "").replace(Regex("[‘’ʼ]"), "'").replace(Regex("[“”„«»\"「」『』_*#|~^]"), "")
        s = s.replace(Regex("\\[\\d{1,3}]|(?<=\\p{L})[¹²³⁴-⁹]+"), "").replace(Regex("https?://\\S+|www\\.\\S+"), "").let { if (lang == "en") Olde.words(it) else it }.replace(Regex("(?i)(?<=\\s|^)'(?=\\p{L})${if (lang == "en") "(?!(?:${Olde.KEPT})\\b)" else ""}|(?<=[\\p{L}.,!?])'(?=\\s|$)"), "")
        s = s.replace(Regex("\\s*[—–]\\s*|\\s+-{1,3}\\s+|--+"), ", ").replace(Regex("\\s*(…|\\.\\s?\\.\\s?\\.)\\s*(?=\\S)"), ", ").replace(Regex("…|\\.\\.\\."), ".").replace(Regex("[()\\[\\]{}]"), ", ")
        if (title || s.length > 6 && s.none { it.isLowerCase() } && s.any { it.isUpperCase() }) if (s.none { it.isLowerCase() }) s = s.split(' ').joinToString(" ") { w -> if (roman(w.trim('.', ',', ':')) != null && w.length < 6) w else w.lowercase().replaceFirstChar { it.uppercase() } }
        s = s.replace(Regex("(?i)\\b(chapter|book|part|volume|act|scene|canto|stave|chapitre|livre|partie|tome|capítulo|libro|parte|capitolo|kapitel|buch|teil|louis|henry|george|charles|edward|james|william|richard|elizabeth|mary|pius)\\s+([IVXLC]+)\\b")) { m -> roman(m.groupValues[2])?.let { "${m.groupValues[1]} $it" } ?: m.value }
        roman(s.trim().trimEnd('.'))?.let { if (title || raw.trim().length < 7 && raw.trim().trimEnd('.') != "I") s = "$it." }
        s = when (lang) { "en" -> english(s); "ur" -> Urdu.words(s); else -> s.replace(Regex("(?<=\\d)[,.\u202F](?=\\d{3}(\\D|$))"), "") }
        s = s.replace(Regex("\\s+"), " ").replace(Regex("\\s+(?=[,.;:!?،۔؟])"), "").replace(Regex("([,;:،])[,;:،\\s]*(?=[,.;:!?،۔؟])"), "").replace(Regex("^[\\s,.;:،-]+"), "").trim()
        if (s.none { it.isLetterOrDigit() }) return ""
        return if (s.last() in ".!?,;:…۔؟।。！？،") s else s + (if (lang == "ur") "۔" else if (lang == "hi") "।" else if (lang == "ja" || lang == "zh") "。" else ".")
    }

    private fun roman(s: String): Int? {
        if (s.isEmpty() || !Regex("M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})").matches(s)) return null
        val v = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000); var n = 0; s.forEachIndexed { i, c -> val x = v.getValue(c); n += if (i + 1 < s.length && v.getValue(s[i + 1]) > x) -x else x }; return n
    }

    private val TITLES = listOf("Mr" to "Mister", "Mrs" to "Missus", "Dr" to "Doctor", "Prof" to "Professor", "Capt" to "Captain", "Col" to "Colonel", "Gen" to "General", "Lieut" to "Lieutenant", "Lt" to "Lieutenant", "Rev" to "Reverend", "Sgt" to "Sergeant", "Messrs" to "Messers", "Hon" to "Honourable")
    private fun english(t: String): String {
        var s = t; for ((a, b) in TITLES) s = s.replace(Regex("\\b$a\\.(?=\\s)"), b)
        s = s.replace(Regex("\\bSt\\.(?=\\s\\p{Lu})"), "Saint").replace(Regex("\\bNo\\.(?=\\s\\d)"), "Number").replace("&c.", "et cetera").replace(Regex("\\betc\\."), "et cetera").replace(Regex("\\be\\.g\\."), "for example").replace(Regex("\\bi\\.e\\."), "that is").replace(Regex("\\bvs\\."), "versus").replace(Regex("\\s&\\s"), " and ")
        s = s.replace(Regex("([$£€])\\s?(\\d[\\d,]*)(?:\\.(\\d\\d))?(?!\\d)")) { m -> val n = m.groupValues[2].replace(",", ""); val c = m.groupValues[3]; val one = n == "1"
            val (big, small) = when (m.groupValues[1]) { "$" -> (if (one) "dollar" else "dollars") to "cents"; "£" -> (if (one) "pound" else "pounds") to "pence"; else -> (if (one) "euro" else "euros") to "cents" }
            (n.toLongOrNull()?.let(::number) ?: n) + " " + big + if (c.isNotEmpty() && c != "00") " and " + number(c.toLong()) + " " + small else "" }
        s = s.replace(Regex("\\b\\d{1,3}(,\\d{3})+\\b")) { number(it.value.replace(",", "").toLong()) }.replace(Regex("(\\d)\\s?%"), "$1 percent")
        return s
    }

    private val ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' '); private val TENS = "x x twenty thirty forty fifty sixty seventy eighty ninety".split(' ')
    fun number(n: Long): String = when {
        n < 20 -> ONES[n.toInt()]
        n < 100 -> TENS[(n / 10).toInt()] + if (n % 10 > 0) "-" + ONES[(n % 10).toInt()] else ""
        n < 1000 -> ONES[(n / 100).toInt()] + " hundred" + if (n % 100 > 0) " and " + number(n % 100) else ""
        n < 1_000_000 -> number(n / 1000) + " thousand" + if (n % 1000 > 0) (if (n % 1000 < 100) " and " else " ") + number(n % 1000) else ""
        n < 1_000_000_000 -> number(n / 1_000_000) + " million" + if (n % 1_000_000 > 0) " " + number(n % 1_000_000) else ""
        else -> number(n / 1_000_000_000) + " billion" + if (n % 1_000_000_000 > 0) " " + number(n % 1_000_000_000) else ""
    }
}

/** The Urdu voices know letters only, so numbers are written out for them. */
private object Urdu {
    private val TO_99 = ("صفر ایک دو تین چار پانچ چھ سات آٹھ نو دس گیارہ بارہ تیرہ چودہ پندرہ سولہ سترہ اٹھارہ انیس بیس اکیس بائیس تئیس چوبیس پچیس چھبیس ستائیس اٹھائیس انتیس تیس اکتیس بتیس تینتیس چونتیس پینتیس چھتیس سینتیس اڑتیس انتالیس چالیس اکتالیس بیالیس تینتالیس چوالیس پینتالیس چھیالیس سینتالیس اڑتالیس انچاس " +
        "پچاس اکیاون باون ترپن چون پچپن چھپن ستاون اٹھاون انسٹھ ساٹھ اکسٹھ باسٹھ ترسٹھ چونسٹھ پینسٹھ چھیاسٹھ سڑسٹھ اڑسٹھ انہتر ستر اکہتر بہتر تہتر چوہتر پچہتر چھہتر ستتر اٹھہتر اناسی اسی اکیاسی بیاسی تراسی چوراسی پچاسی چھیاسی ستاسی اٹھاسی نواسی نوے اکیانوے بانوے ترانوے چورانوے پچانوے چھیانوے ستانوے اٹھانوے ننانوے").split(' ')
    fun number(n: Long): String = listOf(10_000_000L to "کروڑ", 100_000L to "لاکھ", 1000L to "ہزار", 100L to "سو").firstOrNull { n >= it.first }?.let { (k, w) -> number(n / k) + " " + w + if (n % k > 0) " " + number(n % k) else "" } ?: TO_99[n.toInt()]
    fun words(s: String): String {
        val plain = s.map { c -> if (c in '۰'..'۹') '0' + (c - '۰') else if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("").replace(Regex("(?<=\\d),(?=\\d{2,3})"), "").replace('ي', 'ی').replace('ك', 'ک').replace('ه', 'ہ')
        return plain.replace(Regex("\\d+")) { m -> m.value.toLongOrNull()?.takeIf { it < 1_000_000_000 }?.let(::number) ?: "" }
    }
}
