package app.bookworm.voice

import android.content.Context
import android.graphics.RectF
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.min

/** The companies whose AI can read a page. Each reader brings a key of their own. */
enum class Maker(val label: String, val base: String, val where: String) {
    Gemini("Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "aistudio.google.com"),
    OpenAI("OpenAI", "https://api.openai.com/v1", "platform.openai.com"),
    Claude("Claude", "https://api.anthropic.com/v1", "platform.claude.com"),
    Other("Another one", "", "")
}

/** Something the AI's company said no to, in words for the reader. [later] when it may work after a while. */
class AiTrouble(message: String, val later: Boolean = false, /** It is only busy: worth another try in a moment. */ val busy: Boolean = false) : IOException(message)

/** Has an AI on the internet write down what stands on the picture of a page. */
class Ai(val maker: Maker, private val key: String, val model: String, base: String = "") {
    private val base = (if (maker == Maker.Other || base.isNotBlank()) base else maker.base).trim().trimEnd('/').removeSuffix("/chat/completions")

    private fun call(path: String, body: JSONObject?): JSONObject {
        if (!base.startsWith("https://") && !base.startsWith("http://127.0.0.1")) throw AiTrouble("The address has to begin with https://.")
        val c = try { URL("$base/$path").openConnection() as HttpURLConnection } catch (_: Exception) { throw AiTrouble("That is not an address.") }
        try {
            c.connectTimeout = 20_000; c.readTimeout = 180_000; c.setRequestProperty("Accept", "application/json"); c.instanceFollowRedirects = false
            when (maker) { Maker.Gemini -> c.setRequestProperty("x-goog-api-key", key); Maker.Claude -> { c.setRequestProperty("x-api-key", key); c.setRequestProperty("anthropic-version", "2026-10-21") }; else -> c.setRequestProperty("Authorization", "Bearer $key") }
            if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); val b = body.toString().toByteArray(); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val code = c.responseCode; val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            if (code !in 200..299) throw trouble(code, text)
            return try { JSONObject(text) } catch (_: Exception) { throw AiTrouble("That address did not answer like an AI does.") }
        } catch (e: AiTrouble) { throw e } catch (_: java.net.SocketTimeoutException) { throw AiTrouble("${maker.name()} took too long to answer.", true, true) } catch (_: IOException) { throw AiTrouble("${maker.name()} cannot be reached. Is the internet on?", true) } finally { c.disconnect() }
    }

    private fun Maker.name() = if (this == Maker.Other) "The AI" else label
    private fun trouble(code: Int, text: String): AiTrouble {
        val said = try { val o = JSONObject(text); (o.optJSONObject("error")?.optString("message") ?: o.optString("message")).orEmpty() } catch (_: Exception) { "" }.replace(key, "…").trim().take(160)
        return when {
            code == 401 || code == 403 || "api key" in said.lowercase() || "api_key" in said.lowercase() -> AiTrouble("${maker.name()} did not accept the key.")
            code == 402 || code == 429 -> AiTrouble("${maker.name()} says the limit of your account is reached. Try again later, or look at your account there.", true)
            code == 404 -> AiTrouble("${maker.name()} does not know this model. Choose another one.")
            code >= 500 -> AiTrouble("${maker.name()} has a problem at the moment.", true, true)
            else -> AiTrouble("${maker.name()} said no" + if (said.isEmpty()) "." else ": $said")
        }
    }

    /** What this key can use, the most fitting first. */
    fun models(): List<String> = when (maker) {
        Maker.Gemini -> { val a = call("models?pageSize=200", null).optJSONArray("models") ?: JSONArray(); a.list().filter { m -> (m.optJSONArray("supportedGenerationMethods")?.let { x -> (0 until x.length()).any { x.optString(it) == "generateContent" } } ?: true) }.map { it.optString("name").removePrefix("models/") } }
        else -> { val o = call(if (maker == Maker.Claude) "models?limit=100" else "models", null); (o.optJSONArray("data") ?: JSONArray()).list().sortedByDescending { it.optLong("created") }.map { it.optString("id") } }
    }.filter { it.isNotEmpty() && !BLIND.containsMatchIn(it) }.let { l -> best(l)?.let { b -> listOf(b) + (l - b) } ?: l }

    private fun best(l: List<String>): String? = when (maker) {
        Maker.Claude -> l.firstOrNull { it == "claude-opus-5-6" } ?: l.firstOrNull()
        Maker.Gemini -> l.filter { Regex("gemini-[\\d.]+-flash").matches(it) }.maxByOrNull { Regex("[\\d.]+").find(it)?.value?.toFloatOrNull() ?: 0f } ?: l.firstOrNull { "flash" in it }
        Maker.OpenAI -> l.firstOrNull { it.startsWith("gpt-") && !Regex("mini|nano|\\d{4}-\\d\\d|codex|search|pro").containsMatchIn(it) } ?: l.firstOrNull { it.startsWith("gpt-") }
        Maker.Other -> null
    }

    /** The lines on a picture (a JPEG) of a page in [lang]; an empty line stands between paragraphs. */
    fun read(jpeg: ByteArray, lang: String): String = see(jpeg, ask(LANGUAGES_EN[lang]))

    /** The model that stands in while the chosen one is overloaded, and until when. */
    @Volatile private var spare: String? = null; @Volatile private var until = 0L
    /** What it answers to [ask] about a picture. A busy model is asked again after a moment, and then one of its brothers. */
    fun see(jpeg: ByteArray, ask: String): String {
        val now = android.os.SystemClock.elapsedRealtime(); spare?.takeIf { now < until }?.let { m -> try { return look(jpeg, ask, m) } catch (_: AiTrouble) { spare = null } }
        for (wait in longArrayOf(900, 2600)) try { return look(jpeg, ask, model) } catch (e: AiTrouble) { if (!e.busy) throw e; pause(wait) }
        val e = try { return look(jpeg, ask, model) } catch (e: AiTrouble) { if (!e.busy || maker == Maker.Other) throw e; e }
        val other = try { brother(models()) } catch (_: AiTrouble) { null } ?: throw e
        return look(jpeg, ask, other).also { spare = other; until = android.os.SystemClock.elapsedRealtime() + 10 * 60_000 }
    }
    private fun pause(ms: Long) = try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw AiTrouble("Stopped.", true) }
    /** A model of the same kind as the one chosen, which costs no more than it: another edition of it. */
    internal fun brother(l: List<String>): String? { val kind = listOf("flash-lite", "flash", "pro", "mini", "nano", "haiku", "sonnet", "opus", "gpt").firstOrNull { it in model } ?: return null; return l.firstOrNull { it != model && kind in it && ("lite" in it) == ("lite" in model) && !Regex("preview|exp|latest").containsMatchIn(it) } }

    private fun look(jpeg: ByteArray, ask: String, model: String): String {
        val pic = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        val said = when (maker) {
            Maker.Gemini -> call("models/$model:generateContent", JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", pic))).put(JSONObject().put("text", ask)))))).let { o ->
                val c = o.optJSONArray("candidates")?.optJSONObject(0); if (c?.optString("finishReason") == "MAX_TOKENS") throw AiTrouble("The page was too long for this model."); (c?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()).list().filter { !it.optBoolean("thought") }.joinToString("") { it.optString("text") } }
            Maker.Claude -> call("messages", JSONObject().put("model", model).put("max_tokens", 16_000).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", pic))).put(JSONObject().put("type", "text").put("text", ask)))))).let { o ->
                when (o.optString("stop_reason")) { "refusal" -> throw AiTrouble("Claude would not read this page."); "max_tokens" -> throw AiTrouble("The page was too long for this model.") }; (o.optJSONArray("content") ?: JSONArray()).list().filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") } }
            else -> call("chat/completions", JSONObject().put("model", model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", ask)).put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$pic"))))))).let { o ->
                val c = o.optJSONArray("choices")?.optJSONObject(0); if (c?.optString("finish_reason") == "length") throw AiTrouble("The page was too long for this model."); c?.optJSONObject("message")?.let { if (it.isNull("content")) "" else it.optString("content") }.orEmpty() }
        }
        val t = said.trim().removePrefix("```text").removePrefix("```").removeSuffix("```").trim(); return if (t == EMPTY) "" else t
    }

    companion object {
        private const val EMPTY = "[no text]"
        private val BLIND = Regex("embed|whisper|tts|audio|realtime|moderation|dall-e|image|transcribe|davinci|babbage|instruct|veo|imagen|aqa|lyria|robotics|live|sora|gpt-3|native", RegexOption.IGNORE_CASE)
        private val LANGUAGES_EN = mapOf("ur" to "Urdu (Nastaliq script)", "fa" to "Persian", "ar" to "Arabic", "hi" to "Hindi", "en" to "English", "fr" to "French", "es" to "Spanish", "it" to "Italian", "de" to "German", "el" to "Greek", "pt" to "Portuguese", "tr" to "Turkish", "ru" to "Russian", "zh" to "Chinese", "ja" to "Japanese", "ko" to "Korean")
        fun ask(language: String?) = "This is a scanned page of a book" + (language?.let { " in $it" } ?: "") + ". Write down exactly the text that is printed on it, from the top to the bottom, in reading order. One line of output for each printed line, and an empty line between paragraphs. " +
            "If two half-lines of a verse stand side by side, write each on a line of its own, in the order they are read. Keep the spelling, the vowel signs and the punctuation as printed. Do not correct, translate, explain or leave out anything, and do not use any formatting. If there is no text on the page, write only $EMPTY"
        private fun JSONArray.list() = (0 until length()).mapNotNull { optJSONObject(it) }

        /** The one that reads scanned pages now; null while the reader has not turned this on. */
        @Volatile var now: Ai? = null
        /** Told after each page: null when it went well. */
        @Volatile var told: ((AiTrouble?) -> Unit)? = null
        /** After trouble, pages are read on the device alone for a while. */
        @Volatile var rest = 0L
        /** Leaves it alone for a while: shortly if it was only busy, longer if the account has reached its limit. */
        fun hold(e: AiTrouble) { rest = android.os.SystemClock.elapsedRealtime() + if (e.busy) 40_000 else 5 * 60_000 }

        // ---- what the AI says, laid over what the device saw ----
        /** Gives each word the AI read its place on the page, from the words the device found there. Null when the two have nothing to do with each other. */
        fun lay(text: String, seen: List<Word>, rtl: Boolean): List<Word>? {
            class Bit(val t: String, val apart: Boolean, val row: Int)
            val bits = ArrayList<Bit>(); var gap = true; var row = -1; for (l in text.lines()) { if (l.isBlank()) { gap = true; continue }; row++; l.trim().split(Regex("\\s+")).forEachIndexed { i, w -> bits += Bit(w, gap && i == 0, row) }; gap = false }
            if (bits.isEmpty()) return null; val dev = seen.filter { it.text.isNotBlank() }
            // nothing was found on the page: the lines are taken to be spread evenly
            if (dev.size < 3) { val rows = bits.groupBy { it.row }; var block = 0; return rows.flatMap { (r, l) -> val y = .08f + .84f * r / rows.size; val h = .84f / rows.size * .8f; if (l[0].apart) block++; share(l.map { it.t }, listOf(RectF(.1f, y, .9f, y + h)), rtl).mapIndexed { i, b -> Word(l[i].t, b, r, block) } } }
            fun bare(s: String) = buildString { for (c in s.lowercase()) if (c.isLetterOrDigit()) append(SAME[c] ?: c) }
            val a = bits.map { bare(it.t) }; val b = dev.map { bare(it.text) }; val n = a.size; val m = b.size
            // the cheapest way to turn one row of words into the other
            val cost = Array(n + 1) { FloatArray(m + 1) }; val step = Array(n + 1) { ByteArray(m + 1) }
            for (i in 1..n) { cost[i][0] = i * MISS; step[i][0] = 1 }; for (j in 1..m) { cost[0][j] = j * MISS; step[0][j] = 2 }
            for (i in 1..n) for (j in 1..m) { val s = cost[i - 1][j - 1] + apart(a[i - 1], b[j - 1]); val x = cost[i - 1][j] + MISS; val y = cost[i][j - 1] + MISS; if (s <= x && s <= y) { cost[i][j] = s } else if (x <= y) { cost[i][j] = x; step[i][j] = 1 } else { cost[i][j] = y; step[i][j] = 2 } }
            val to = IntArray(n) { -1 }; var i = n; var j = m; var near = 0f; var pairs = 0
            while (i > 0 || j > 0) when (step[i][j].toInt()) { 0 -> { i--; j--; to[i] = j; near += 1 - apart(a[i], b[j]); pairs++ }; 1 -> i--; else -> j-- }
            // an answer about something else altogether, such as an apology, resembles nothing
            if (pairs < 3 || near / pairs < .22f || n < m * .35f) return null
            val box = arrayOfNulls<RectF>(n); val line = IntArray(n); var k = 0
            while (k < n) {
                if (to[k] >= 0) { box[k] = dev[to[k]].box; line[k] = dev[to[k]].line; k++; continue }
                var e = k; while (e < n && to[e] < 0) e++; val before = if (k > 0) to[k - 1] else -1; val after = if (e < n) to[e] else m; val free = (before + 1 until after).toList()
                if (free.isNotEmpty()) { val l = share((k until e).map { bits[it].t }, free.map { dev[it].box }, rtl); for (q in k until e) { box[q] = l[q - k]; line[q] = dev[free.minByOrNull { f -> kotlin.math.abs(dev[f].box.centerX() - l[q - k].centerX()) + 9 * kotlin.math.abs(dev[f].box.centerY() - l[q - k].centerY()) }!!].line } }
                else { // two words the device took for one: they share its place
                    // with the word before or the one after, whichever they make a better match with
                    val more = a.subList(k, e).joinToString(""); val back = before >= 0 && (after >= m || if (bits[k].row != bits[e].row || bits[k - 1].row != bits[k].row) bits[k].row == bits[k - 1].row else run { val x = apart(a[k - 1] + more, b[before]) - apart(a[k - 1], b[before]); val y = apart(more + a[e], b[after]) - apart(a[e], b[after]); if (x == y) bits[k].row == bits[k - 1].row else x < y }); val from = if (back) k - 1 else k; val end = if (back) e else e + 1; val d = dev[if (back) before else after]; val l = share((from until end).map { bits[it].t }, listOf(d.box), rtl); for (q in from until end) { box[q] = l[q - from]; line[q] = d.line } }
                // the word that gave up part of its place has been dealt with as well
                k = if (e < n && box[e] != null) e + 1 else e
            }
            var block = 0; var was = -1; var own = -1; return bits.mapIndexed { q, x -> val d = if (to[q] >= 0) dev[to[q]].block else own; if (x.apart || q > 0 && x.row != bits[q - 1].row && d != own && own >= 0) block++; own = d; was = maxOf(was, line[q]); Word(x.t, box[q]!!, was, block) }
        }

        /** Room for some words, in order, in these places. */
        private fun share(words: List<String>, places: List<RectF>, rtl: Boolean): List<RectF> {
            val wide = places.sumOf { it.width().toDouble() }.toFloat().coerceAtLeast(1e-5f); val all = words.sumOf { it.length + .6 }.toFloat(); var x = 0f
            val at = words.map { w -> val mid = (x + (w.length + .6f) / 2) / all * wide; x += w.length + .6f; var s = 0f; var p = 0; while (p < places.size - 1 && s + places[p].width() < mid) { s += places[p].width(); p++ }; p }
            val out = ArrayList<RectF>(); var i = 0
            while (i < words.size) { var e = i; while (e < words.size && at[e] == at[i]) e++; val r = places[at[i]]; val n = (i until e).sumOf { words[it].length + .6 }.toFloat(); var s = 0f
                for (k in i until e) { val u = s / n; s += words[k].length + .6f; val v = s / n; out += if (rtl) RectF(r.right - v * r.width(), r.top, r.right - u * r.width(), r.bottom) else RectF(r.left + u * r.width(), r.top, r.left + v * r.width(), r.bottom) }; i = e }
            return out
        }

        private const val MISS = .62f
        private val SAME = mapOf('ي' to 'ی', 'ى' to 'ی', 'ك' to 'ک', 'ھ' to 'ہ', 'ه' to 'ہ', 'ة' to 'ہ', 'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا')
        /** From 0 for the same word to 1 for one that has nothing in common. */
        private fun apart(a: String, b: String): Float {
            if (a == b) return 0f; if (a.isEmpty() || b.isEmpty()) return 1f; if (a.length > b.length * 3 || b.length > a.length * 3) return 1f
            var p = IntArray(b.length + 1) { it }; for (i in a.indices) { val q = IntArray(b.length + 1); q[0] = i + 1; for (j in b.indices) q[j + 1] = min(min(p[j + 1], q[j]) + 1, p[j] + if (a[i] == b[j]) 0 else 1); p = q }
            return p[b.length].toFloat() / maxOf(a.length, b.length)
        }
    }
}

/** Keeps the keys: locked with a key of the device's own that never leaves it, and in no backup of the app. */
class Keys(context: Context, private val lock: () -> SecretKey = ::device) {
    private val shelf = context.getSharedPreferences("keys", Context.MODE_PRIVATE)
    fun has(m: Maker) = has(m.name); fun get(m: Maker) = get(m.name); fun put(m: Maker, key: String) = put(m.name, key); fun drop(m: Maker) = drop(m.name)
    fun has(m: String) = shelf.contains(m)
    fun get(m: String): String? = try { shelf.getString(m, null)?.split('.')?.let { (iv, t) -> val c = Cipher.getInstance(WAY); c.init(Cipher.DECRYPT_MODE, lock(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))); c.doFinal(Base64.decode(t, Base64.NO_WRAP)).decodeToString() } } catch (_: Exception) { null }
    /** Whether it could be kept. */
    fun put(m: String, key: String): Boolean = try { val c = Cipher.getInstance(WAY); c.init(Cipher.ENCRYPT_MODE, lock()); val t = c.doFinal(key.trim().toByteArray()); shelf.edit().putString(m, Base64.encodeToString(c.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(t, Base64.NO_WRAP)).apply(); true } catch (_: Exception) { false }
    fun drop(m: String) = shelf.edit().remove(m).apply()
    companion object {
        private const val WAY = "AES/GCM/NoPadding"
        private fun device(): SecretKey { val s = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }; (s.getKey("bookworm-keys", null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder("bookworm-keys", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()) }.generateKey() }
    }
}
