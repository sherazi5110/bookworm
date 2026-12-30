package app.bookworm.voice

/** The English of old books and of poems, as it is to be said: shortened words, old letters and old spellings; and verse read by its sense, not by its lines. */
object Olde {
    /** Words that begin with an apostrophe of their own, which is not a quotation mark. */
    const val KEPT = "tis|twas|twere|twill|twould|twixt|tween|gainst|mongst|neath|gan|scape|em"
    private val NOT = setOf("i", "he", "she", "it", "we", "you", "ye", "they", "who", "that", "there", "here", "what", "how", "where", "when", "why", "this", "these", "those", "one", "thou", "everyone", "everybody", "somebody", "someone", "nobody", "anyone", "anybody", "everything", "something", "nothing", "which", "now", "not", "mother", "father")
    private val WORDS = mapOf("cou'd" to "could", "wou'd" to "would", "shou'd" to "should", "ev'n" to "even", "e'en" to "even", "mem'ry" to "memory", "giv'n" to "given", "hist'ry" to "history", "mis'ry" to "misery", "vict'ry" to "victory", "ay" to "aye", "shew" to "show", "shews" to "shows", "shewed" to "showed", "shewn" to "shown", "shewing" to "showing", "to-day" to "today", "to-morrow" to "tomorrow", "to-night" to "tonight",
        // how it was printed four hundred years ago
        "haue" to "have", "hauing" to "having", "loue" to "love", "loues" to "loves", "louely" to "lovely", "euer" to "ever", "neuer" to "never", "euery" to "every", "euen" to "even", "euill" to "evil", "ouer" to "over", "giue" to "give", "giues" to "gives", "liue" to "live", "liues" to "lives", "leaue" to "leave", "moue" to "move", "proue" to "prove", "aboue" to "above", "heauen" to "heaven", "heauens" to "heavens", "graue" to "grave", "braue" to "brave", "saue" to "save", "vaine" to "vain", "seruant" to "servant", "deuil" to "devil", "deuill" to "devil", "siluer" to "silver", "riuer" to "river",
        "vpon" to "upon", "vnto" to "unto", "vp" to "up", "vs" to "us", "vse" to "use", "vnder" to "under", "vntill" to "until", "vnlesse" to "unless", "iustice" to "justice", "ioy" to "joy", "iudge" to "judge", "maiestie" to "majesty", "selfe" to "self", "himselfe" to "himself", "goe" to "go", "heere" to "here", "onely" to "only", "owne" to "own", "speake" to "speak", "beleeue" to "believe", "finde" to "find", "minde" to "mind", "kinde" to "kind", "hee" to "he", "shee" to "she", "sweete" to "sweet", "olde" to "old", "eies" to "eyes", "sunne" to "sun", "farre" to "far", "warre" to "war")

    /** [t] with straight apostrophes; what has no old word in it comes back as it is. */
    fun words(t: String): String {
        var s = t; if (s.any { it in "ſþÞðÐæÆ" }) s = s.replace('ſ', 's').replace("þ", "th").replace("ð", "th").replace("Þ", "Th").replace("Ð", "Th").replace("æ", "ae").replace("Æ", "Ae")
        if ('\'' in s) {
            s = s.replace(Regex("\\b([IiOo])' ?th'?(?=\\s)")) { (if (it.groupValues[1].lowercase() == "i") "in" else "of").like(it.value) + " the" }.replace(Regex("\\b([IiOo])' the\\b")) { (if (it.groupValues[1].lowercase() == "i") "in" else "of").like(it.value) + " the" }.replace(Regex("\\b([Tt])h'(?=\\s?\\p{L})"), "$1he ").replace("the  ", "the ").replace("The  ", "The ")
            // lov'd, deny'd, know'st
            s = s.replace(Regex("(?<![\\p{L}'])(\\p{L}{2,})'d\\b")) { m -> val w = m.groupValues[1]; val low = w.lowercase(); if (low in NOT || low + "'d" in WORDS) m.value else if (low.last() == 'y' && low[low.length - 2] !in "aeiou") w.dropLast(1) + "ied" else if (low.last() == 'e') w + "d" else w + "ed" }
            s = s.replace(Regex("(\\p{L}{2,})'st\\b"), "$1st")
            // pow'r, heav'n, wand'ring, ev'ry
            s = s.replace(Regex("(\\p{L}{2,})'r(s?)\\b")) { m -> if (m.groupValues[1].lowercase().last() == 'w') m.groupValues[1] + "er" + m.groupValues[2] else m.value }
            s = s.replace(Regex("(\\p{L}{2,}[vwlskzt])'n(s?)\\b")) { m -> if (m.value.lowercase().removeSuffix("s") in WORDS) m.value else m.groupValues[1] + "en" + m.groupValues[2] }
            s = s.replace(Regex("(?<![\\p{L}'])(\\p{Ll}{2,}|\\p{Lu}\\p{Ll}+)'([rnl])(?=(ing|y|ous|al|est|ed|ance|ant)(?:s|ly)?\\b)")) { m -> if ((m.groupValues[1] + "'" + m.groupValues[2] + m.groupValues[3]).lowercase() in WORDS) m.value else m.groupValues[1] + "e" + m.groupValues[2] }
        }
        return s.replace(WORD) { m -> val w = WORDS[m.value.lowercase()]; if (w == null || m.value.length < 3 && m.value.all { it.isUpperCase() } || m.value.lowercase() == "vs" && s.getOrNull(m.range.last + 1) == '.') m.value else w.like(m.value) }
    }
    private val WORD = Regex("(?<![\\p{L}'])\\p{L}+(?:['-]\\p{L}+)?(?![\\p{L}'])")
    private fun String.like(o: String) = if (o[0].isUpperCase()) replaceFirstChar { it.uppercase() } else this

    // ---- verse ----
    /** Lines of English verse said in one breath: from line [from] to line [to], and how. */
    class Breath(val from: Int, val to: Int, val verse: Verse)
    private const val STOPS = ".!?"; private const val CLOSE = "\"”’')"
    private fun end(l: String) = l.trimEnd().trimEnd(*CLOSE.toCharArray()).lastOrNull() ?: ' '

    /** The verse in [lines]: at least four short lines, one under another, that begin with capitals and do not all end where a sentence does. */
    fun verse(lines: List<String>): List<Breath> {
        val out = ArrayList<Breath>(); var i = 0; var poem = false
        fun fits(l: String): Boolean { val t = l.trim(); return t.length in 8..76 && t.count { it == ' ' } in 1..13 && !end(t).isDigit() }
        while (i < lines.size) {
            if (!fits(lines[i])) { i++; continue }
            var j = i; while (j < lines.size && fits(lines[j])) j++
            val l = lines.subList(i, j); val n = l.size.toFloat(); val open = l.count { end(it) !in STOPS } / n; val marks = l.count { end(it).let { c -> !c.isLetter() && c != ' ' } } / n; val high = l.count { x -> x.firstOrNull { it.isLetter() }?.isUpperCase() == true } / n; val words = l.sumOf { x -> x.trim().count { it == ' ' } + 1 } / n
            if (n >= (if (poem) 2 else 4) && open >= (if (n < 4) .3f else .4f) && marks >= .15f && high >= .8f && words >= 3.4f) {
                poem = true; var a = i
                for (k in i until j) { val c = end(lines[k]); val long = (a..minOf(k + 1, j - 1)).sumOf { lines[it].length } > 150
                    // where a line runs on, so does the voice
                    if (k < j - 1 && (c.isLetter() || c == ',' && k - a < 1) && !long) continue
                    val last = k == j - 1; out += Breath(a, k, Verse(c !in STOPS && !last, last, PACE)); a = k + 1 }
            }
            i = maxOf(j, i + 1)
        }
        return out
    }
    private const val PACE = .92f
    /** The silence after it: a little at a line that leaves its thought open, more where it closes, most after a stanza. */
    fun rest(v: Verse, text: String) = when { v.last -> 1.5f; end(text) in STOPS -> .75f; end(text) in ";:" -> .5f; end(text).isLetter() -> .16f; else -> .3f }
}
