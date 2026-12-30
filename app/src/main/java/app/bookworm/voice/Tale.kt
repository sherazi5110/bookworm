package app.bookworm.voice

import android.content.Context
import android.graphics.RectF
import app.bookworm.data.Book
import app.bookworm.data.Chapter
import app.bookworm.data.Format
import java.io.Closeable
import java.io.File

/** A part of a book to be told. [title] letters at the start are a heading; the first [skip] letters were already said with the part before. */
class Telling(val text: String, val title: Int = 0, val skip: Int = 0)

/** A book as the narrator sees it: parts of text, one after the other. Positions are those the reader keeps its place with. */
abstract class Tale(val book: Book) : Closeable {
    abstract val parts: Int
    /** Which part a place is in, and how far into it. */
    abstract fun find(position: Int): Pair<Int, Int>
    abstract fun place(part: Int, at: Int): Int
    /** How much of the book is behind this point, from 0 to 1. */
    abstract fun done(part: Int, at: Int): Float
    abstract fun text(part: Int): Telling
    /** Some of the text, to tell the language and the mood by. */
    abstract fun sample(): String
    /** Where words stand on pages that are drawn: page number and box, in parts of the page. */
    open fun boxes(part: Int, from: Int, to: Int): List<Pair<Int, RectF>> = emptyList()
    /** Its pages are pictures, with no words in the file to tell the language by. */
    open val pictures: Boolean get() = false
    /** The reader has put a finger on a word of [part]: where that is in its text. */
    open fun near(part: Int, at: Int) = at
    /** Leave out page numbers and running titles. */
    open var bare = true
    /** What a part is for. */
    open fun sort(part: Int): Sort = Sort.Body
    /** Who says what stands at [at]; only comics know. */
    open fun role(part: Int, at: Int) = NARRATOR
    open val cast: Cast? get() = null
    /** The names of the parts, if they have any. */
    open val names: List<String> get() = emptyList()
    /** The language to look for in pages that are pictures. */
    var lang = "en"
    override fun close() {}
}

/** A book of chapters. */
class TextTale(book: Book, private val chapters: List<Chapter>) : Tale(book) {
    private val texts = chapters.map { if (it.title.isEmpty()) it.body else it.title + "\n" + it.body }
    private val starts = IntArray(texts.size + 1).also { s -> texts.forEachIndexed { i, t -> s[i + 1] = s[i] + t.length + 1 } }
    override val parts get() = texts.size
    override fun find(position: Int): Pair<Int, Int> { val i = starts.indexOfLast { it <= position }.coerceIn(0, (parts - 1).coerceAtLeast(0)); return i to (position - starts[i]).coerceAtLeast(0) }
    override fun place(part: Int, at: Int) = starts[part] + at
    override fun done(part: Int, at: Int) = (starts[part] + at).toFloat() / starts.last().coerceAtLeast(1)
    override fun text(part: Int) = Telling(texts[part], chapters[part].title.length)
    override fun sort(part: Int) = Sift.chapter(chapters[part].title, texts[part], part, parts)
    override val names get() = chapters.map { it.title.ifBlank { it.body.trimStart().substringBefore('\n').take(48) } }
    // the middle of a book says more about it than its title page
    override fun sample() = (texts.drop(texts.size / 10).take(3) + texts.drop(texts.size / 2).take(2)).joinToString(" ") { it.take(8000) }
}

/** A book of drawn pages: PDFs and comics. A sentence that runs over the page is said whole, with the page it starts on. */
class PageTale(context: Context, book: Book) : Tale(book) {
    private val print = Print(context, book)
    override val parts get() = print.count
    override fun find(position: Int) = position.coerceIn(0, (parts - 1).coerceAtLeast(0)) to 0
    override fun place(part: Int, at: Int) = part
    override fun done(part: Int, at: Int) = part.toFloat() / parts.coerceAtLeast(1)
    private fun own(page: Int) = print.told(page, lang, bare).text
    override fun sort(part: Int) = Sift.page(own(part), part, parts)
    override fun near(part: Int, at: Int) = print.near(part, lang, bare, at)

    private fun open(t: String) = t.isNotEmpty() && t.trimEnd().last().let { it.isLetterOrDigit() || it in ",;:-—–،؛" }
    /** How much of a page belongs to a sentence begun on the page before it. */
    private fun head(page: Int): Int {
        if (page !in 1 until parts || !open(own(page - 1)) || Recital.of(own(page - 1).split('\n')).last() != null) return 0; val t = own(page); val end = t.indexOf('\n').let { if (it < 0) t.length else it }.coerceAtMost(400)
        if (t.isEmpty() || t.first().isUpperCase() && own(page - 1).trimEnd().last() !in ",;") return 0
        for (i in 0 until end) if (t[i] in ".!?۔؟।。！？" && (i + 1 >= t.length || t[i + 1].isWhitespace() || t[i + 1] in "\"'”’»")) return (i + 1).let { var j = it; while (j < t.length && t[j] in "\"'”’»") j++; j }
        return 0
    }
    override fun text(part: Int): Telling { val t = own(part); val n = head(part + 1); return Telling(if (n > 0) t.trimEnd().removeSuffix("-") + " " + own(part + 1).substring(0, n) else t, 0, head(part)) }
    override fun sample() = listOf(parts / 3, parts / 3 + 1, parts / 2, parts / 2 + 1, 1, 0).filter { it in 0 until parts }.distinct().joinToString(" ") { print.own(it) }
    override val pictures by lazy { sample().count { it.isLetter() } < 60 }
    override fun boxes(part: Int, from: Int, to: Int): List<Pair<Int, RectF>> {
        val size = own(part).trimEnd().removeSuffix("-").length; val out = print.told(part, lang, bare).boxes(from, to).map { part to it }
        return if (to > size + 1 && part + 1 < parts) out + print.told(part + 1, lang, bare).boxes((from - size - 1).coerceAtLeast(0), to - size - 1).map { part + 1 to it } else out
    }
    override fun close() = print.close()
}

fun tale(context: Context, book: Book): Tale = if (book.format == Format.CBZ) ComicTale(context, book) { n -> File(context.filesDir, "voices/comic/$n").takeIf { it.isFile } } else if (book.format == Format.PDF) PageTale(context, book) else TextTale(book, app.bookworm.reader.Shelved.text(context, book))
