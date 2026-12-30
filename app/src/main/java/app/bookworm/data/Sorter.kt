package app.bookworm.data

import android.content.Context
import app.bookworm.voice.Print
import java.text.Normalizer

/**
 * Decides which section of the library a book belongs in. What the catalogues say about it counts most, then its title and author,
 * then how its first pages are written. When nothing is clear it says nothing, and the book stays among "My books".
 */
object Sorter {
    /** Beginnings of words, in the languages the app reads. A star means the whole word only. */
    private val WORDS: Map<String, String> = mapOf(
        "Children’s" to "juvenile children child's kids nursery picture-book fairy-tale fairytale bedtime märchen kinder enfants jeunesse infantil niños bambini ragazzi",
        "Plays" to "drama* plays* play* theater theatre theatrical tragedies tragedy comedies playwright théâtre teatro theaterstück schauspiel libretto screenplay",
        "Poetry" to "poetry poems poem* poet* poets* verse* verses* sonnet ballads* odes* haiku ghazal poésie poèmes poesía poemas poesie gedichte lyrik divan",
        "Mystery" to "mystery mysteries detective crime murder thriller suspense whodunit sherlock poirot policier policière krimi giallo misterio assassin",
        "Fantasy" to "fantasy science-fiction sci-fi supernatural magic* wizard dragon vampire horror ghost elves sorcerer dystopia extraterrestrial fantastique fantástica fantascienza werewolf witch",
        "Adventure" to "adventure sea-stories pirate treasure voyages* shipwreck expedition western* westerns explorer aventure aventura avventure abenteuer survival castaway",
        "Biography" to "biography biographies autobiography autobiographies memoir memoirs diaries correspondence biographie autobiographie biografía biografia lebenserinnerungen",
        "History" to "history* histories historical war* wars* ancient civilization medieval revolution empire* archaeology histoire* historia* geschichte* storia* military holocaust",
        "Art" to "art* arts* artist artists painting paintings drawing* sketching sketch* illustration* architecture design* sculpture photography manga-drawing figure-drawing artistic calligraphy typography kunst zeichnen zeichnung aktzeichnen peinture dessin dibujo pintura arte* disegno crafts* fashion*",
        "Comics" to "comic-book* comic-books* comics* comic-strip comic-strips graphic-novel* graphic-novels* manga* manhwa* manhua* webtoon* superhero superheroes bande-dessinée fumetti*",
        "Science" to "science* sciences* physics chemistry biology mathematics mathematical math* maths* algebra calculus geometry astronomy medicine medical anatomy physiology neuroscience engineering computer computers programming software algorithm algorithms statistics ecology geology evolution botany zoology electronics naturwissenschaft physik chemie mathematik physique chimie mathématiques física química matemáticas fisica chimica matematica",
        "Ideas" to "philosophy philosophical ethics psychology psychological self-help success* politics political economics economic sociology essays religion religious theology spirituality spiritual bible christianity islam quran hadith buddhism hinduism judaism business* leadership management habits meditation philosophie psychologie filosofía psicología filosofia psicologia essais wisdom logic* stoicism",
        "Novels" to "fiction* novel* novels* romance* love-stories short-stories literary-fiction domestic-fiction bildungsromans classics* roman* romans* novela novelas romanzo romanzi erzählung contes* nouvelles stories*",
    )
    /** Writers whose name says it. Not all they wrote, but what is most often read. */
    private val PEOPLE: Map<String, String> = mapOf(
        "Plays" to "shakespeare|sophocles|euripides|aeschylus|aristophanes|moliere|ibsen|samuel beckett|arthur miller|tennessee williams|bernard shaw|racine|corneille|lope de vega|pirandello",
        "Poetry" to "emily dickinson|walt whitman|robert frost|john keats|percy shelley|william blake|rumi|hafez|hafiz|pablo neruda|t s eliot|sylvia plath|maya angelou|rupi kaur|baudelaire|rilke|homer|dante alighieri|john milton|khalil gibran|kahlil gibran|w b yeats|wordsworth|tennyson|omar khayyam",
        "Mystery" to "agatha christie|arthur conan doyle|raymond chandler|dashiell hammett|g k chesterton|dorothy sayers|patricia highsmith|james patterson|john grisham|gillian flynn|stieg larsson|georges simenon|wilkie collins|dan brown|michael connelly|lee child|maurice leblanc",
        "Fantasy" to "j r r tolkien|j k rowling|c s lewis|terry pratchett|neil gaiman|brandon sanderson|ursula le guin|george r r martin|isaac asimov|arthur c clarke|philip k dick|frank herbert|h g wells|ray bradbury|h p lovecraft|bram stoker|stephen king|mary shelley|robert jordan|andrzej sapkowski|douglas adams|liu cixin",
        "Adventure" to "jules verne|robert louis stevenson|jack london|alexandre dumas|daniel defoe|h rider haggard|emilio salgari|james fenimore cooper|zane grey|edgar rice burroughs|karl may|clive cussler|rafael sabatini",
        "Children’s" to "beatrix potter|roald dahl|dr seuss|enid blyton|astrid lindgren|hans christian andersen|brothers grimm|jacob grimm|a a milne|lewis carroll|l frank baum|carlo collodi|eric carle|kenneth grahame|j m barrie|jeff kinney|e nesbit",
        "Science" to "stephen hawking|carl sagan|richard feynman|charles darwin|albert einstein|isaac newton|neil degrasse tyson|brian greene|richard dawkins|carlo rovelli|donald knuth|galileo galilei",
        "Ideas" to "plato|aristotle|nietzsche|immanuel kant|descartes|seneca|marcus aurelius|epictetus|confucius|sun tzu|machiavelli|sigmund freud|carl jung|karl marx|adam smith|schopenhauer|hegel|spinoza|jordan peterson|dale carnegie|robert greene|james clear|stephen covey|daniel kahneman|napoleon hill|malcolm gladwell|montaigne|bertrand russell|lao tzu|laozi|jean jacques rousseau|john locke|david hume",
        "History" to "yuval noah harari|herodotus|thucydides|edward gibbon|livy|tacitus|julius caesar|mary beard|antony beevor|jared diamond|tom holland|simon sebag montefiore|william dalrymple",
        "Biography" to "walter isaacson|anne frank|benjamin franklin|frederick douglass|michelle obama|ron chernow",
        "Art" to "gottfried bammes|andrew loomis|burne hogarth|george bridgman|betty edwards|stonehouse|leonardo da vinci|giorgio vasari|john ruskin|e h gombrich|scott mccloud|michael hampton|michel lauricella|walt reed|kimon nicolaides",
        "Novels" to "jane austen|charles dickens|leo tolstoy|dostoevsky|dostoyevsky|charlotte bronte|emily bronte|george eliot|thomas hardy|mark twain|f scott fitzgerald|ernest hemingway|virginia woolf|james joyce|john steinbeck|george orwell|harper lee|gabriel garcia marquez|victor hugo|gustave flaubert|honore de balzac|emile zola|marcel proust|franz kafka|thomas mann|hermann hesse|haruki murakami|paulo coelho|khaled hosseini|oscar wilde|henry james|edith wharton|cervantes|umberto eco|elena ferrante|colleen hoover|nicholas sparks|kazuo ishiguro|toni morrison|chekhov|turgenev|albert camus|j d salinger|herman melville",
    )

    private val PUBLISHERS = Regex("(?i)^(marvel|dc comics|image comics|dark horse comics|idw publishing|viz media|boom! studios|dynamite entertainment|valiant|kodansha comics|yen press|tokyopop|seven seas)\\b")
    private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().replace('’', '\'')
    private class Mark(val text: String, val whole: Boolean)
    private val marks = WORDS.mapValues { (_, l) -> l.split(' ').map { w -> Mark(plain(w.trimEnd('*')).replace('-', ' '), w.endsWith('*')) } }
    private val people = PEOPLE.mapValues { (_, l) -> l.split('|').map { it.split(' ').toSet() to it } }

    /** How often each section's words stand in [s], counting no word more than [most] times. */
    private fun count(s: String, most: Int): Map<String, Int> {
        val t = " " + plain(s).replace(Regex("[^\\p{L}']+"), " ") + " "
        return marks.mapValues { (_, l) -> l.sumOf { m -> var n = 0; var i = t.indexOf(" " + m.text); while (i >= 0 && n < most) { if (!m.whole || t[i + 1 + m.text.length] == ' ') n++; i = t.indexOf(" " + m.text, i + 1) }; n } }
    }

    /** The section for a book, or null. [sample] is its first pages. */
    fun section(title: String, author: String, f: Facts, sample: String, format: Format, rtl: Boolean, comic: Boolean = false): String? {
        if (format == Format.CBZ || comic || PUBLISHERS.containsMatchIn(f.publisher)) return "Comics"
        if (rtl || Script.arabic(title) || Script.arabic(sample) || f.language in setOf("Urdu", "Arabic", "Persian")) return "Eastern"
        val score = HashMap<String, Float>(); fun add(m: Map<String, Int>, by: Float, top: Float = 99f) = m.forEach { (k, n) -> if (n > 0) score[k] = (score[k] ?: 0f) + minOf(n * by, top) }
        add(count(f.subjects.joinToString(" | "), 3), 10f, 34f); add(count(title, 1), 9f, 18f); add(count(f.about.take(1500), 2), 2.2f, 9f)
        // a history of art is about art, a novel for children is for children: the special says more than the general
        val said = count(f.subjects.joinToString(" | "), 1); if ((score["Novels"] ?: 0f) > 0f) for (k in listOf("Mystery", "Fantasy", "Adventure", "Children’s")) if ((said[k] ?: 0) > 0) score[k] = score.getValue(k) + 8f
        val names = plain("$author | ${if (author.isEmpty()) title else ""}").split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }.toSet()
        for ((k, l) in people) if (l.any { (n, _) -> n.all { x -> x in names || x.length > 6 && names.any { it.startsWith(x) } } }) score[k] = (score[k] ?: 0f) + 19f
        if (sample.length > 400) {
            val s = sample.take(24_000); val words = s.count { it == ' ' }.coerceAtLeast(80); add(count(s, 8).mapValues { (_, n) -> (n * 1500f / words * 10).toInt() }, .1f, 9f)
            val lines = s.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size > 30) { val short = lines.count { it.length in 12..58 && it.last() !in "0123456789" && !it.endsWith("-") } / lines.size.toFloat(); val big = lines.count { it.first().isUpperCase() } / lines.size.toFloat(); if (short > .7f && big > .72f) score["Poetry"] = (score["Poetry"] ?: 0f) + 6f }
            // people talk, and somebody says so: a story
            val talk = Regex("[\"“«„—][^\"”»“\n]{2,160}[\"”»“,]").findAll(s).count() * 1000f / words; val says = Regex("(?i)\\b(said|asked|replied|cried|whispered|dit|répondit|demanda|dijo|preguntó|respondió|sagte|fragte|disse|rispose|chiese)\\b").findAll(s).count() * 1000f / words
            if (talk > 4 && says > 1.5f) score["Novels"] = (score["Novels"] ?: 0f) + 9f
        }
        val l = score.entries.sortedByDescending { it.value }; val best = l.firstOrNull() ?: return null
        return if (best.value >= 8f && best.value > (l.getOrNull(1)?.value ?: 0f) * 1.08f) best.key else if (best.value >= 8f && l.take(2).any { it.key == "Novels" }) l.take(2).first { it.key != "Novels" }.key.takeIf { l.size > 1 } ?: "Novels" else null
    }

    /** What the file of a book says about it, and its first pages. Slow. */
    fun open(c: Context, b: Book): Pair<Facts, String> {
        val clue = try { Clues.of(c, b) } catch (_: Exception) { null }
        val text = try {
            if (b.format == Format.PDF) Print(c, b).use { p -> val s = StringBuilder(); var i = 0; while (i < minOf(14, p.count) && s.length < 16_000) s.append(p.own(i++)).append('\n'); if (s.count { it.isLetter() } < 200) for (k in 0 until minOf(8, p.count)) p.known(k)?.let { s.append(it.text).append('\n') }; s.toString() }
            else if (b.format == Format.CBZ) "" else app.bookworm.reader.Shelved.text(c, b).let { l -> val s = StringBuilder(); for (ch in l) { if (s.length > 24_000) break; s.append(ch.title).append('\n').append(ch.body.take(9_000)).append('\n') }; s.toString() }
        } catch (_: Exception) { "" } catch (_: OutOfMemoryError) { "" }
        return (clue?.let { it.facts.copy(title = it.title, author = it.author.ifEmpty { it.facts.author }) } ?: Facts()) to text
    }
}
