package app.bookworm.voice

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The voice on the reader's own computer. */
const val FAR = "far"
class FarTrouble(message: String) : IOException(message)

/**
 * A voice model that runs on another computer and is spoken to the way OpenAI's speech service is ("audio/speech").
 * [voice] stays the same for a whole book; only the manner of speaking changes.
 */
class Far(address: String, private val key: String, private val model: String, private val voice: String, private val styled: Boolean) {
    private val base = tidy(address)

    private fun open(path: String): HttpURLConnection {
        val u = try { URL("$base/$path").also { if (it.host.isNullOrEmpty()) throw IOException() } } catch (_: Exception) { throw FarTrouble("That is not an address.") }
        if (u.protocol != "https" && !(u.protocol == "http" && near(u.host))) throw FarTrouble("Outside your own network the address has to begin with https://.")
        return (u.openConnection() as HttpURLConnection).apply { connectTimeout = 6_000; readTimeout = 120_000; instanceFollowRedirects = false; if (key.isNotEmpty()) setRequestProperty("Authorization", "Bearer $key") }
    }

    private fun <T> ask(path: String, body: JSONObject?, use: (ByteArray) -> T): T {
        val c = open(path)
        try {
            if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); val b = body.toString().toByteArray(); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val code = c.responseCode; val got = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
            when { code in 200..299 -> return use(got); code == 401 || code == 403 -> throw FarTrouble("Your computer did not accept the key."); code == 404 -> throw FarTrouble("Something answers at this address, but it does not make speech.")
                else -> { val said = got.decodeToString().take(4000).let { t -> try { val o = JSONObject(t); o.optJSONObject("error")?.optString("message") ?: o.optString("message").ifEmpty { o.optString("detail") } } catch (_: Exception) { "" } }.let { if (key.isEmpty()) it else it.replace(key, "…") }.trim().take(160); throw FarTrouble("Your computer could not say this" + if (said.isEmpty()) "." else ": ${said.trimEnd('.')}.") } }
        } catch (e: FarTrouble) { throw e } catch (_: java.net.SocketTimeoutException) { throw FarTrouble("Your computer took too long to answer.") } catch (_: IOException) { throw FarTrouble("Your computer does not answer. See that it is on, and on the same network.") } finally { c.disconnect() }
    }

    /** [text] spoken in the manner of [style]. */
    fun say(text: String, style: String?): Sound {
        val o = JSONObject().put("input", text).put("response_format", "wav"); if (model.isNotEmpty()) o.put("model", model); if (voice.isNotEmpty()) o.put("voice", voice)
        if (styled && !style.isNullOrEmpty()) { o.put("instructions", style); if (!base.startsWith("https://api.openai.com")) o.put("instruct", style) } // some programs know it by the shorter name
        val (x, rate) = ask("audio/speech", o, ::wave); if (x.size < rate / 20) throw FarTrouble("Your computer answered with silence."); return Sound(Engines.even(x, rate), rate)
    }

    /** The names of the voices there; empty where the program does not tell. */
    fun voices(): List<String> = try {
        ask("audio/voices", null) { b -> val t = b.decodeToString().trim(); val a = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).let { it.optJSONArray("voices") ?: it.optJSONArray("data") ?: JSONArray() }
            (0 until minOf(a.length(), 200)).mapNotNull { i -> (a.optJSONObject(i)?.let { v -> v.optString("name").ifEmpty { v.optString("id") } } ?: a.optString(i)).takeIf { it.isNotBlank() && it.length < 60 } }.distinct() }
    } catch (_: IOException) { emptyList() } catch (_: org.json.JSONException) { emptyList() }

    companion object {
        /** The voice that is set up now, if there is one. */
        @Volatile var now: Far? = null
        /** Told what went wrong, or null when it works again. */
        @Volatile var told: ((FarTrouble?) -> Unit)? = null
        /** Not asked again before this moment of the device's clock, after it did not answer. */
        @Volatile var rest = 0L

        fun tidy(a: String): String { var s = a.trim().trimEnd('/').removeSuffix("/audio/speech"); if (s.isEmpty()) return s; if ("://" !in s) s = (if (near(s.substringBefore('/').let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBefore(':') })) "http://" else "https://") + s; return if (s.substringAfter("://").contains('/')) s else "$s/v1" }

        /** Whether [host] can only be a computer on the reader's own network. */
        fun near(host: String): Boolean {
            val h = host.lowercase().trim('[', ']'); if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
            if (':' in h) return h == "::1" || Regex("(fe[89ab]|f[cd]).*").matches(h)
            val n = h.split('.').map { it.toIntOrNull() ?: return '.' !in h && h.isNotEmpty() }; if (n.size != 4 || n.any { it !in 0..255 }) return false
            return n[0] == 10 || n[0] == 127 || n[0] == 192 && n[1] == 168 || n[0] == 172 && n[1] in 16..31 || n[0] == 100 && n[1] in 64..127 || n[0] == 169 && n[1] == 254
        }

        /** Sound from a WAV file, both sides made one. A file that was sent while it was being made may not know its own length. */
        fun wave(b: ByteArray): Pair<FloatArray, Int> {
            fun n(i: Int, k: Int): Int { var r = 0; for (j in 0 until k) r = r or ((b[i + j].toInt() and 255) shl (8 * j)); return r }
            if (b.size < 44 || String(b, 0, 4, Charsets.ISO_8859_1) != "RIFF") throw FarTrouble("Your computer answered, but not with a WAV sound.")
            var at = 12; var form = 1; var sides = 1; var rate = 24000; var bits = 16
            while (at + 8 <= b.size) {
                val size = n(at + 4, 4); val from = at + 8
                when (String(b, at, 4, Charsets.ISO_8859_1)) {
                    "fmt " -> { if (from + 16 > b.size) break; form = n(from, 2); sides = n(from + 2, 2); rate = n(from + 4, 4); bits = n(from + 14, 2); if (form == 0xFFFE && size >= 26 && from + 26 <= b.size) form = n(from + 24, 2) }
                    "data" -> {
                        val w = bits / 8; if (sides !in 1..8 || rate !in 8000..192000 || !(form == 1 && bits in setOf(16, 24, 32) || form == 3 && bits == 32)) break
                        val have = b.size - from; val k = (if (size in 1..have) size else have) / (w * sides)
                        return FloatArray(k) { i -> var s = 0f; for (c in 0 until sides) { val p = from + (i * sides + c) * w; s += if (form == 3) Float.fromBits(n(p, 4)).let { if (it.isFinite()) it else 0f } else (n(p, w) shl (32 - bits)) / 2147483648f }; s / sides } to rate
                    }
                }
                if (size < 0 || size > b.size) break; at = from + size + (size and 1)
            }
            throw FarTrouble("Your computer sent a kind of sound that Bookworm does not know.")
        }
    }
}

/** Tells a voice that understands it how to read: the manner of the book, and what this very sentence asks for. */
object Manner {
    private const val STEADY = " Keep the same voice, unhurried and clear, like one person reading a book aloud."
    fun of(mood: Mood) = "Read as an audiobook narrator, " + when (mood) {
        Mood.Calm, Mood.Sleep, Mood.Lofi -> "calm, warm and gentle"; Mood.Rain -> "soft and a little wistful"; Mood.Fire -> "warm and close, as if telling a memory by the fire"; Mood.Romance, Mood.Jazz -> "tender and warm"
        Mood.Fantasy -> "with quiet wonder, like someone telling an old legend"; Mood.Adventure -> "lively and eager, with good momentum"; Mood.Mystery -> "low and measured, holding something back"; Mood.Suspense -> "tense and restrained"
        Mood.Horror -> "hushed and uneasy, slow, with dread"; Mood.Space -> "calm, precise and full of awe"; Mood.History, Mood.Epic -> "grave and dignified"; Mood.Eastern -> "warm and lyrical"; Mood.Children -> "bright, playful and friendly"
    } + "."
    private val CUES = listOf(
        Regex("\\b(whisper(ed|s|ing)?|murmur(ed|s|ing)?|under (his|her|their) breath|hushed|in a low voice)\\b") to "Say this sentence softly, almost whispering.",
        Regex("\\b(shout(ed|s|ing)?|scream(ed|s|ing)?|yell(ed|s|ing)?|roar(ed|s|ing)?|bellow(ed|s|ing)?)\\b") to "Say this sentence with force and urgency, without shouting.",
        Regex("\\b(wept|sobb(ed|ing)|tears|grief|mourn(ed|ing|ful)?|heartbroken|funeral)\\b") to "Say this sentence with quiet sadness.",
        Regex("\\b(laugh(ed|s|ing)?|giggl(ed|es|ing)|chuckl(ed|es|ing)|merrily|delighted|joyful(ly)?)\\b") to "Say this sentence lightly, with a smile.",
        Regex("\\b(furious(ly)?|enraged|snarl(ed|ing)?|hiss(ed|ing)|angrily|fury)\\b") to "Say this sentence with held-back anger.",
        Regex("\\b(terrified|terror|trembl(ed|ing)|horror|dread(ed)?|panic)\\b") to "Say this sentence tensely, with fear.",
    )
    /** A book of [mood], and the [sentence] that is to be said. The words are looked for in English only. */
    fun of(mood: Mood, sentence: String, lang: String, verse: Boolean = false): String {
        val cue = if (lang == "en") CUES.mapNotNull { (r, s) -> r.find(sentence.lowercase())?.let { it.range.first to s } }.minByOrNull { it.first }?.second else null
        return of(mood) + (if (verse) " This is a poem: let its rhythm be heard." else "") + (cue?.let { " $it" } ?: "") + STEADY
    }
}
