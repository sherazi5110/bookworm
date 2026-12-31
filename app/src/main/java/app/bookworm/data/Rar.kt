package app.bookworm.data

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Why a RAR file, or one file in it, cannot be opened. */
class RarProblem(val kind: Kind, message: String) : IOException(message) { enum class Kind { LOCKED, PARTS, LINK, DAMAGED } }

/** A RAR file, old or new. The unpacking is done by dmc_unrar, in src/main/cpp. */
class RarFile(file: File) : Closeable {
    private var handle = Rar.open(file.path.toByteArray()).also { if (it in -999L..0L) throw problem((-it).toInt()) }
    val count: Int get() = Rar.count(handle)
    /** The name of file [i], or null when it is a folder. */
    fun name(i: Int): String? = Rar.name(handle, i)?.let { b -> String(b).takeIf { '\uFFFD' !in it } ?: String(b, Charsets.ISO_8859_1) }?.replace('\\', '/')
    /** What stands in the way of taking file [i] out, or null. */
    fun check(i: Int): RarProblem? = Rar.check(handle, i).takeIf { it != 0 }?.let(::problem)
    fun extract(i: Int, to: OutputStream) { val e = Rar.extract(handle, i, to); if (e != 0) throw problem(e) }
    override fun close() { if (handle != 0L) { Rar.close(handle); handle = 0 } }
    private fun problem(e: Int) = RarProblem(when (Rar.kind(e)) { 1 -> RarProblem.Kind.LOCKED; 2 -> RarProblem.Kind.PARTS; 3 -> RarProblem.Kind.LINK; else -> RarProblem.Kind.DAMAGED }, Rar.reason(e))
}

internal object Rar {
    init { System.loadLibrary("bookworm-rar") }
    @JvmStatic external fun open(path: ByteArray): Long
    @JvmStatic external fun close(h: Long)
    @JvmStatic external fun count(h: Long): Int
    @JvmStatic external fun name(h: Long, i: Int): ByteArray?
    @JvmStatic external fun check(h: Long, i: Int): Int
    @JvmStatic external fun extract(h: Long, i: Int, to: OutputStream): Int
    @JvmStatic external fun kind(e: Int): Int
    @JvmStatic external fun reason(e: Int): String
}
