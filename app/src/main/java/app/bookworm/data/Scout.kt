package app.bookworm.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import org.json.JSONObject
import java.io.File

/**
 * Looks through the storage of the device for books, once Android has been told that it may. It takes book files and comics only:
 * PDFs, texts and Word files are often letters and bills, so those are left for the reader to choose.
 * What has been looked at is remembered, so a book that was deleted from the shelf does not come back.
 */
class Scout(private val context: Context) {
    /** Whether the storage may be looked through, and where to begin; both can be lent to a test. */
    var allowed: () -> Boolean = { if (Build.VERSION.SDK_INT >= 30) try { Environment.isExternalStorageManager() } catch (_: RuntimeException) { false /* no storage is there just now */ } else context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED }
    @Suppress("DEPRECATION")
    var roots: () -> List<File> = { (listOf(Environment.getExternalStorageDirectory()) + context.getExternalFilesDirs(null).filterNotNull().map { File(it.path.substringBefore("/Android/")) }).distinctBy { it.path } }

    private val list = File(context.filesDir, "looked.json"); private val lock = Any()
    private fun read() = try { JSONObject(list.readText()) } catch (_: Exception) { JSONObject() }
    private fun write(f: (JSONObject) -> Unit) = synchronized(lock) { val o = read(); f(o); val t = File(list.path + ".new"); t.writeText(o.toString()); t.renameTo(list); Unit }
    private fun mark(f: File) = "${f.length()} ${f.lastModified()}"

    /** Book files nobody has looked at yet, the oldest first, so that the newest ends up in front. */
    fun find(now: Long = System.currentTimeMillis()): List<File> {
        val seen = synchronized(lock) { read() }; val out = ArrayList<File>()
        fun walk(d: File, deep: Int, top: Boolean) { for (f in d.listFiles() ?: return) {
            if (f.name.startsWith(".") || top && f.name == "Android") continue
            if (f.isDirectory) { if (deep < 14 && f.canonicalFile.name == f.name) walk(f, deep + 1, false) }
            // a file that was changed a moment ago may still be on its way
            else if (f.extension.lowercase() in KINDS && f.length() > 0 && now - f.lastModified() !in 0..4000 && seen.optString(f.path) != mark(f)) out += f
        } }
        roots().forEach { walk(it, 0, true) }; return out.sortedBy { it.lastModified() }
    }
    fun looked(l: List<File>) = write { o -> l.forEach { o.put(it.path, mark(it)) } }
    /** A book that was taken off the shelf stays off it. */
    fun gone(id: String) = write { it.put("gone:$id", 1) }
    fun isGone(id: String) = synchronized(lock) { read() }.has("gone:$id")
    /** Whether there is room to keep a copy of [f] and some to spare. */
    fun fits(f: File) = context.filesDir.usableSpace > f.length() * 2 + 300_000_000L
    /** A PDF under a wrong name is still a PDF. */
    fun isPdf(f: File) = f.inputStream().use { s -> val b = ByteArray(5); s.read(b) == 5 && String(b, Charsets.ISO_8859_1) == "%PDF-" }

    companion object { val KINDS = setOf("epub", "mobi", "azw", "azw3", "prc", "fb2", "cbz", "cbr", "cb7")
        /** What such a file must turn out to be; a page of plain text called .epub is not a book. */
        val BOOKS = setOf(Format.EPUB, Format.MOBI, Format.FB2, Format.CBZ) }
}
