package app.bookworm.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Copies of everything the app remembers. A full backup is one ZIP file with the reading history and every book, cover, font
 * and picture. The daily one inside the app holds the history only, as the books are already on the device.
 */
class Backup(private val context: Context) {
    private val home = context.filesDir.canonicalFile; private val dir = File(home, "backups").apply { mkdirs() }

    fun write(to: OutputStream, m: Memory) = ZipOutputStream(to.buffered()).use { z ->
        z.putNextEntry(ZipEntry(MEMORY)); z.write(swap(Store.json(m), home.path, HOME).toString().toByteArray()); z.closeEntry()
        for (f in FOLDERS) File(home, f).listFiles()?.filter { it.isFile }?.forEach { file -> z.putNextEntry(ZipEntry("$f/${file.name}")); file.inputStream().use { it.copyTo(z) }; z.closeEntry() }
    }

    /** Checks the whole file before anything on the device is touched. */
    fun read(from: InputStream): Memory {
        val temp = File(context.cacheDir, "restore-${System.nanoTime()}").apply { mkdirs() }
        try {
            var memory: Memory? = null
            ZipInputStream(from.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.name == MEMORY) memory = parse(String(z.readBytes()))
                    else if (Regex("(${FOLDERS.joinToString("|")})/[^/\\\\]+").matches(e.name) && ".." !in e.name) File(temp, e.name).apply { parentFile!!.mkdirs() }.outputStream().use { z.copyTo(it) }
                }
            }
            val m = memory ?: throw ImportProblem("That is not a Bookworm backup.")
            for (f in FOLDERS) File(temp, f).listFiles()?.forEach { it.copyTo(File(File(home, f).apply { mkdirs() }, it.name), true) }
            return whole(m)
        } catch (e: ImportProblem) { throw e } catch (e: Exception) { throw ImportProblem("That backup is damaged, so nothing was changed.") } finally { temp.deleteRecursively() }
    }

    private fun parse(s: String) = Store.parse(swap(JSONObject(s), HOME, home.path))

    /** Leaves out books whose files are gone, or that point outside the app's own folder. */
    private fun whole(m: Memory): Memory {
        fun ok(p: String?) = p != null && File(p).canonicalPath.startsWith(home.path + "/") && File(p).isFile
        return m.copy(imported = m.imported.filter { ok(it.filePath) }.map { if (it.coverPath == null || ok(it.coverPath)) it else it.copy(coverPath = null) })
    }

    /** Paths depend on the device, so they are stored without its own folder. */
    private fun swap(o: JSONObject, a: String, b: String): JSONObject = JSONObject().also { n -> o.keys().forEach { k -> n.put(k, one(o.get(k), a, b)) } }
    private fun one(v: Any, a: String, b: String): Any = when (v) { is JSONObject -> swap(v, a, b); is JSONArray -> JSONArray((0 until v.length()).map { one(v.get(it), a, b) }); is String -> v.replace("$a/", "$b/"); else -> v }

    // ---- one a day, inside the app ----
    val saved: List<LocalDate> get() = dir.list().orEmpty().mapNotNull { try { LocalDate.parse(it.removeSuffix(".json")) } catch (_: java.time.format.DateTimeParseException) { null } }.sortedDescending()

    fun daily(m: Memory, day: LocalDate = LocalDate.now()) {
        dir.mkdirs(); val f = File(dir, "$day.json"); val part = File(dir, "part"); part.writeText(swap(Store.json(m), home.path, HOME).toString()); part.renameTo(f); saved.drop(7).forEach { File(dir, "$it.json").delete() }
    }

    fun daily(day: LocalDate): Memory = try { whole(parse(File(dir, "$day.json").readText())) } catch (e: Exception) { throw ImportProblem("That backup could not be read.") }

    // ---- one a day, in a folder the reader picked, which stays when the app is removed ----
    fun toFolder(tree: Uri, m: Memory) {
        val r = context.contentResolver; val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); val old = ArrayList<Uri>()
        r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> while (c.moveToNext()) if (Regex("Bookworm daily backup.*\\.zip").matches(c.getString(1) ?: "")) old += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)) }
        val made = DocumentsContract.createDocument(r, folder, "application/zip", "Bookworm daily backup ${LocalDate.now()}.zip") ?: throw IOException("no file")
        try { (r.openOutputStream(made) ?: throw IOException("no file")).use { write(it, m) } } catch (e: IOException) { DocumentsContract.deleteDocument(r, made); throw e }
        old.forEach { try { DocumentsContract.deleteDocument(r, it) } catch (_: Exception) {} }  // only once the new one is complete
    }

    private companion object { const val MEMORY = "bookworm.json"; const val HOME = "bookworm:"; val FOLDERS = listOf("books", "pictures", "fonts") }
}
