package app.bookworm.voice

import java.text.Normalizer

/** What a page or chapter is for. Only [Body] is always read aloud. */
enum class Sort { Body, /** The cover, the title page, the publisher's page. */ Front, /** Contents and index. */ Lists, /** Forewords, introductions, thanks. */ Before }

/** Tells the text of a book from what is only printed around it. */
object Sift {
    /** Letters alone, without vowel signs, so that two printings of one title are alike even where one was seen badly. */
    fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKD).lowercase().filter { it.isLetter() }.map { when (it) { 'ي', 'ى' -> 'ی'; 'ك' -> 'ک'; 'ه', 'ة', 'ۃ' -> 'ہ'; else -> it } }.joinToString("")

    /** How much of two short texts is the same, from 0 to 1. */
    fun alike(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f; var d = IntArray(b.length + 1) { it }
        for (i in a.indices) { val e = IntArray(b.length + 1); e[0] = i + 1; for (j in b.indices) e[j + 1] = minOf(d[j + 1] + 1, e[j] + 1, d[j] + if (a[i] == b[j]) 0 else 1); d = e }
        return 1f - d[b.length] / maxOf(a.length, b.length).toFloat()
    }

    private class Row(val text: String, val top: Float, val foot: Float, val left: Float, val right: Float, val block: Int) { val high get() = foot - top; val key = plain(text); val number = text.any { it.isDigit() } && text.count { it.isLetter() } < 3 }
    private fun rows(l: Map<Int, List<Word>>) = l.mapValues { (_, w) -> Row(w.joinToString(" ") { it.text }, w.minOf { it.box.top }, w.maxOf { it.box.bottom }, w.minOf { it.box.left }, w.maxOf { it.box.right }, w[0].block) }

    /** The short lines at the very top and foot of a page: where a running title would be. */
    fun edges(words: List<Word>): List<String> = rows(words.filter { it.text.isNotBlank() }.groupBy { it.line }).values.filter { (it.foot < TOP || it.top > FOOT) && it.text.length < 70 && it.key.length > 2 }.map { it.key }

    /**
     * The lines of a page that are not part of its text: page numbers, and the title of the book or chapter. They are known by standing
     * at the edge and being either a bare number, much smaller than the text, or the same as on a neighbouring page ([twins]).
     */
    fun around(lines: Map<Int, List<Word>>, twins: Collection<String>): Set<Int> {
        if (lines.isEmpty()) return emptySet(); val r = rows(lines); val keys = lines.keys.toList(); val usual = r.values.map { it.high }.sorted().let { it[it.size / 2] }; val out = HashSet<Int>()
        fun extra(x: Row, next: Row?) = x.number || x.key.length > 2 && x.text.length < 70 && twins.any { alike(it, x.key) > if (minOf(it.length, x.key.length) < 6) .59f else .66f } || r.size > 5 && x.text.length < 44 && x.high < usual * .64f && (next == null || x.right - x.left < .45f)
        for (k in keys) { val x = r.getValue(k); if (x.foot > TOP) break; if (extra(x, null)) out += k else break }
        for (k in keys.asReversed()) { val x = r.getValue(k); if (x.top < FOOT || k in out) break; val over = keys.getOrNull(keys.indexOf(k) - 1)?.let(r::getValue)
            // the last word of a paragraph is small and alone too, but it belongs to the lines above it
            if (extra(x, null) && (over == null || over.block != x.block || x.number || twins.any { alike(it, x.key) > .66f })) out += k else break }
        // a tiny scrap between the title and its number, which the eye took for something else
        val head = keys.takeWhile { r.getValue(it).foot < TOP }; if (out.isNotEmpty()) for (k in head) if (r.getValue(k).let { it.high < usual * .5f && it.text.length < 6 }) out += k
        return out
    }
    /** Whether a line is set larger than the text: then it is a heading, wherever it stands. */
    fun heading(lines: Map<Int, List<Word>>, k: Int): Boolean { val r = rows(lines); val x = r.getValue(k); return !x.number && x.text.none { it.isDigit() } && x.high > r.values.map { it.high }.sorted().let { it[it.size / 2] } * 1.12f }
    private const val TOP = .118f; private const val FOOT = .875f

    // ---- what a page is for ----
    private val LISTS = listOf("contents", "table of contents", "index", "list of illustrations", "sommaire", "table des matières", "índice", "indice", "inhalt", "inhaltsverzeichnis", "sumário", "içindekiler", "содержание", "оглавление", "فہرست", "فهرست", "ترتیب", "المحتويات", "الفهرس", "फ़हरिस्त", "विषय सूची", "目次", "目录").map(::plain)
    private val BEFORE = listOf("introduction", "preface", "foreword", "acknowledgements", "acknowledgments", "dedication", "prefatory note", "note on the text", "about the author", "préface", "avant-propos", "prólogo del editor", "prefacio", "prefazione", "introduzione", "introducción", "introdução", "vorwort", "einleitung", "предисловие", "введение", "پیش لفظ", "دیباچہ", "دیباچه", "مقدمہ", "مقدمه", "تعارف", "پیش گفتار", "پیشگفتار", "حرف آغاز", "عرض ناشر", "انتساب", "تمہید", "مقدمة", "تمهيد", "भूमिका", "प्रस्तावना", "前言", "序言", "はじめに").map(::plain)
    private val TITLES = listOf("copyright", "title page", "cover", "imprint", "colophon", "also by", "half title", "project gutenberg").map(::plain)
    private val SURE = Regex("(?i)\\bisbn|copyright|©|all rights reserved|tous droits réservés|alle rechte vorbehalten|جملہ حقوق|مجلس مشاورت|حقوق محفوظ|جميع الحقوق")
    private val HINTS = listOf("published by", "publisher", "printed", "edition", "press", "first published", "اشاعت", "ناشر", "مطبع", "طبع", "قیمت", "رُوپے", "روپے", "پبلشر", "پبلی کیشنز", "اکادمی", "اکیڈمی", "لاہور", "لاہو", "کراچی", "دہلی", "اسلام آباد", "پریس", "تهران", "چاپ", "انتشارات", "دار النشر", "بيروت", "القاهرة")

    /** From the name of a chapter and how it begins. */
    fun chapter(name: String, text: String, part: Int, of: Int): Sort {
        val k = plain(name.ifBlank { text.trimStart().substringBefore('\n').take(60) }); fun of(l: List<String>) = l.any { k == it || it.length > 5 && k.startsWith(it) && k.length < it.length + 14 }
        val early = part < maxOf(6, of / 5); val late = part >= of - maxOf(3, of / 12)
        return if ((early || late) && of(LISTS)) Sort.Lists else if (early && of(BEFORE)) Sort.Before else if (early && part < 8 && text.length < 2500 && (of(TITLES) || SURE.containsMatchIn(text) || text.length < 160 && of > 6)) Sort.Front else Sort.Body
    }

    /** From what stands on a page. [text] is without the page number and the running title. */
    fun page(text: String, part: Int, of: Int): Sort {
        val early = part < minOf(40, maxOf(10, of / 8)).coerceAtMost(of / 2); val late = of > 40 && part >= of - minOf(20, of / 20); if (!early && !late) return Sort.Body
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }; if (lines.isEmpty()) return Sort.Body; val letters = text.count { it.isLetter() }
        fun number(s: String) = s.any { it.isDigit() } && s.count { it.isLetter() } < 2 && s.length < 9
        val numbers = lines.count { l -> number(l) || l.length > 6 && (number(l.substringAfterLast(' ')) || number(l.substringBefore(' '))) && l.count { it.isDigit() } < 5 }
        val named = lines.take(3).any { l -> val k = plain(l); LISTS.any { k == it || k.startsWith(it) && k.length < it.length + 10 } }
        // under "Contents" nearly every line has a number; without that heading it takes more of them
        if (named && numbers >= 2 || numbers >= 5 && numbers >= lines.size * .42f && letters < 1800) return Sort.Lists
        if (!early) return Sort.Body
        val hints = HINTS.count { it in text.lowercase() }
        if (letters < 900 && SURE.containsMatchIn(text) || letters < 330 && hints >= 2 || part < 6 && letters < 95) return Sort.Front
        return Sort.Body
    }
}
