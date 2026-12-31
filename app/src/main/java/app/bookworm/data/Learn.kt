package app.bookworm.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import app.bookworm.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * What helps to make Bookworm better: where it stops, where it is slow, and what an AI set right that the device had read wrongly.
 * Nothing is noted, and nothing leaves the device, unless the reader has said yes. Never noted: names of books, their sentences or pictures,
 * keys, names or addresses. Of a page the AI helped with, only single words that were misread, and where the balloons stood.
 */
object Learn {
    private const val MOST = 256_000L; private const val BATCH = 60_000; private const val JOB = 7100
    private val pen = Executors.newSingleThreadExecutor { r -> Thread(r, "learn").apply { isDaemon = true } }
    @Volatile private var home: File? = null; @Volatile private var app: Context? = null
    /** Whether problems and speed are noted, and whether what the AI set right is. */
    @Volatile var on = false; private set
    @Volatile var ai = false; private set

    /** Where notes go; empty in builds that have no such place, and then the reader is never asked. */
    fun place(c: Context): String = elsewhere ?: c.getString(R.string.learn_url)
    /** For tests. */ internal var elsewhere: String? = null
    private fun file(d: File) = File(d, "notes.jsonl"); private fun shelf(c: Context) = c.getSharedPreferences("learn", Context.MODE_PRIVATE)

    fun open(c: Context) { val a = c.applicationContext; app = a; home = File(a.filesDir, "learn"); val s = shelf(a); val there = place(a).isNotEmpty(); on = there && s.getBoolean("on", false); ai = there && s.getBoolean("ai", false) }
    /** Whether the question was put, or there is nothing to ask. */
    fun asked(c: Context) = place(c).isEmpty() || shelf(c).contains("on")
    /** What the reader has chosen. With both off, everything that was waiting is thrown away. */
    fun choose(c: Context, problems: Boolean, better: Boolean) {
        open(c); val there = place(c).isNotEmpty(); on = problems && there; ai = better && there; shelf(c).edit().putBoolean("on", on).putBoolean("ai", ai).apply()
        if (on || ai) plan(c) else { c.getSystemService(JobScheduler::class.java).cancel(JOB); home?.let { d -> pen.execute { file(d).delete() } } }
    }

    // ---- noting ----
    private fun line(kind: String, name: String, value: Long?, data: JSONObject?) = JSONObject().put("t", System.currentTimeMillis() / 60_000 * 60).put("k", kind).put("n", name.take(80)).also { if (value != null) it.put("v", value); if (data != null) it.put("d", data) }.toString()
    private fun put(l: String) { val d = home ?: return; synchronized(this) { try { d.mkdirs(); val f = file(d); if (f.length() < MOST) f.appendText(l + "\n") } catch (_: IOException) {} } }
    fun note(kind: String, name: String, value: Long? = null, vararg data: Pair<String, Any?>) {
        if (if (kind == "ai") !ai else !on) return; val o = if (data.isEmpty()) null else JSONObject().also { j -> data.forEach { (k, v) -> if (v != null) j.put(k, v) } }
        try { pen.execute { put(line(kind, name, value, o)) } } catch (_: java.util.concurrent.RejectedExecutionException) {}
    }
    /** How long something took, in milliseconds. */
    fun speed(what: String, ms: Long, vararg data: Pair<String, Any?>) = note("speed", what, ms, *data)
    /** Something went wrong: the same words as in the app's log, gone over by [Journal.clean]. What a mishandled answer said is left out: it may be the words of a book. */
    fun trouble(what: String) { if (on) note("problem", tidy(what).lineSequence().first(), null, "log" to tidy(what).take(3000)) }
    /** At once, since the app is about to end. */
    fun crash(what: String) { if (on) put(line("crash", tidy(what).lineSequence().drop(1).firstOrNull().orEmpty(), null, JSONObject().put("log", tidy(what).take(5000)))) }
    internal fun tidy(s: String) = Journal.clean(s).replace(Regex("(JSONException|XmlPullParserException|NumberFormatException|DateTimeParseException|MalformedInputException): [^\\n]*"), "$1").trim()

    /** Words the device read wrongly, each beside what stands there; [theirs] is the same text as the AI read it. */
    fun words(mine: List<String>, theirs: List<String>): List<List<String>> {
        fun bare(s: String) = s.trim { !it.isLetterOrDigit() }.lowercase()
        val a = mine.map(::bare).filter { it.isNotEmpty() }.take(400); val b = theirs.map(::bare).filter { it.isNotEmpty() }.take(400); if (a.isEmpty() || b.isEmpty()) return emptyList()
        val c = Array(a.size + 1) { IntArray(b.size + 1) }; for (i in a.indices.reversed()) for (j in b.indices.reversed()) c[i][j] = if (a[i] == b[j]) c[i + 1][j + 1] + 1 else maxOf(c[i + 1][j], c[i][j + 1])
        val out = ArrayList<List<String>>(); var i = 0; var j = 0
        while (i < a.size && j < b.size) { if (a[i] == b[j]) { i++; j++; continue }
            // where as many words differ on both sides, each stands for the one beside it
            var x = i; var y = j; while (x < a.size && y < b.size && a[x] != b[y]) if (c[x + 1][y] >= c[x][y + 1]) x++ else y++; if (x >= a.size || y >= b.size) { x = a.size; y = b.size }
            if (x - i == y - j) for (k in 0 until x - i) if (a[i + k] != b[j + k] && maxOf(a[i + k].length, b[j + k].length) <= 24) out += listOf(a[i + k], b[j + k]); i = x; j = y }
        return out.distinct().take(20)
    }

    // ---- sending ----
    private fun id(c: Context): String = shelf(c).let { s -> s.getString("id", null) ?: ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }.also { s.edit().putString("id", it).apply() } }
    private fun call(url: String, way: String, body: JSONObject): Int {
        val c = URL(url).openConnection() as HttpURLConnection
        try { c.requestMethod = way; c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = false; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("User-Agent", "Bookworm"); c.outputStream.use { it.write(body.toString().toByteArray()) }; return c.responseCode } finally { c.disconnect() }
    }
    /** The notes that are waiting, as they would be sent. */
    fun waiting(): List<String> { settle(); return synchronized(this) { home?.let(::file)?.takeIf { it.isFile }?.readLines()?.filter { it.isNotBlank() }.orEmpty() } }
    fun settle() { try { pen.submit {}.get(2, TimeUnit.SECONDS) } catch (_: Exception) {} }
    fun batch(c: Context, l: List<String>): JSONObject = JSONObject().put("id", id(c)).put("app", Journal.version(c)).put("android", Build.VERSION.SDK_INT).put("device", "${Build.MANUFACTURER} ${Build.MODEL}".take(60)).put("notes", JSONArray(l.map(::JSONObject)))
    /** Sends what is waiting. Slow; true if nothing is left to be sent. */
    fun send(c: Context, to: String = place(c)): Boolean {
        if (to.isEmpty() || !on && !ai) return true; val all = waiting(); var at = 0
        while (at < all.size) { if (!on && !ai) return true; var n = 0; val l = ArrayList<String>(); while (at + l.size < all.size && l.size < 200 && (l.isEmpty() || n + all[at + l.size].length < BATCH)) { n += all[at + l.size].length + 1; l += all[at + l.size] }
            val code = try { call("$to/v1/notes", "POST", batch(c, l)) } catch (_: IOException) { return false } catch (_: org.json.JSONException) { 400 }
            // what the server will never take is not kept for ever
            if (code !in 200..299 && code !in setOf(400, 413)) return false; at += l.size
            synchronized(this) { home?.let(::file)?.let { f -> val rest = f.takeIf { it.isFile }?.readLines()?.drop(l.size).orEmpty(); if (rest.isEmpty()) f.delete() else f.writeText(rest.joinToString("\n") + "\n") } } }
        return true
    }
    /** Has everything deleted that was ever sent from this device, and begins under another number. */
    fun forget(c: Context, to: String = place(c)): Boolean { val s = shelf(c); val was = s.getString("id", null); settle(); synchronized(this) { home?.let { file(it).delete() } }; if (was == null || to.isEmpty()) return true
        return try { (call("$to/v1/notes", "DELETE", JSONObject().put("id", was)) in 200..299).also { if (it) s.edit().remove("id").apply() } } catch (_: IOException) { false } }

    /** Twice a day, when there is internet and the battery is not low. */
    private fun plan(c: Context) { try { val j = c.getSystemService(JobScheduler::class.java); if (j.getPendingJob(JOB) == null) j.schedule(JobInfo.Builder(JOB, ComponentName(c, LearnJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).setPeriodic(12 * 3_600_000L).build()) } catch (e: RuntimeException) { Journal.trouble("Planning to send notes", e) } } // sending notes is never worth an end of the app
    /** At every start: whoever has said yes has the job, even if it could not be planned at the time. */
    fun keep() { val c = app ?: return; if (on || ai) try { pen.execute { plan(c) } } catch (_: java.util.concurrent.RejectedExecutionException) {} }
    /** After a crash the notes go out soon, not only tonight. */
    fun soon() { val c = app ?: return; if (on || ai) { plan(c); try { pen.execute { send(c) } } catch (_: java.util.concurrent.RejectedExecutionException) {} } }
}

/** Sends the notes while nobody is looking. */
class LearnJob : JobService() {
    @Volatile private var over = false
    override fun onStartJob(p: JobParameters): Boolean { Learn.open(this); if (!Learn.on && !Learn.ai) return false; Thread { val done = try { Learn.send(applicationContext) } catch (_: Exception) { false }; if (!over) jobFinished(p, !done) }.start(); return true }
    override fun onStopJob(p: JobParameters): Boolean { over = true; return true }
}
