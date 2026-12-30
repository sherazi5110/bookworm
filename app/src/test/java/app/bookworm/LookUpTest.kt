package app.bookworm

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** A catalogue of one shelf: answers in the shape the three real ones give, for "Emma" and nothing else. */
fun answers(picture: ByteArray, asked: MutableList<String> = ArrayList()): (String) -> ByteArray = { url ->
    synchronized(asked) { asked += url }; val emma = Regex("emma|9780141439587", RegexOption.IGNORE_CASE).containsMatchIn(url)
    when {
        "covers.openlibrary.org" in url || "archive.org/services/img" in url || "frontcover" in url || "books/content" in url -> picture
        "/works/OL66554W/editions" in url -> """{"entries":[{"covers":[111,222]},{"covers":[222,-1]},{}]}""".toByteArray()
        "/works/OL66554W.json" in url -> """{"description":{"type":"/type/text","value":"Emma Woodhouse is clever, rich and single, and she likes to arrange the lives of other people. Nothing goes as she has planned, least of all with Mr Knightley.\r\n\r\n----------\r\nAlso in: [Works](https://openlibrary.org/works/1)"},"subjects":["Courtship","England","Large type books"]}""".toByteArray()
        "openlibrary.org/search.json" in url -> (if (emma) """{"docs":[{"key":"/works/OL66554W","title":"Emma","author_name":["Jane Austen"],"first_publish_year":1815,"publisher":["John Murray","Penguin"],"isbn":["9780141439587"],"cover_i":9278312,"language":["eng"],"subject":["Courtship","Matchmaking","Young women"]},{"key":"/works/OL2W","title":"Emma Brown","author_name":["Clare Boylan"],"first_publish_year":2003}]}""" else """{"docs":[]}""").toByteArray()
        "googleapis.com" in url -> (if (emma) """{"items":[{"id":"abc","volumeInfo":{"title":"Emma","authors":["Jane Austen"],"publisher":"Penguin","publishedDate":"2003-05-06","description":"<p>A <b>comedy</b> of manners.</p>","industryIdentifiers":[{"type":"ISBN_13","identifier":"9780141439587"}],"categories":["Fiction"],"language":"en","imageLinks":{"thumbnail":"http://books.google.com/books/content?id=abc&img=1&edge=curl"}}},{"id":"nothing"}]}""" else """{"totalItems":0}""").toByteArray()
        "archive.org/advancedsearch" in url -> (if (emma) """{"response":{"docs":[{"identifier":"emma00aust","title":"Emma","creator":["Austen, Jane, 1775-1817"],"year":1896,"publisher":"Macmillan","description":["An old edition."],"language":"eng","subject":"Fiction;Love"}]}}""" else """{"response":{"docs":[]}}""").toByteArray()
        else -> throw IOException("no such page $url")
    }
}

@RunWith(AndroidJUnit4::class)
class LookUpTest {
    private val app = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun `books find their section`() {
        fun s(t: String, a: String = "", subjects: List<String> = emptyList(), about: String = "", text: String = "", rtl: Boolean = false) = Sorter.section(t, a, Facts(subjects = subjects, about = about), text, Format.EPUB, rtl)
        for ((want, got) in listOf(
            "Plays" to s("The Complete Works of William Shakespeare", "William Shakespeare"), "Plays" to s("The Complete Works of William Shakespeare"), "Art" to s("Gottfried Bammes Der Nackte Mensch"), "Art" to s("Stonehouses Anatomy Note", "", listOf("Anatomy, Artistic", "Figure drawing")), "Art" to s("Stonehouses Anatomy Note"),
            "Eastern" to s("kulliyat e Iqbal", rtl = true), "Eastern" to s("بانگ درا"), "Novels" to s("Emma", "Jane Austen", listOf("Fiction", "Young women", "England")), "Mystery" to s("The Hound of the Baskervilles", "Arthur Conan Doyle", listOf("Fiction", "Detective and mystery stories")), "Mystery" to s("The Murder at the Vicarage"),
            "Adventure" to s("Treasure Island", "Robert Louis Stevenson", listOf("Fiction", "Pirates", "Adventure stories")), "Fantasy" to s("The War of the Worlds", "H. G. Wells", listOf("Science fiction", "Fiction")), "Children’s" to s("The Tale of Peter Rabbit", "Beatrix Potter", listOf("Juvenile fiction", "Rabbits")), "Science" to s("On the Origin of Species", "Charles Darwin", listOf("Evolution (Biology)")), "Science" to s("Linear Algebra Done Right"),
            "Ideas" to s("Meditations", "Marcus Aurelius"), "Ideas" to s("Thinking, Fast and Slow", "Daniel Kahneman", listOf("Psychology", "Decision making")), "History" to s("The History of the Decline and Fall of the Roman Empire", "Edward Gibbon"), "Biography" to s("Steve Jobs", "Walter Isaacson", listOf("Biography", "Computer engineers")), "Poetry" to s("Leaves of Grass", "Walt Whitman"), "Fantasy" to s("Dracula", "Bram Stoker", listOf("Horror", "Vampires", "Fiction")),
            null to s("scan0001"), null to s("Notes", text = "Some plain words about nothing at all. ".repeat(40)),
            "Novels" to s("Untitled 7", text = "“Where are you going?” she said. He stopped by the door and looked at her. “Home,” he replied. The rain had not ended. ".repeat(30)))) assertEquals(want, got)
    }

    @Test fun `file names are taken apart`() {
        fun t(f: String, title: String, author: String, isbn: String = "") { val c = Clues.name(f); assertEquals(f, title to author, c.title to c.author); assertEquals(f, isbn, c.isbn) }
        t("Emma", "Emma", ""); t("Emma - Jane Austen", "Emma", "Jane Austen"); t("Emma_-_Jane_Austen_(1815)", "Emma", "Jane Austen"); t("The Great Gatsby by F. Scott Fitzgerald", "The Great Gatsby", "F. Scott Fitzgerald")
        t("Emma (Jane Austen) (z-lib.org)", "Emma", "Jane Austen"); t("Emma (Penguin Classics) - Jane Austen [epub]", "Emma", "Jane Austen"); t("9780141439587 Emma", "Emma", "", "9780141439587"); t("wuthering.heights", "wuthering heights", "")
        val other = Clues.name("Jane Austen - Emma").other; assertEquals("Emma" to "Jane Austen", other)
        assertEquals("9780141439587", Clues.isbn("ISBN 978-0-14-143958-7")); assertEquals("", Clues.isbn("ISBN 978-0-14-143958-8")); assertEquals("0141439580", Clues.isbn("ISBN 0-14-143958-0")); assertEquals("a telephone number is no ISBN", "", Clues.isbn("call 0141439580"))
    }

    @Test fun `a book is found in all three catalogues and becomes one`() = runBlocking {
        val asked = ArrayList<String>(); val c = Catalogue(answers(ByteArray(900), asked)); val l = c.search(Clue("Emma", "Jane Austen", "")); val m = l.first()
        assertEquals("Emma" to "Jane Austen", m.facts.title to m.facts.author); assertTrue("${m.score}", m.score >= .9f); assertEquals("one book, not three", 1, l.count { it.facts.title == "Emma" }); assertTrue("the other book comes after it", l.drop(1).all { it.score < m.score })
        assertTrue(m.art.size >= 2); val all = c.more(m); assertTrue(all.art.any { "111" in it.small }); assertEquals(all.art.size, all.art.distinct().size); assertFalse(all.facts.about, "<" in all.facts.about || "----" in all.facts.about); assertTrue(all.facts.about.isNotEmpty())
        // nothing but the title and the author is told to anybody
        for (u in asked) assertTrue(u, u.startsWith("https://")); assertTrue(asked.none { "scan" in it })
        assertTrue(c.search(Clue("Zzyzx Road Atlas", "", "")).isEmpty()); assertTrue("an ISBN is as good as certain", c.search(Clue("", "", "9780141439587")).first().score >= 1.2f)
    }

    @Test fun `one catalogue that is down does not matter, all of them do`() = runBlocking {
        val a = answers(ByteArray(900)); assertEquals("Emma", Catalogue { u -> if ("openlibrary" in u || "google" in u) throw IOException("down") else a(u) }.search(Clue("Emma", "Jane Austen", "")).first().facts.title)
        try { Catalogue { throw IOException("down") }.search(Clue("Emma", "", "")); fail("it must say that it is offline") } catch (_: Catalogue.Offline) {}
    }

    @Test fun `notes of uploaders are left out`() = runBlocking {
        fun told(by: String, about: String) = runBlocking { Catalogue { u -> if ("advancedsearch" in u) """{"response":{"docs":[{"identifier":"e","title":"Emma","creator":"$by","description":"$about"}]}}""".toByteArray() else throw IOException("HTTP 404") }.search(Clue("Emma", "", "")).first().facts }
        told("Uploaded by somebody", "288 p. ; 19 cm").let { assertEquals("" to "", it.author to it.about) }; told("Austen, Jane, 1775-1817", "A comedy of manners.").let { assertEquals("Jane Austen" to "A comedy of manners.", it.author to it.about) }
    }

    @Test fun `a dropped line is tried again`() = runBlocking {
        val a = answers(ByteArray(900)); val once = java.util.Collections.synchronizedSet(HashSet<String>()); val c = Catalogue { u -> if (once.add(u)) throw IOException("reset") else a(u) }
        assertEquals("Open Library and Google Books", c.search(Clue("Emma", "Jane Austen", "")).first().facts.source)
    }

    /** The real catalogues: only when asked for, with REAL_BOOKS. */
    @Test fun `the real catalogues know these books`() = runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("REAL_BOOKS") != null); val c = Catalogue()
        for (n in listOf("Treasure Island - Robert Louis Stevenson", "wuthering_heights", "Kulliyat e Iqbal Urdu", "دیوان غالب", "Le Petit Prince - Saint-Exupery", "The Hobbit (z-lib.org)")) {
            val k = Clues.name(n); val l = c.search(k); val m = l.firstOrNull()?.let { c.more(it) }; val pic = m?.art?.firstOrNull()?.let { a -> (a.large + a.small).firstNotNullOfOrNull { c.picture(it) } }
            println("AWARD $n | $k | ${l.size} | ${m?.score} ${m?.facts} | covers ${m?.art?.size} first ${pic?.size}")
        }
    }

    @Test fun `an epub says who wrote it`() {
        val f = File(app.cacheDir, "e.epub"); java.util.zip.ZipOutputStream(f.outputStream()).use { z -> fun put(n: String, t: String) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path='a.opf'/></rootfiles></container>"); put("a.opf", "<package xmlns:dc='http://purl.org/dc/elements/1.1/'><metadata><dc:title>Emma</dc:title><dc:creator>Jane Austen</dc:creator><dc:identifier>urn:isbn:9780141439587</dc:identifier><dc:language>en</dc:language></metadata><manifest><item id='a' href='a.html'/></manifest><spine><itemref idref='a'/></spine></package>"); put("a.html", "<html><body><p>Emma Woodhouse, handsome, clever, and rich.</p></body></html>") }
        val c = Clues.of(app, Book("e", "download (3)", "", "Mine", 0, Format.EPUB, 10, 100, 150, filePath = f.path)); assertEquals("Emma", c.title); assertEquals("Jane Austen", c.author); assertEquals("9780141439587", c.isbn)
    }
}
