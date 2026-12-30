package app.bookworm.data

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.zip.ZipFile

/** What is known about a book besides its file. Empty means not known. */
data class Facts(
    val title: String = "", val author: String = "", val year: String = "", val publisher: String = "", val about: String = "",
    val subjects: List<String> = emptyList(), val language: String = "", val isbn: String = "", val source: String = "",
) {
    /** These, with the gaps filled from [o]. */
    fun or(o: Facts) = Facts(title.ifEmpty { o.title }, author.ifEmpty { o.author }, year.ifEmpty { o.year }, publisher.ifEmpty { o.publisher }, about.ifEmpty { o.about }, subjects.ifEmpty { o.subjects }, language.ifEmpty { o.language }, isbn.ifEmpty { o.isbn }, source.ifEmpty { o.source })
    fun json(): JSONObject = JSONObject().apply { for ((k, v) in listOf("title" to title, "author" to author, "year" to year, "publisher" to publisher, "about" to about, "language" to language, "isbn" to isbn, "source" to source)) if (v.isNotEmpty()) put(k, v); if (subjects.isNotEmpty()) put("subjects", JSONArray(subjects)) }

    companion object { fun parse(o: JSONObject) = Facts(o.optString("title"), o.optString("author"), o.optString("year"), o.optString("publisher"), o.optString("about"), o.optJSONArray("subjects").texts(), o.optString("language"), o.optString("isbn"), o.optString("source")) }
}

internal fun JSONArray?.texts(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { i -> opt(i)?.takeIf { it is String || it is Number }?.toString()?.trim()?.ifEmpty { null } }

/** What a book's own file says about it: enough to look it up. [other] is the title and author the other way round, for names like "Austen - Emma". */
class Clue(val title: String, val author: String, val isbn: String, val facts: Facts = Facts(), val other: Pair<String, String>? = null, /** Which part of which comic it is. */ val comic: Issue? = null)

object Clues {
    private val JUNK = Regex("(?i)\\b(z-?lib(rary)?(\\.(org|sk|io))?|1lib\\.\\w+|libgen(\\.\\w+)?|anna.?s archive|pdf ?drive(\\.com)?|www\\.\\S+|\\S+\\.(com|net|org|info)|e-?book|scan(ned)?|ocr|retail|epub|pdf|mobi|azw3|v\\d(\\.\\d+)?|final|copy|compressed|free download)\\b")
    private val NUMBER = Regex("(?<![\\d-])(97[89][- ]?(?:\\d[- ]?){9}\\d|(?:\\d[- ]?){9}[\\dXx])(?![\\d-])")
    private val YEAR = Regex("\\b(1[5-9]\\d\\d|20[0-3]\\d)\\b")

    /** The first ISBN in [s] whose check digit is right. Ten-digit ones count only [loose]ly or after the word itself, as any number might look like one. */
    fun isbn(s: String, loose: Boolean = false): String = NUMBER.findAll(s).firstNotNullOfOrNull { m ->
        val n = m.value.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase(); val said = loose || s.substring((m.range.first - 40).coerceAtLeast(0), m.range.first).contains("ISBN", true)
        val ok = if (n.length == 13) n.all { it.isDigit() } && n.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10 == 0
        else said && n.length == 10 && 'X' !in n.dropLast(1) && n.mapIndexed { i, c -> (10 - i) * if (c == 'X') 10 else c - '0' }.sum() % 11 == 0
        if (ok) n else null
    } ?: ""

    /** Takes a file's name apart. */
    fun name(file: String): Clue {
        val number = isbn(file, true); var s = file.replace('_', ' ').replace('+', ' '); if (' ' !in s.trim()) s = s.replace('.', ' ').replace(Regex("(?<=\\p{L})-(?=\\p{L})"), " ")
        if (number.isNotEmpty()) s = NUMBER.replace(s, " ")
        val year = Regex("[(\\[][^()\\[\\]]*?\\b(1[5-9]\\d\\d|20[0-3]\\d)\\b[^()\\[\\]]*[)\\]]").find(s)?.groupValues?.get(1) ?: ""
        val people = Regex("\\(([^()]*)\\)").findAll(s).map { it.groupValues[1].trim() }.firstOrNull { p -> p.any { it.isLetter() } && !JUNK.containsMatchIn(p) && !YEAR.containsMatchIn(p) && p.split(' ').size in 2..4 && !p.contains(Regex("(?i)edition|classics|press|publish|books|series|library|volume|vol\\.|series|book|part")) } ?: ""
        s = s.replace(Regex("\\([^()]*\\)|\\[[^\\[\\]]*]|\\{[^{}]*\\}"), " ").replace(JUNK, " ")
        val parts = s.split(Regex("\\s+(?:-{1,2}|–|—|\\|)\\s+|\\s{0,1}--\\s{0,1}")).map(::tidy).filter { p -> p.any { it.isLetter() } || YEAR.matches(p) }
        if (parts.isEmpty()) return Clue(tidy(file), "", number)
        val by = Regex("^(.{2,}?)\\s+by\\s+(\\p{Lu}.+)$").find(parts[0])
        val (t, a) = if (by != null) by.groupValues[1] to by.groupValues[2] else parts[0] to (people.ifEmpty { parts.getOrElse(1) { "" } })
        val author = a.takeIf { x -> x.none { it.isDigit() } && x.split(' ').size <= 6 } ?: ""
        return Clue(tidy(t), tidy(author), number, Facts(year = year.ifEmpty { parts.drop(1).firstNotNullOfOrNull { YEAR.find(it)?.value } ?: "" }), if (by == null && people.isEmpty() && author.isNotEmpty()) tidy(author) to tidy(t) else null)
    }
    private fun tidy(s: String) = s.replace(Regex("\\s+"), " ").trim(' ', '-', ',', ';', '.', '_', '–', '—', '|', '/')

    private val EMPTY = Regex("(?i)^(untitled.*|microsoft word.*|title|unknown|author|admin|user|administrator|owner|none|document\\d*|.*\\.(docx?|indd|qxd|tex|dvi|pdf|rtf|p65))$")
    private fun worth(s: String?) = s?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.length > 1 && !EMPTY.matches(it) && '\uFFFD' !in it } ?: ""

    /** Everything the file of [b] says. Slow: it may read some of its pages. */
    fun of(context: Context, b: Book): Clue {
        val file = File(b.filePath ?: return name(b.title)); var said = Facts(); var number = ""
        try {
            when (b.format) {
                Format.PDF -> { PDFBoxResourceLoader.init(context); PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly().also { it.tempDir = context.cacheDir }).use { d ->
                    val i = d.documentInformation; said = Facts(worth(i?.title), worth(i?.author), about = worth(i?.subject).takeIf { it.length > 60 } ?: "")
                    number = isbn(listOfNotNull(i?.title, i?.subject, i?.keywords).joinToString(" "))
                    // the page with the small print is near the front, or on the back
                    val last = d.numberOfPages; for (r in listOf(1..minOf(9, last), (last - 1).coerceAtLeast(10)..last)) if (number.isEmpty() && !r.isEmpty()) number = isbn(PDFTextStripper().also { it.startPage = r.first; it.endPage = r.last }.getText(d))
                } }
                Format.CBZ -> said = ZipFile(file).use(Comics::info) ?: said
                Format.EPUB -> { said = Importer.about(file); number = said.isbn }
                else -> {}
            }
            if (number.isEmpty() && b.format != Format.PDF && b.format != Format.CBZ) { val t = Importer.text(b); number = isbn(t.take(3).joinToString("\n") { it.body.take(6000) }).ifEmpty { isbn(t.takeLast(2).joinToString("\n") { it.body.takeLast(4000) }) } }
        } catch (_: Exception) {} catch (_: LinkageError) {} catch (_: OutOfMemoryError) {}
        val issue = Release.of(b.title, b.comic)?.takeIf { b.comic || it.sure }
        if (issue != null) { val i = if (said.title.isNotEmpty() && b.format == Format.CBZ) (Release.of(said.title, true) ?: issue).let { it.copy(year = said.year.ifEmpty { issue.year }) } else issue; return Clue(i.title, b.author.ifEmpty { if (b.format == Format.CBZ) said.author else "" }, number, said.copy(title = "", author = if (b.format == Format.CBZ) said.author else "", year = i.year, isbn = number), comic = i) }
        val n = name(b.title); val fromFile = said.title.isNotEmpty() && (b.format != Format.PDF || Catalogue.alike(said.title, b.title) > .3f || n.title.count { it.isLetter() } < 4)
        // a title that somebody wrote into the file is better than its name, unless the two have nothing to do with each other
        val title = if (fromFile) said.title else n.title; val author = b.author.ifEmpty { said.author.ifEmpty { if (fromFile && Catalogue.alike(n.author, title) > .6f) n.title else n.author } }
        return Clue(title, author, number.ifEmpty { n.isbn }, said.copy(title = "", author = author.takeIf { it != n.author } ?: "", year = said.year.ifEmpty { n.facts.year }, isbn = number.ifEmpty { n.isbn }), n.other.takeIf { !fromFile && b.author.isEmpty() && said.author.isEmpty() })
    }
}

/** A cover on the internet: a small picture to choose by, and larger ones, best first. */
data class Art(val small: String, val large: List<String>)

/** A book found on the internet. [score] tells how well it fits: 1 is as good as certain. [work] is its page at Open Library. */
data class Match(val facts: Facts, val art: List<Art>, val score: Float, val work: String? = null)

/** Looks books up in three open catalogues, and comics in a fourth, none of which wants an account or a key. They are told only a title, an author and an ISBN. */
class Catalogue(private val get: (String) -> ByteArray = ::fetch) {
    class Offline : IOException()
    private val gate = Semaphore(4)

    private suspend fun json(url: String): JSONObject = withContext(Dispatchers.IO) { gate.withPermit { JSONObject(String(try { get(url) } catch (x: IOException) { if (x.message?.startsWith("HTTP 4") == true || x is java.net.UnknownHostException) throw x; kotlinx.coroutines.delay(700); get(url) }, Charsets.UTF_8)) } } // a dropped line is tried once more
    /** A picture, or nothing if there is none. */
    suspend fun picture(url: String): ByteArray? = withContext(Dispatchers.IO) { gate.withPermit { try { get(url).takeIf { it.size > 400 } } catch (e: CancellationException) { throw e } catch (_: Exception) { null } } }

    /** The books that fit [c], best first. Throws [Offline] if no catalogue could be reached. */
    suspend fun search(c: Clue): List<Match> { val l = ask(c); if (l.isNotEmpty()) return l
        // names are often mistyped, or run together: the first words that say something may still lead to it
        val w = (c.comic?.series ?: c.title).split(' ').filter { it.length > 2 && plain(it) !in SMALL }; if (w.size < 2) return l
        for (n in listOf(w.take(2), w.take(1)).filter { it.size < w.size && it.joinToString("").length > 3 }) { val t = n.joinToString(" "); val more = ask(Clue(t, c.author, "", comic = c.comic?.copy(series = t))).map { it.copy(score = minOf(.6f, it.score * .5f + near(c.title, it.facts.title) * .5f)) }.sortedByDescending { it.score }; if (more.isNotEmpty()) return more }
        return l }

    private suspend fun ask(c0: Clue): List<Match> = coroutineScope {
        // the other catalogues know whole volumes, not single numbers
        val c = c0.comic?.let { Clue(it.series + if (it.volume.isNotEmpty() && it.number.isEmpty()) " ${it.volume}" else "", c0.author, c0.isbn, c0.facts, comic = it) } ?: c0
        val asks = listOfNotNull<suspend () -> List<Match>>(if (c.comic != null) ({ comics(c.comic) }) else null, { openLibrary(c) }, { google(c) }, if (c.comic == null) ({ archive(c) }) else null).map { f -> async { try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { Journal.trouble("A book catalogue did not answer", e); null } } }.awaitAll()
        if (asks.all { it == null }) throw Offline()
        val out = LinkedHashMap<String, Match>()
        for (f in asks.filterNotNull().flatMap { it.withIndex() }.map { (i, f) -> f.copy(score = score(c, f.facts) + (if (f.art.isNotEmpty()) .03f else 0f) - i * .004f) }) {
            val k = plain(f.facts.title.substringBefore(':')) + "|" + plain(f.facts.author.substringBefore(',')).substringAfterLast(' '); val had = out[k]
            out[k] = if (had == null) f else { val (a, b) = if (f.score > had.score + .02f) f to had else had to f; Match(a.facts.or(b.facts).copy(about = listOf(a.facts.about, b.facts.about).maxBy { it.length }, source = (a.facts.source.split(" and ") + b.facts.source.split(" and ")).distinct().take(2).joinToString(" and ")), (a.art + b.art).distinct(), a.score, a.work ?: b.work) }
        }
        out.values.filter { it.score > .3f }.sortedByDescending { it.score }.take(20)
    }

    /** The rest of what is known about one of them: its description, and the covers of its other editions. */
    suspend fun more(f: Match): Match = coroutineScope {
        val work = f.work ?: return@coroutineScope f
        val told = async { if (f.facts.about.length > 80 && f.facts.subjects.isNotEmpty()) null else try { json("https://openlibrary.org$work.json") } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        val made = async { try { json("https://openlibrary.org$work/editions.json?limit=60") } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        val about = told.await()?.opt("description").let { if (it is JSONObject) it.optString("value") else it as? String ?: "" }; val subjects = told.await()?.optJSONArray("subjects").texts()
        val ids = made.await()?.optJSONArray("entries")?.objects().orEmpty().flatMap { it.optJSONArray("covers").texts() }.mapNotNull { it.toLongOrNull() }.filter { it > 0 }.distinct()
        f.copy(facts = f.facts.copy(about = f.facts.about.ifEmpty { words(about) }, subjects = f.facts.subjects.ifEmpty { topics(subjects) }), art = (f.art + ids.map(::cover)).distinct().take(36))
    }

    private fun cover(id: Long) = Art("https://covers.openlibrary.org/b/id/$id-M.jpg", listOf("https://covers.openlibrary.org/b/id/$id-L.jpg"))

    /** The Grand Comics Database. It answers thirty questions an hour, so no more than three are asked for one comic. */
    private suspend fun comics(c: Issue): List<Match> {
        fun said(o: JSONObject, vararg k: String) = k.firstNotNullOfOrNull { o.opt(it).let { v -> if (v is JSONObject) v.optString("name") else if (v is String || v is Number) "$v" else null }?.trim()?.takeIf { s -> s.isNotEmpty() && s != "null" && !s.startsWith("http") } } ?: ""
        val year = c.year.toIntOrNull(); val all = json("$GCD/series/?name=${q(c.series)}&page_size=50&format=json").optJSONArray("results")?.objects().orEmpty()
        val fit = all.sortedByDescending { s -> val y = s.optInt("year_began"); alike(c.series, s.optString("name")) + (if (year == null || y == 0) 0f else if (y > year) -.5f else -.01f * (year - y)) + (if (said(s, "language").let { it.isEmpty() || it.startsWith("en", true) }) .1f else 0f) }.take(if (c.number.isEmpty() || '–' in c.number) 8 else 2)
        return fit.flatMap { s -> val name = s.optString("name"); val began = said(s, "year_began"); val house = said(s, "publisher", "publisher_name")
            if (c.number.isEmpty() || '–' in c.number) return@flatMap listOf(Match(Facts(name, "", began, house, language = tongue(said(s, "language")), source = "Grand Comics Database"), emptyList(), 0f))
            json("$GCD/issues/?series=${s.optString("id")}&number=${q(c.number)}&variant_of=false&page_size=3&format=json").optJSONArray("results")?.objects().orEmpty().map { i ->
                val art = said2(i.opt("cover_url")); Match(Facts(Issue(name, i.optString("number", c.number)).title, "", YEARS.find(said(i, "publication_date", "key_date", "on_sale_date"))?.value ?: c.year, house, words(said(i, "synopsis", "title")), language = tongue(said(s, "language")), source = "Grand Comics Database"), if (art.isEmpty()) emptyList() else listOf(Art(art, listOf(art))), 0f) } }
    }
    private fun said2(v: Any?) = (v as? String)?.takeIf { it.startsWith("https://") } ?: ""

    private suspend fun openLibrary(c: Clue): List<Match> {
        suspend fun ask(q: String) = json("https://openlibrary.org/search.json?$q&limit=12&fields=key,title,subtitle,author_name,first_publish_year,publisher,isbn,cover_i,language,subject").optJSONArray("docs")?.objects().orEmpty().map { d ->
            val sub = d.optString("subtitle"); val n = d.optJSONArray("isbn").texts()
            Match(Facts(d.optString("title") + if (sub.isNotEmpty()) ": $sub" else "", d.optJSONArray("author_name").texts().take(3).joinToString(", "), d.optInt("first_publish_year").takeIf { it > 0 }?.toString() ?: "", d.optJSONArray("publisher").texts().firstOrNull() ?: "",
                subjects = topics(d.optJSONArray("subject").texts()), language = d.optJSONArray("language").texts().let { l -> if (l.size == 1) tongue(l[0]) else "" }, isbn = c.isbn.takeIf { it.isNotEmpty() && it in n } ?: "", source = "Open Library"), listOfNotNull(d.optLong("cover_i").takeIf { it > 0 }?.let(::cover)), 0f, d.optString("key").takeIf { it.startsWith("/works/") })
        }
        val sure = if (c.isbn.isNotEmpty()) ask("q=isbn:${c.isbn}") else emptyList()
        val named = if (c.title.isEmpty()) emptyList() else ask("title=${q(c.title)}" + if (c.author.isNotEmpty()) "&author=${q(c.author)}" else "")
        return sure + named + if (sure.isEmpty() && named.size < 3) ask("q=${q("${c.title} ${c.author}")}") else emptyList()
    }

    private suspend fun google(c: Clue): List<Match> {
        suspend fun ask(s: String) = json("https://www.googleapis.com/books/v1/volumes?q=${q(s)}&maxResults=10&printType=books").optJSONArray("items")?.objects().orEmpty().mapNotNull { v ->
            val d = v.optJSONObject("volumeInfo") ?: return@mapNotNull null; val sub = d.optString("subtitle"); val n = d.optJSONArray("industryIdentifiers")?.objects().orEmpty().map { it.optString("identifier") }; val id = v.optString("id"); val art = d.optJSONObject("imageLinks")
            Match(Facts(d.optString("title") + if (sub.isNotEmpty()) ": $sub" else "", d.optJSONArray("authors").texts().take(3).joinToString(", "), d.optString("publishedDate").take(4), d.optString("publisher"), words(d.optString("description")), topics(d.optJSONArray("categories").texts()), tongue(d.optString("language")), c.isbn.takeIf { it in n } ?: n.firstOrNull { it.length == 13 && it.all(Char::isDigit) } ?: "", "Google Books"),
                listOfNotNull(art?.let { a -> val small = a.optString("thumbnail").ifEmpty { a.optString("smallThumbnail") }.replace("http://", "https://").replace("&edge=curl", ""); if (small.isEmpty()) null else Art(small, listOf("https://books.google.com/books/publisher/content/images/frontcover/$id?fife=w800-h1200", small)) }), 0f)
        }
        val sure = if (c.isbn.isNotEmpty()) ask("isbn:${c.isbn}") else emptyList()
        return sure + if (c.title.isEmpty()) emptyList() else ask(if (c.author.isNotEmpty()) "intitle:${c.title} inauthor:${c.author}" else c.title).ifEmpty { if (c.author.isNotEmpty()) ask("${c.title} ${c.author}") else emptyList() }
    }

    private suspend fun archive(c: Clue): List<Match> {
        val t = plain(c.title); if (t.isEmpty()) return emptyList(); val a = plain(c.author)
        val fields = listOf("identifier", "title", "creator", "year", "publisher", "description", "language", "subject").joinToString("") { "&fl[]=$it" }
        return json("https://archive.org/advancedsearch.php?q=${q("title:($t)" + (if (a.isNotEmpty()) " AND creator:($a)" else "") + " AND mediatype:texts")}$fields&rows=10&sort[]=${q("downloads desc")}&output=json").optJSONObject("response")?.optJSONArray("docs")?.objects().orEmpty().map { d ->
            // each of these is one text or a list of them
            fun all(k: String) = d.opt(k).let { v -> if (v is JSONArray) v.texts() else listOfNotNull(v?.toString()?.trim()?.ifEmpty { null }) }
            val id = d.optString("identifier"); fun turned(n: String) = n.replace(Regex(",?\\s*\\d{4}\\??\\s*-.*$"), "").split(", ").let { if (it.size == 2) "${it[1]} ${it[0]}" else it.joinToString(", ") }.trim()
            Match(Facts(all("title").firstOrNull() ?: "", all("creator").filter { !it.contains(Regex("(?i)upload|scanned by|unknown")) }.take(2).joinToString(", ", transform = ::turned), all("year").firstOrNull() ?: "", all("publisher").firstOrNull() ?: "", told(words(all("description").joinToString("\n"))), topics(all("subject").flatMap { it.split(';') }), all("language").firstOrNull()?.let(::tongue) ?: "", source = "Internet Archive"),
                if (id.isEmpty()) emptyList() else listOf(Art("https://archive.org/services/img/$id", listOf("https://archive.org/services/img/$id"))), 0f)
        }
    }

    companion object {
        private const val GCD = "https://www.comics.org/api/v2"; private val YEARS = Regex("(19|20)\\d\\d"); private val SMALL = setOf("the", "and", "for", "with", "von", "der", "die", "das", "les", "des", "los", "las", "del")
        private fun q(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun fetch(url: String): ByteArray {
            val c = URL(url).openConnection() as HttpURLConnection
            try { c.connectTimeout = 12_000; c.readTimeout = 15_000; c.setRequestProperty("User-Agent", "Bookworm"); if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}"); val out = java.io.ByteArrayOutputStream(); c.inputStream.use { i -> val b = ByteArray(1 shl 14); while (true) { val n = i.read(b); if (n < 0) break; out.write(b, 0, n); if (out.size() > 12_000_000) throw IOException("too long") } }; return out.toByteArray() } finally { c.disconnect() }
        }

        /** Letters and numbers only, without accents; the different ways of typing an Arabic letter become one. */
        fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKD).lowercase().filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.map { when (it) { 'ي', 'ى' -> 'ی'; 'ك' -> 'ک'; 'ة', 'ۃ', 'ہ', 'ھ' -> 'ه'; '’', '\'' -> '\u0000'; else -> if (it.isLetterOrDigit()) it else ' ' } }.filter { it != '\u0000' }.joinToString("").split(' ').filter { it.isNotEmpty() }.let { w -> if (w.size > 1 && w[0] in setOf("the", "a", "an")) w.drop(1) else w }.joinToString(" ")
        /** How far two names share their words, from 0 to 1. */
        fun alike(a: String, b: String): Float { val x = plain(a).split(' ').filter { it.isNotEmpty() }.toSet(); val y = plain(b).split(' ').filter { it.isNotEmpty() }.toSet(); if (x.isEmpty() || y.isEmpty()) return 0f; return 2f * x.count { it in y } / (x.size + y.size) }
        /** How much two names look alike when their spaces and small mistakes do not count. */
        fun near(a: String, b: String): Float {
            fun pairs(s: String) = plain(s).replace(" ", "").windowed(2)
            val x = pairs(a); val y = pairs(b).toMutableList(); val n = x.size + y.size; if (n == 0) return 0f; return 2f * x.count { y.remove(it) } / n }
        private fun title(a: String, b: String) = maxOf(alike(a, b), alike(a.substringBefore(':'), b.substringBefore(':')) * .97f, alike(a, b.substringBefore(':')) * .97f, near(a, b).let { if (it > .7f) it * .93f else 0f })
        private fun author(a: String, b: String): Float { val x = plain(a).split(' ').filter { it.length > 1 }; val y = plain(b).split(' ').toSet(); if (x.isEmpty()) return 0f; return maxOf(alike(a, b), if (x.last() in y || x.first() in y && x.size > 1) .8f else 0f) }
        fun score(c: Clue, f: Facts): Float {
            if (c.isbn.isNotEmpty() && f.isbn == c.isbn) return 1.2f
            // of a comic the number has to be right as well, and the year says which of several series of that name it is
            c.comic?.let { i -> val o = Release.of(f.title, true); val s = title(i.series, o?.series ?: f.title); val years = i.year.isNotEmpty() && f.year.isNotEmpty() && kotlin.math.abs((i.year.toIntOrNull() ?: 0) - (f.year.toIntOrNull() ?: 0)) <= 1
                return if (i.number.isNotEmpty()) (if (o?.number == i.number) s * .8f + (if (years) .2f else if (i.year.isEmpty()) .06f else 0f) else s * .62f) else s * .78f + (if (i.volume.isNotEmpty() && f.title.contains(Regex("\\b${i.volume}\\b"))) .12f else 0f) + if (years) .1f else 0f }
            fun fit(t: String, a: String) = if (a.isEmpty()) title(t, f.title) * (if (plain(t).contains(' ')) .86f else .74f) else title(t, f.title) * .72f + author(a, f.author) * .28f
            return maxOf(fit(c.title, c.author), c.other?.let { fit(it.first, it.second) } ?: 0f)
        }

        /** Notes of those who scanned a book are no description of it: how many pages it has, or where they found the file. */
        private fun told(s: String) = s.lines().filter { !it.contains(Regex("(?i)https?://|www\\.|^\\W*\\d+ ?(p|pages|leaves|cm)\\b|reproduction of original|^includes (index|bibliograph)")) }.joinToString("\n").trim().takeIf { it.length >= 12 } ?: ""

        /** A description without its markup. */
        fun words(s: String) = s.replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\n").replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace(Regex("(?s)\\r?\\n?-{6,}.*$|\\(\\[source\\]\\[\\d+\\]\\)|\\[(\\d+)]:.*"), "").replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace(Regex("[ \\t\\r]+"), " ").replace(Regex(" ?\\n[ \\n]*"), "\n\n").trim().take(6000)
        /** The few subjects that say most: short ones, each once. */
        private fun topics(l: List<String>) = l.map { it.substringBefore(" -- ").trim().trimEnd('.') }.filter { it.length in 3..34 && ':' !in it && '=' !in it && !it.contains(Regex("(?i)large type|open.?library|accessible|protected|in library|nyt|reading level|new york times")) }.distinctBy { plain(it) }.take(6).map { s -> s.replaceFirstChar { it.uppercase() } }
        private val THREE = mapOf("eng" to "en", "fre" to "fr", "fra" to "fr", "ger" to "de", "deu" to "de", "spa" to "es", "ita" to "it", "ara" to "ar", "urd" to "ur", "per" to "fa", "fas" to "fa", "hin" to "hi", "chi" to "zh", "zho" to "zh", "jpn" to "ja", "por" to "pt", "gre" to "el", "ell" to "el", "tur" to "tr", "rus" to "ru", "dut" to "nl", "nld" to "nl", "pol" to "pl", "ben" to "bn", "pan" to "pa", "heb" to "he", "lat" to "la")
        fun tongue(s: String): String { if (s.isEmpty() || s == "und" || s == "mul") return ""; if (s.length > 3 && '-' !in s) return s; val k = THREE[s] ?: s; return java.util.Locale.forLanguageTag(k).getDisplayLanguage(java.util.Locale.ENGLISH).takeIf { it.isNotEmpty() && it != k } ?: "" }
    }
}
