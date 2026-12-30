package app.bookworm.data

/** Turns the text inside ebook files into chapters of plain paragraphs, one per line. */
object BookText {
    private val heading = Regex("^(chapter|book|part|canto|act|letter|stave)\\s+([ivxlcdm]+|\\d+|[a-z]+)\\b.{0,60}$", RegexOption.IGNORE_CASE)

    /** Plain text files usually break every line, with a blank line between paragraphs. */
    fun fromPlain(raw: String): List<Chapter> {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n').removePrefix("\uFEFF")
        val blocks = if (Regex("\n[ \t]*\n").containsMatchIn(text)) text.split(Regex("\n[ \t]*\n")).map { it.trim().replace(Regex("\\s*\n\\s*"), " ") } else text.split('\n').map { it.trim() }
        val out = ArrayList<Chapter>(); var title = ""; var body = ArrayList<String>()
        fun close() { if (body.isNotEmpty()) out += Chapter(title, body.joinToString("\n")); body = ArrayList() }
        for (b in blocks) if (b.isNotEmpty()) { if (b.length < 80 && heading.matches(b)) { close(); title = b } else body += b }
        close()
        return out
    }

    /** Paragraphs that are already whole, as word processors keep them. */
    fun fromParagraphs(all: List<String>): List<Chapter> { val c = Formats.Collector(); all.forEach { if (it.length < 80 && heading.matches(it)) c.heading(it) else c.para(it) }; return c.close() }

    /** One long page of HTML, cut at its main headings. */
    fun chapters(html: String): List<Chapter> = html.split(Regex("(?=<h[12][\\s>])", RegexOption.IGNORE_CASE)).map(::fromHtml).filter { it.body.isNotBlank() }

    /** Markdown: headings start chapters, and the marks for bold, links, lists and quotes are taken away. */
    fun fromMarkdown(raw: String): List<Chapter> {
        val c = Formats.Collector(); val para = StringBuilder(); var code = false
        fun plain(s: String) = s.replace(Regex("!\\[([^\\]]*)]\\([^)]*\\)"), "$1").replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace(Regex("(\\*\\*\\*|\\*\\*|__|\\*|~~|`)(?=\\S)(.+?)(?<=\\S)\\1"), "$2").replace(Regex("(?<!\\w)_(?=\\S)(.+?)(?<=\\S)_(?!\\w)"), "$1").replace(Regex("\\\\([\\\\`*_{}\\[\\]()#+.!-])"), "$1").replace(Regex("\\s+"), " ").trim()
        fun end() { c.para(plain(para.toString())); para.setLength(0) }
        val lines = raw.replace("\r\n", "\n").split('\n').let { l -> if (l.firstOrNull() == "---") l.drop(1).dropWhile { it != "---" }.drop(1).ifEmpty { l } else l }
        for ((i, l) in lines.withIndex()) {
            if (l.trimStart().startsWith("```")) { end(); code = !code; continue }; if (code) { c.para(l.trimEnd()); continue }
            val h = Regex("^ {0,3}(#{1,6})\\s+(.*?)#*\\s*$").find(l); val next = lines.getOrNull(i + 1) ?: ""
            when {
                h != null -> { end(); if (h.groupValues[1].length <= 2) c.heading(plain(h.groupValues[2])) else c.para(plain(h.groupValues[2])) }
                l.isBlank() -> end()
                para.isNotEmpty() && Regex("^ {0,3}(=+|-+)\\s*$").matches(l) -> { c.heading(plain(para.toString())); para.setLength(0) }
                Regex("^ {0,3}([-*_] ?){3,}\\s*$").matches(l) -> end()
                else -> { val item = Regex("^\\s*([-*+]|\\d+[.)])\\s+").find(l); if (item != null) { end(); para.append(if (item.groupValues[1][0].isDigit()) item.groupValues[1] + " " else "• ").append(l.substring(item.value.length)) } else para.append(' ').append(l.trimStart(' ', '>')); if (l.endsWith("  ")) end() }
            }
        }
        end(); return c.close()
    }

    private val blockTags = setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li", "br", "tr", "blockquote", "section", "article", "hr", "td", "dt", "dd", "figcaption", "pre")
    private val skipTags = setOf("head", "style", "script", "svg")

    /** Reads XHTML forgivingly: many ebooks are not well formed, so this never fails, it only drops what it cannot read. */
    fun fromHtml(html: String): Chapter {
        val paras = ArrayList<String>(); val cur = StringBuilder(); var title = ""; var inHeading = false; var i = 0
        fun flush() { val t = cur.toString().replace(Regex("[\\s\u00A0]+"), " ").trim(); cur.setLength(0); if (t.isEmpty()) return; if (inHeading && title.isEmpty() && paras.isEmpty()) title = t else paras += t }
        while (i < html.length) {
            val c = html[i]
            if (c == '<') {
                if (html.startsWith("<!--", i)) { i = html.indexOf("-->", i).let { if (it < 0) html.length else it + 3 }; continue }
                val end = html.indexOf('>', i); if (end < 0) break
                val tag = html.substring(i + 1, end); val closing = tag.startsWith("/")
                val name = tag.trimStart('/').takeWhile { it.isLetterOrDigit() || it == ':' }.lowercase().substringAfter(':')
                i = end + 1
                if (!closing && name in skipTags && !tag.endsWith("/")) { val e = html.indexOf("</$name", i, ignoreCase = true); if (e >= 0) i = (html.indexOf('>', e) + 1).let { if (it == 0) html.length else it } ; continue }
                if (name in blockTags) { flush(); inHeading = !closing && name.length == 2 && name[0] == 'h' && name[1].isDigit() }
            } else if (c == '&') {
                val end = html.indexOf(';', i); val known = if (end in i + 2..i + 10) entity(html.substring(i + 1, end)) else null
                if (known != null) { cur.append(known); i = end + 1 } else { cur.append('&'); i++ }
            } else { cur.append(c); i++ }
        }
        flush()
        return Chapter(title, paras.joinToString("\n"))
    }

    private val names = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "shy" to "", "ndash" to "–", "mdash" to "—", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "hellip" to "…", "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "agrave" to "à", "aacute" to "á", "acirc" to "â", "ccedil" to "ç", "ouml" to "ö", "uuml" to "ü", "auml" to "ä", "iuml" to "ï", "ocirc" to "ô", "oacute" to "ó", "iacute" to "í", "uacute" to "ú", "ntilde" to "ñ", "aelig" to "æ", "oelig" to "œ", "copy" to "©", "pound" to "£", "deg" to "°", "middot" to "·", "bull" to "•")

    private fun entity(s: String): String? {
        if (!s.startsWith("#")) return names[s]
        val code = if (s.startsWith("#x", true)) s.drop(2).toIntOrNull(16) else s.drop(1).toIntOrNull()
        return code?.takeIf { Character.isValidCodePoint(it) && it != 0 }?.let { String(Character.toChars(it)) }
    }
}
