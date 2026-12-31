package app.bookworm.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The app's log: what was done and what went wrong, kept on this device only. Names of books stand between « and », so that [clean] can
 * take them out before anything is shown to others. Words of a book, and keys, are never written here.
 */
object Journal {
    private const val MOST = 400_000L
    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val pen = Executors.newSingleThreadExecutor { r -> Thread(r, "journal").apply { isDaemon = true } }
    @Volatile private var dir: File? = null; private var watched = false
    /** Goes up whenever something is written. */
    val turns = MutableStateFlow(0)
    /** What stopped the app the last time, until it has been told. */
    @Volatile var crash: String? = null

    private fun now(d: File) = File(d, "log.txt"); private fun old(d: File) = File(d, "log-before.txt"); private fun mark(d: File) = File(d, "crash.txt")

    fun open(c: Context) {
        val d = File(c.filesDir, "log").apply { mkdirs() }; dir = d; Learn.open(c); Learn.keep()
        crash = mark(d).takeIf { it.isFile }?.let { f -> try { f.readText().take(300).ifEmpty { null } } catch (_: java.io.IOException) { null }.also { f.delete() } }; if (crash != null) Learn.soon()
        if (!watched) { watched = true; val next = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e -> try { dir?.let { x -> val l = "in ${t.name}\n${trace(e, 40)}"; put(x, line("CRASH", l)); Learn.crash(l); mark(x).writeText(first(e)) } } catch (_: Throwable) {}; next?.uncaughtException(t, e) } }
        note("Bookworm ${version(c)} starts, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}")
        if (Build.VERSION.SDK_INT >= 30) pen.execute { try { ends(c) } catch (_: Exception) {} }
    }

    fun note(what: String) = write("", what)
    /** Something went wrong, though the app goes on. */
    fun trouble(where: String, e: Throwable) = trouble("$where\n${trace(e, 14)}")
    fun trouble(what: String) { write("PROBLEM", what); Learn.trouble(what) }

    private fun write(kind: String, what: String) { val d = dir ?: return; val l = line(kind, what); try { pen.execute { try { put(d, l) } catch (_: java.io.IOException) {} } } catch (_: java.util.concurrent.RejectedExecutionException) {} }
    private fun line(kind: String, what: String) = "${LocalDateTime.now().format(STAMP)} ${if (kind.isEmpty()) "" else "$kind "}${what.trim().take(6000).replace("\n", "\n    ")}\n"
    @Synchronized private fun put(d: File, l: String) { d.mkdirs(); val f = now(d); if (f.length() > MOST) { old(d).delete(); f.renameTo(old(d)) }; f.appendText(l); turns.value++ }

    /** Every entry, the oldest first; what belongs to one entry stays together. */
    fun read(): List<String> {
        val d = dir ?: return emptyList(); settle(); val out = ArrayList<String>()
        synchronized(this) { for (f in listOf(old(d), now(d))) if (f.isFile) for (l in f.readLines()) if (l.startsWith("    ") && out.isNotEmpty()) out[out.size - 1] = out.last() + "\n" + l else out += l }
        return out
    }
    fun bad(entry: String) = entry.substringBefore('\n').drop(24).let { it.startsWith("PROBLEM") || it.startsWith("CRASH") }
    fun clear() { val d = dir ?: return; settle(); synchronized(this) { old(d).delete(); now(d).delete(); turns.value++ } }
    /** Waits until all that was noted is in the file. */
    fun settle() { try { pen.submit {}.get(2, TimeUnit.SECONDS) } catch (_: Exception) {} }

    /** Why Android ended the app: it froze, a part of it broke below Java, or there was no memory left. */
    @androidx.annotation.RequiresApi(30)
    private fun ends(c: Context) {
        val p = c.getSharedPreferences("log", Context.MODE_PRIVATE); val since = p.getLong("ends", 0); val all = c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 8).filter { it.timestamp > since }.sortedBy { it.timestamp }; if (all.isEmpty()) return
        p.edit().putLong("ends", all.last().timestamp).apply()
        for (x in all) {
            val why = when (x.reason) { ApplicationExitInfo.REASON_ANR -> "it did not answer"; ApplicationExitInfo.REASON_CRASH_NATIVE -> "a crash in a library"; ApplicationExitInfo.REASON_CRASH -> "a crash"; ApplicationExitInfo.REASON_LOW_MEMORY -> "no memory was left"; ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "it used too much"; ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "it could not start"; ApplicationExitInfo.REASON_SIGNALED -> "Android ended it (signal ${x.status})"; else -> continue }
            val at = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(x.timestamp), java.time.ZoneId.systemDefault()).format(STAMP); val froze = x.reason == ApplicationExitInfo.REASON_ANR
            // where the main thread stood when it froze
            val stood = if (froze) try { x.traceInputStream?.bufferedReader()?.use { r -> r.lineSequence().dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.take(30).joinToString("\n") }.orEmpty() } catch (_: java.io.IOException) { "" } else ""
            trouble("Ended at $at: $why, with ${x.pss / 1024} MB in use. ${x.description.orEmpty().take(200)}\n$stood"); if (froze || x.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) crash = crash ?: "Bookworm ended: $why"
        }
    }

    fun version(c: Context): String = try { c.packageManager.getPackageInfo(c.packageName, 0).let { "${it.versionName.orEmpty()} (${it.longVersionCode})" } } catch (_: Exception) { "" }
    private fun first(e: Throwable): String { var r = e; while (r.cause != null && r.cause !== r) r = r.cause!!; return "${r.javaClass.simpleName} at ${r.stackTrace.firstOrNull { it.className.startsWith("app.bookworm") } ?: r.stackTrace.firstOrNull() ?: "an unknown place"}" }
    private fun trace(e: Throwable, most: Int): String { val b = StringBuilder(); var x: Throwable? = e; var n = 0
        while (x != null && n++ < 4) { b.append(if (n > 1) "caused by " else "").append(x.javaClass.name).append(x.message?.let { ": " + it.lineSequence().first().take(200) }.orEmpty()).append('\n'); x.stackTrace.take(most).forEach { b.append("  at ").append(it).append('\n') }; x = x.cause?.takeIf { it !== x } }
        return b.toString() }

    /** Without the names of books and files, addresses, mail addresses and anything that looks like a key. */
    fun clean(s: String): String = s.replace(Regex("«[^»]*»?"), "«a book»")
        .replace(Regex("content://\\S+"), "content://…").replace(Regex("file://\\S+"), "file://…")
        .replace(Regex("(https?://)([^/\\s?#]+)([^\\s)\"']*)")) { m -> val h = m.groupValues[2].substringAfterLast('@'); m.groupValues[1] + (if (Regex("(?:.*\\.)?(?:openlibrary\\.org|googleapis\\.com|archive\\.org|github\\.com|githubusercontent\\.com|huggingface\\.co|hf\\.co|comics\\.org|freepd\\.com|openai\\.com|anthropic\\.com|openrouter\\.ai)(?::\\d+)?").matches(h)) h else "…") + (if (m.groupValues[3].length > 1) "/…" else "") }
        .replace(Regex("/(?:data|storage|sdcard|mnt)/[^\\n]*?(?=: | \\(|\\)|$)", RegexOption.MULTILINE), "/…")
        .replace(Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+"), "…@…").replace(Regex("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b"), "…")
        .replace(Regex("\\b(?:sk|pk|gh[pousr]|github_pat|AIza|hf|xai|gsk)[-_A-Za-z0-9]{12,}"), "…").replace(Regex("(?i)(bearer\\s+)\\S+"), "$1…").replace(Regex("\\b(?=[A-Za-z_-]*\\d)[A-Za-z0-9_-]{32,}\\b"), "…")
}
