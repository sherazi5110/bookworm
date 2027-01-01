package app.bookworm.data

enum class Format(val label: String) {
    PDF("PDF"), EPUB("EPUB"), TXT("Text"), MOBI("Kindle"), FB2("FB2"), DOCX("Word"), ODT("ODT"), RTF("RTF"), HTML("HTML"), MD("Markdown"), CBZ("Comic");
    /** Kinds that are turned into Bookworm's own chapters when they are added. */
    val converted get() = this in listOf(MOBI, FB2, DOCX, ODT, RTF, HTML, MD)
}

data class Book(
    val id: String, val title: String, val author: String, val genre: String, val color: Int,
    val format: Format,
    val pages: Int, val widthMm: Int, val heightMm: Int,
    val coverPath: String? = null,  // a picture taken from the file
    val filePath: String? = null,
    val rtl: Boolean = false,       // opens from the right, as Arabic, Urdu, Persian and Hebrew books do
    val style: CoverStyle? = null,  // the reader's own changes
    val drawn: Boolean = false,     // a PDF whose pages are those of a comic
) {
    /** Told in panels and balloons. */
    val comic: Boolean get() = format == Format.CBZ || drawn

    /** Names this book's pictures: a changed cover is a new picture. */
    val look: String get() = "$id~${title.hashCode()}~${style?.hashCode() ?: ""}" + if (rtl) "~r" else ""

    /** Half the page count at 0.1 mm a sheet, plus 5 mm for the boards. */
    val thicknessMm: Float get() = pages / 2 * .1f + 5f
}

data class Chapter(val title: String, val body: String)

/** What happened on one day of reading. */
data class Day(val seconds: Int = 0, val pages: Int = 0, val early: Boolean = false, val late: Boolean = false, val notes: Int = 0, /** Seconds of it that were read aloud. */ val heard: Int = 0)

/** Words marked in a book. [from] and [to] are places in its text, [color] is which pen. */
data class Highlight(val from: Int, val to: Int, val color: Int, val text: String, val day: Long)

/** One sitting with one book; [start] is in seconds since 1970. */
data class Visit(val book: String, val title: String, val start: Long, val seconds: Int = 0, val pages: Int = 0)

/** The words on the narrator's screen: how many at a time, how they come and go, and what they look like. */
data class Captions(val on: Boolean = true, val words: Int = 5, val motion: String = "Rise", val size: Int = 1, val font: String = "", val color: Int = 0, val spoken: Boolean = true)

data class Settings(
    val night: Boolean = false, val darkPages: Boolean = false, val textSize: Int = 1, val sound: Boolean = true,
    val awake: Boolean = true, val resume: Boolean = false, val daily: Boolean = true, val folder: String? = null,
    val day: Int = 0, val dark: Int = 0, val dim: Boolean = false, // the colour of buttons and titles by day and at night; lights turned down
    val strip: Int? = null, val power: Float = 1f, // the light under the shelves at night: its colour, or null for white, and how bright it is
    val hand: Int = 0, // how Arabic letters are written in books
    val met: Boolean = false, // the welcome has been seen
    // reading aloud: the voice chosen for each language, its speed, the length of its pauses, the music behind it and how loud that is
    val voices: Map<String, String> = emptyMap(), val pace: Float = 1f, val rest: Float = 1f, val music: String = "auto", val level: Float = .4f,
    val follow: Boolean = true, val lit: Boolean = true, // pages turn with the voice; the line being said is lit
    val loud: Float = 1f, // the narrator's voice, beside the music
    val scenes: Boolean = true, val stir: Float = .5f, // the sounds of what happens in the story, and how loud they are
    val mute: Set<String> = emptySet(), // kinds of sounds that are not wanted
    val captions: Captions = Captions(),
    val bare: Boolean = true, val skim: Boolean = true, val skipBefore: Boolean = false, val recite: Boolean = true, // left unread: page numbers and running titles; covers, publishers' pages and contents; introductions. Poems are recited
    val sort: Boolean = true, // books find their own section
    val ai: Boolean = false, val aiFrom: String = "Gemini", val aiModel: String = "", val aiBase: String = "", // an AI on the internet reads scanned pages; the key is kept elsewhere
    val farBase: String = "", val farModel: String = "", val farVoice: String = "", val farStyle: Boolean = true, // a voice that runs on the reader's own computer
    // the look of an open book: the paper by day and at night, the colour of the letters on each (null for its own), how strong they are, how near to black the dark paper is
    val paper: Int = 0, val paperDark: Int = 0, val ink: Int? = null, val inkDark: Int? = null, val strong: Float = 0f, val deep: Float = 0f,
    val glow: Float? = null, val warm: Float = 0f, // the screen's brightness while reading, null for the device's own; how warm its light is
    val points: Int = 0, val lead: Float = 1f, val margin: Float = 1f, val trim: Boolean = false, val comic: Int = 0, // letters of a size of their own, room between the lines and beside them; printed pages without their white edges; comics page by page (0), panel by panel (1) or as one long strip (2)
    val lookUp: Boolean = false, // new books are looked up on the internet by themselves
    val dayOwn: Int? = null, val darkOwn: Int? = null, val edges: Float = 1f, // colours of the reader's own for buttons and titles, used when day or dark is -1; how brightly the rims of the glass shine
    val second: Int? = null, val blend: Int = 0, // another colour for the light under the shelves: not used (0), what the first one fades into (1), or that of every other shelf (2)
    val accent: Int = 0, val plain: Boolean = false, val plants: Int = 0, val sun: Boolean = false, // the colour of buttons and titles, or -1 for dayOwn and darkOwn; no glass; ornaments nobody placed: some (0), many (1), and none at all (2); day and night by the clock
    val spines: Boolean = false, val sortBy: Int = 0, val hideDone: Boolean = false, // the library shows backs of books instead of covers; in what order; without the finished ones
    val goal: Int = 0, val today: Boolean = true, val quiet: Boolean = false, // minutes a day, 0 for the next award; the card in the library; no award messages while reading
    val menus: Int = 0, val contrast: Boolean = false, val calm: Boolean = false, val hidden: Boolean = false, // larger menus; darker words; less movement; nothing to be seen among the recent apps
    val unwon: Boolean = true, val tell: Boolean = true, // awards not won yet are on show; a message for each new one
    val type: Int = 0, val single: Boolean = false, val ruler: Boolean = false, // the letters of books: with serifs (0), without (1), and the easiest to tell apart (2); one page where two would fit; a band that shows the line being read
    val gather: Boolean = true, // books on the device come to the shelf by themselves, once Android lets Bookworm look
    val keys: Boolean = false, val sunset: Boolean = false, // the volume buttons turn pages; warmer light in the evening
)

/**
 * An ornament on a shelf. [at] is how many books stand to the left of it; [gap] is room left empty before it, in shelf units.
 * [lit] is whether a lamp or candle is burning.
 */
data class Thing(val id: Int, val kind: String, val at: Int, val lit: Boolean = false, val gap: Float = 0f) {
    companion object { /** The [gap] of an ornament that nobody has placed: it finds its own. */ const val AUTO = -1f; /** Its place after the last book, however many there are. */ const val LAST = 9999 }
}

/** Everything the app remembers. Immutable: each change makes a new one, which is then saved. */
data class Memory(
    val settings: Settings = Settings(),
    val imported: List<Book> = emptyList(),
    val position: Map<String, Int> = emptyMap(),
    val progress: Map<String, Float> = emptyMap(),
    val recent: List<String> = emptyList(),
    val marks: Map<String, Set<Int>> = emptyMap(),
    val days: Map<Long, Day> = emptyMap(),
    val finished: Map<String, Long> = emptyMap(),
    val earned: Map<Int, Long> = emptyMap(),
    val covers: Map<String, CoverStyle> = emptyMap(),
    val highlights: Map<String, List<Highlight>> = emptyMap(),
    val visits: List<Visit> = emptyList(),   // newest first
    val words: List<String> = emptyList(),   // looked up, newest first
    val sides: Map<String, Boolean> = emptyMap(), // books the reader has turned round; true opens from the right
    val homes: Map<String, String> = emptyMap(),        // books the reader has put in another section
    val found: Map<String, String> = emptyMap(),        // the section the app has found for a book; empty if none was clear. [homes] always wins
    val things: Map<String, List<Thing>> = emptyMap(),  // ornaments, for the sections the reader has changed
    val tunes: Map<String, String> = emptyMap(),   // music chosen for one book
    val tongues: Map<String, String> = emptyMap(), // the language of a book, where the app guessed wrong
    val heard: Map<String, Int> = emptyMap(),      // where the narrator stopped
    val within: Map<String, Int> = emptyMap(),     // and how far into the page, for books whose places are pages
    val order: Map<String, List<String>> = emptyMap(), // books in the order the reader has stood them in, for each section; under "Rows", the shelves the reader has begun and the empty ones before them
    val skips: Map<String, List<IntRange>> = emptyMap(), // pages or chapters the narrator leaves out
    val facts: Map<String, Facts> = emptyMap(), // what was looked up about a book, or written in by the reader
    val strips: Map<String, Boolean> = emptyMap(), // PDFs that were looked at: whether they are comics
    val open: String? = null,                // the book that was open when the app was last seen
)
