package app.bookworm.reader

import android.content.Context
import android.os.Build
import app.bookworm.data.Book
import app.bookworm.data.Chapter
import app.bookworm.data.Format
import app.bookworm.data.Importer
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer

/**
 * What it took long to work out about a book of words: its text, taken out of its file, and where its pages begin. Kept in the cache folder,
 * so that a long book opens as fast as a short one. Anything that does not fit is thrown away and worked out again.
 */
internal object Shelved {
    private var last: Pair<String, List<Chapter>>? = null; private val locks = HashMap<String, Any>()
    private fun name(b: Book) = Integer.toHexString(b.id.hashCode()) + Integer.toHexString((b.filePath ?: "").hashCode())
    private fun key(b: Book): String { val f = File(b.filePath ?: ""); return "2|${b.id}|${b.format}|${f.length()}|${f.lastModified()}" }
    private fun dir(c: Context) = File(c.cacheDir, "pages").apply { mkdirs() }
    /** Two that want the same book wait for each other instead of both doing the work. */
    fun lock(b: Book, what: String = ""): Any = synchronized(locks) { locks.getOrPut(b.id + what) { Any() } }

    fun text(c: Context, b: Book): List<Chapter> = synchronized(lock(b)) {
        val key = key(b); synchronized(this) { last?.takeIf { it.first == key }?.second }?.let { return it }
        val f = File(dir(c), name(b) + ".text")
        val had = try { if (!f.isFile) null else DataInputStream(f.inputStream().buffered(1 shl 16)).use { i -> if (i.readUTF() != key) null else List(i.readInt()) { fun s(): String { val x = ByteArray(i.readInt()); i.readFully(x); return String(x, Charsets.UTF_8) }; Chapter(s(), s()) } } } catch (_: Exception) { null }
        val l = had ?: Pages.split(Importer.text(b)).also { l -> if (b.format == Format.EPUB || l.sumOf { it.body.length } > 300_000) write(f) { o -> o.writeUTF(key); o.writeInt(l.size); for (ch in l) for (s in listOf(ch.title, ch.body)) { val x = s.toByteArray(); o.writeInt(x.size); o.write(x) } } }
        synchronized(this) { last = key to l }; l
    }

    // the letters look the same on dark pages, so those need no pages of their own
    private var since = 0L
    private fun version(c: Context): Long { if (since == 0L) since = try { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime.coerceAtLeast(1) } catch (_: Exception) { 1L }; return since }
    private fun key(c: Context, b: Book, s: PageStyle) = "${key(b)}|${s.copy(dark = false)}|${Build.VERSION.SDK_INT}|${Build.FINGERPRINT}|${version(c)}"
    private fun file(c: Context, b: Book, s: PageStyle) = File(dir(c), "${name(b)}-${Integer.toHexString(s.copy(dark = false).hashCode())}.cut")
    /** Four numbers for each page. */
    fun cuts(c: Context, b: Book, s: PageStyle): IntArray? = try { val f = file(c, b, s); if (!f.isFile) null else DataInputStream(f.inputStream().buffered()).use { i -> if (i.readUTF() != key(c, b, s)) null else { val x = ByteArray(i.readInt() * 4); i.readFully(x); f.setLastModified(System.currentTimeMillis()); IntArray(x.size / 4).also { ByteBuffer.wrap(x).asIntBuffer().get(it) } } } } catch (_: Exception) { null }
    fun keep(c: Context, b: Book, s: PageStyle, cuts: IntArray) { write(file(c, b, s)) { o -> o.writeUTF(key(c, b, s)); o.writeInt(cuts.size); o.write(ByteBuffer.allocate(cuts.size * 4).also { it.asIntBuffer().put(cuts) }.array()) }; tidy(c) }
    fun forget(c: Context, b: Book) { synchronized(this) { if (last?.first?.startsWith("2|${b.id}|") == true) last = null }; dir(c).listFiles()?.filter { it.name.startsWith(name(b)) }?.forEach { it.delete() } }

    private fun write(f: File, put: (DataOutputStream) -> Unit) { val t = File(f.path + ".${Thread.currentThread().id}.new"); try { DataOutputStream(t.outputStream().buffered(1 shl 16)).use(put); t.renameTo(f) } catch (_: java.io.IOException) {} finally { t.delete() } }
    /** Sixty files are plenty; the ones not used for longest go. */
    private fun tidy(c: Context) { val l = dir(c).listFiles().orEmpty(); if (l.size > 60) l.sortedBy { it.lastModified() }.take(l.size - 45).forEach { it.delete() } }
}
