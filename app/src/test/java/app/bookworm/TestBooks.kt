package app.bookworm

import android.content.Context
import android.graphics.*
import androidx.core.graphics.PathParser
import app.bookworm.data.*
import org.json.JSONArray
import java.io.File

/** Eighty-nine books for the tests to stand on the shelves, as if a reader had added them: a text file and a cover picture each. */
fun testBooks(context: Context, bare: Boolean = false): List<Book> {
    val dir = File(context.filesDir, "books").apply { mkdirs() }; val a = JSONArray(object {}.javaClass.getResourceAsStream("/books.json")!!.reader().readText()); val fonts = app.bookworm.ui.Fonts(context)
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i); val id = o.getString("id"); val text = File(dir, "$id.txt"); val p = o.getJSONArray("p"); if (!text.exists()) text.writeText(o.getString("ch") + "\n\n" + (0 until p.length()).joinToString("\n\n") { p.getString(it) })
        val pic = File(dir, "$id.jpg"); val w = 400; val h = w * o.getInt("hmm") / o.getInt("wmm")
        // every seventh came without a picture
        if (i % 7 != 3 && !bare && !pic.exists()) { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.parseColor(o.getString("bg"))); val s = o.getJSONArray("art"); c.save(); val k = maxOf(w / 100f, h / 150f); c.scale(k, k); for (j in 0 until s.length()) s.getJSONArray(j).let { c.drawPath(PathParser.createPathFromPathData(it.getString(0)), Paint(1).apply { color = Color.parseColor(it.getString(1)) }) }; c.restore()
            val t = Paint(1).apply { color = Color.parseColor(o.getString("ink")); textAlign = Paint.Align.CENTER; typeface = fonts.face(o.getString("font")); textSize = w * o.getDouble("fs").toFloat() / 100 }; o.getString("ct").split('\n').forEachIndexed { n, l -> c.drawText(l, w / 2f, w * .08f + t.textSize * (n + .9f), t) }; pic.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
        Book(id, o.getString("t"), o.getString("a"), o.getString("g").let { if (it == "Ideas") "Mine" else it }, Color.parseColor(o.getString("c")), Format.TXT, o.getInt("n"), o.getInt("wmm"), o.getInt("hmm"), coverPath = pic.path.takeIf { pic.exists() }, filePath = text.path, rtl = o.optBoolean("rtl"))
    }
}
