package app.bookworm.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ReportTrouble(message: String) : IOException(message)

/** A problem, written down for the people who make Bookworm. It becomes an issue on GitHub, where everybody can read it, so [Journal.clean] goes over the log first. */
object Report {
    const val REPO = "sherazi5110/bookworm"; const val KEY = "GitHub"
    private const val BODY = 60_000; /** An address longer than this is refused by GitHub or by the browser. */ private const val LINK = 7000

    fun title(said: String, crash: String?): String = said.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.let { if (it.length > 90) it.take(88).substringBeforeLast(' ') + "…" else it } ?: crash?.let { "It stopped: ${Journal.clean(it)}".take(120) } ?: "A problem in Bookworm"

    /** [log] with the newest entry last; as much of its end is taken as there is room for. */
    fun body(said: String, facts: String, log: List<String>, room: Int = BODY): String {
        val head = "${said.trim().take(8000).ifEmpty { "(nothing was written)" }}\n\n**Device**\n${Journal.clean(facts)}\n"; if (log.isEmpty()) return head
        val open = "\n**App log**\n```text\n"; val close = "\n```\n"; var left = room - head.length - open.length - close.length; val out = ArrayDeque<String>()
        // a fence inside the log would end the one round it
        for (l in log.asReversed()) { val c = Journal.clean(l).replace("```", "'''"); if (c.length + 1 > left) break; left -= c.length + 1; out.addFirst(c) }
        return if (out.isEmpty()) head else head + open + out.joinToString("\n") + close
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    /** GitHub's own page for a new issue, already filled in, for those who have no key: they only press the button there. */
    fun link(said: String, facts: String, log: List<String>, crash: String?): String {
        val start = "https://github.com/$REPO/issues/new?title=${enc(title(said, crash))}&body="; var room = LINK; var words = said.trim()
        while (true) { val l = start + enc(body(words, facts, if (room > 400) log else emptyList(), room)); if (l.length <= LINK) return l; if (room > 400) room = room * 4 / 5 else words = words.take(words.length * 3 / 4) }
    }

    /** Sends it with the reader's own key and gives the address of what became of it. */
    fun send(key: String, title: String, body: String, open: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }): String {
        val c = open("https://api.github.com/repos/$REPO/issues")
        try {
            c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = false; c.requestMethod = "POST"; c.doOutput = true
            for ((k, v) in listOf("Authorization" to "Bearer $key", "Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28", "User-Agent" to "Bookworm", "Content-Type" to "application/json")) c.setRequestProperty(k, v)
            c.outputStream.use { it.write(JSONObject().put("title", title).put("body", body).toString().toByteArray()) }
            when (val n = c.responseCode) {
                201 -> return JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).getString("html_url").takeIf { it.startsWith("https://github.com/") } ?: "https://github.com/$REPO/issues"
                401 -> throw ReportTrouble("GitHub does not know that key. It may have run out: make a new one.")
                403, 404 -> throw ReportTrouble(if (c.getHeaderField("x-ratelimit-remaining") == "0" || c.getHeaderField("retry-after") != null) "GitHub asks to wait a little. Try again in some minutes." else "That key may not write in $REPO. It needs “Issues: read and write” for it.")
                410 -> throw ReportTrouble("Reports are turned off for $REPO.")
                else -> throw ReportTrouble("GitHub did not take the report ($n). Try again later.")
            }
        } catch (e: ReportTrouble) { throw e } catch (e: org.json.JSONException) { throw ReportTrouble("GitHub gave an answer that could not be read. Look there before you send it again.") } catch (e: IOException) { throw ReportTrouble("GitHub cannot be reached. Is the internet on?") } catch (e: IllegalArgumentException) { throw ReportTrouble("That is not a GitHub key.") } finally { c.disconnect() }
    }
}
