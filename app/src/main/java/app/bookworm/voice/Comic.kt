package app.bookworm.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import app.bookworm.data.Book
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A balloon or a caption. [who] is the number of the one who speaks, [NARRATOR] or [UNSEEN]; its box is in parts of the page. */
class Bubble(val text: String, val box: RectF, val who: Int)

/** Captions, signs and noises belong to the narrator. */
const val NARRATOR = -1
/** Someone speaks who is not in the picture. */
const val UNSEEN = -2

/** Someone who speaks in a comic. */
class Role(val id: Int, var name: String = "", var woman: Float = 0f, var n: Int = 0, var sure: Float = 0f, val faces: ArrayList<FloatArray> = ArrayList(), var voice: String? = null) { val isWoman get() = woman > 0f }

/** Everyone who speaks in one comic, and with which voice. Kept with the book's pages. */
class Cast(private val dir: File) {
    val roles = ArrayList<Role>(); private var unseen: String? = null
    init { try { val o = JSONObject(File(dir, "cast.json").readText()); unseen = o.optString("unseen").ifEmpty { null }; val a = o.getJSONArray("roles")
        for (i in 0 until a.length()) a.getJSONObject(i).let { r -> roles += Role(r.getInt("id"), r.optString("name"), r.getDouble("woman").toFloat(), r.getInt("n"), r.optDouble("sure", 1.0).toFloat(), r.getJSONArray("faces").let { f -> (0 until f.length()).mapTo(ArrayList()) { k -> unpack(f.getString(k)) } }, r.optString("voice").ifEmpty { null }) } } catch (_: Exception) { roles.clear() } }

    @Synchronized fun save() = try { dir.mkdirs(); File(dir, "cast.json").writeText(JSONObject().put("unseen", unseen.orEmpty()).put("roles", JSONArray(roles.map { r -> JSONObject().put("id", r.id).put("name", r.name).put("woman", r.woman.toDouble()).put("n", r.n).put("sure", r.sure.toDouble()).put("voice", r.voice.orEmpty()).put("faces", JSONArray(r.faces.map(::pack))) })).toString()) } catch (_: java.io.IOException) {}
    fun face(id: Int) = File(dir, "face-$id.jpg")

    /** Who has this face: someone met before, or someone new. The [taken] stand in the same picture, so it is none of them. */
    @Synchronized fun meet(face: FloatArray, woman: Float, taken: Set<Int>, clear: Float = 1f): Role {
        val sex = woman.coerceIn(-.06f, .06f); val best = roles.filter { it.id !in taken && it.faces.isNotEmpty() }.map { r -> r to r.faces.map { dot(it, face) }.sortedDescending().take(3).average().toFloat() - 1.5f * abs(sex - r.woman.coerceIn(-.06f, .06f)) }.maxByOrNull { it.second }
        val r = if (best == null || best.second < ALIKE && roles.size < MOST) Role((roles.maxOfOrNull { it.id } ?: -1) + 1).also { roles += it } else best.first
        r.woman = (r.woman * r.sure + woman * clear) / (r.sure + clear); r.sure += clear; r.n++; // a large face says more than a small one
        r.faces += face; if (r.faces.size > 10) r.faces.removeAt(1); return r
    }
    /** Someone the AI has given a name. */
    @Synchronized fun named(name: String, woman: Boolean?): Role = roles.firstOrNull { it.name.equals(name, true) } ?: Role((roles.maxOfOrNull { it.id } ?: -1) + 1, name, if (woman == true) .05f else -.05f, 1, 1f).also { roles += it }

    @Synchronized fun chosen(who: Int): String? = if (who == UNSEEN) unseen else roles.firstOrNull { it.id == who }?.voice
    @Synchronized fun choose(who: Int, voice: String?) { if (who == UNSEEN) unseen = voice else roles.firstOrNull { it.id == who }?.voice = voice; save() }

    /** The voice of [who], and how much higher than it was recorded, when [narrator] tells the rest. All come from one pack: another would have to be loaded for every balloon. */
    @Synchronized fun voice(who: Int, narrator: Voice, there: List<Voice>): Pair<Voice, Float> {
        if (who == NARRATOR) return narrator to 1f; val pool = there.filter { it.pack == narrator.pack && it.id != narrator.id }; there.firstOrNull { it.id == chosen(who) && it.pack == narrator.pack }?.let { return it to 1f }
        val role = roles.firstOrNull { it.id == who }; val woman = role?.isWoman == true; val own = pool.filter { it.woman == woman }
        val at = if (role == null) 0 else roles.filter { it.isWoman == woman }.indexOf(role); val free = if (role == null) own.asReversed() else own
        if (free.isNotEmpty()) return free[at % free.size] to TINTS[at / free.size % TINTS.size]
        // only the narrator, or only voices of the other kind: the same voice, but higher or deeper
        val v = pool.firstOrNull() ?: narrator; val k = if (woman == v.woman) TINTS[(at + 1) % TINTS.size] else if (woman) 1.22f else .82f; return v to k * (1 + .05f * (at % 3))
    }

    companion object {
        private const val ALIKE = .76f; private const val MOST = 6; private val TINTS = floatArrayOf(1f, .92f, 1.09f)
        fun of(context: Context, book: Book) = Cast(home(context, book))
        fun home(context: Context, book: Book) = File(context.filesDir, "print/${book.id.hashCode().toUInt().toString(16)}")
        private fun dot(a: FloatArray, b: FloatArray): Float { var s = 0f; for (i in a.indices) s += a[i] * b[i]; return s }
        private fun pack(f: FloatArray) = android.util.Base64.encodeToString(ByteArray(f.size) { (f[it] * 400).roundToInt().coerceIn(-127, 127).toByte() }, android.util.Base64.NO_WRAP)
        private fun unpack(s: String): FloatArray { val b = android.util.Base64.decode(s, android.util.Base64.NO_WRAP); var n = 0f; for (x in b) n += x * x.toFloat(); val k = 1 / sqrt(n.coerceAtLeast(1f)); return FloatArray(b.size) { b[it] * k } }

        /** The same words, higher or deeper: [by] above 1 is higher. The voice has to have spoken slower by as much. */
        fun tint(s: Sound, by: Float): Sound { if (abs(by - 1) < .005f || s.data.isEmpty()) return s; val n = (s.data.size / by).toInt().coerceAtLeast(1); return Sound(ShortArray(n) { i -> val x = i * by; val a = x.toInt().coerceAtMost(s.data.size - 1); val b = (a + 1).coerceAtMost(s.data.size - 1); (s.data[a] + (s.data[b] - s.data[a]) * (x - a)).roundToInt().toShort() }, s.rate) }
    }
}

/** Looks at comic pages: where the balloons are, what is in them, and whose heads are near. */
class ComicEye(private val file: (String) -> File) : Closeable {
    private val env = OrtEnvironment.getEnvironment(); private val open = HashMap<String, OrtSession>()
    private fun net(n: String) = open.getOrPut(n) { OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); env.createSession(file(n).path, o) } }
    private val letters by lazy { file("letters.txt").readText().split('\n') }
    private val woman by lazy { val b = ByteBuffer.wrap(file("woman.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); FloatArray(b.remaining()).also { b.get(it) } }
    override fun close() { open.values.forEach { it.close() }; open.clear() }

    /** Boxes are in the page's own pixels. */
    class Spot(val kind: Int, val box: RectF, val sure: Float)

    private fun tensor(b: Bitmap, mean: FloatArray, std: FloatArray): OnnxTensor {
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); val f = FloatBuffer.allocate(3 * w * h)
        for (c in 0..2) { val s = 16 - 8 * c; for (p in px) f.put(((p shr s and 255) / 255f - mean[c]) / std[c]) }; f.rewind(); return OnnxTensor.createTensor(env, f, longArrayOf(1, 3, h.toLong(), w.toLong()))
    }

    /** Balloons (0), the words in them (1), and words that stand free: captions, signs, noises (2). */
    fun find(page: Bitmap): List<Spot> {
        val s = Panels.shrink(page, 640, 640); val l = ArrayList<Spot>()
        tensor(s, NONE, ONE).use { x -> OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(page.width.toLong(), page.height.toLong())), longArrayOf(1, 2)).use { z -> net("finder.onnx").run(mapOf("images" to x, "orig_target_sizes" to z)).use { r ->
            fun out(n: String) = r.get(n).get() as OnnxTensor
            val sure = out("scores").floatBuffer; val box = out("boxes").floatBuffer; val kind = out("labels").longBuffer
            for (i in 0 until sure.remaining()) if (sure.get(i) > .35f) { val b = RectF(box.get(i * 4).coerceIn(0f, page.width.toFloat()), box.get(i * 4 + 1).coerceIn(0f, page.height.toFloat()), box.get(i * 4 + 2).coerceIn(0f, page.width.toFloat()), box.get(i * 4 + 3).coerceIn(0f, page.height.toFloat())); if (b.width() > 5 && b.height() > 5) l += Spot(kind.get(i).toInt(), b, sure.get(i)) } } } }
        if (s !== page) s.recycle(); return once(l)
    }
    /** Nothing twice: of two boxes for the same words the surer one counts. */
    private fun once(l: List<Spot>): List<Spot> { val out = ArrayList<Spot>()
        for (s in l.sortedByDescending { it.sure }) { val i = out.indexOfFirst { (it.kind == s.kind || it.kind > 0 && s.kind > 0) && cover(it.box, s.box) > .6f * min(area(it.box), area(s.box)) }
            // what looks like both, words in a balloon and words outside one, stands in the box of a caption
            if (i < 0) out += s else if (s.kind == 2 && out[i].kind == 1 && cover(out[i].box, s.box) > .8f * max(area(out[i].box), area(s.box))) out[i] = Spot(2, out[i].box, out[i].sure) }
        return out }

    fun heads(page: Bitmap): List<RectF> {
        val k = 640f / max(page.width, page.height); val w = (page.width * k).roundToInt().coerceIn(1, 640); val h = (page.height * k).roundToInt().coerceIn(1, 640); val s = Panels.shrink(page, w, h); val b = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888); b.eraseColor(Color.rgb(114, 114, 114)); android.graphics.Canvas(b).drawBitmap(s, 0f, 0f, null); if (s !== page) s.recycle()
        val l = ArrayList<Spot>(); val m = net("heads.onnx")
        tensor(b, NONE, ONE).use { x -> m.run(mapOf(m.inputNames.first() to x)).use { r -> val t = r.get(0) as OnnxTensor; val f = t.floatBuffer; val n = t.info.shape[2].toInt()
            for (i in 0 until n) { val p = f.get(4 * n + i); if (p > .28f) { val cx = f.get(i); val cy = f.get(n + i); val bw = f.get(2 * n + i); val bh = f.get(3 * n + i); l += Spot(0, RectF((cx - bw / 2) / k, (cy - bh / 2) / k, (cx + bw / 2) / k, (cy + bh / 2) / k), p) } } } }
        b.recycle(); return once(l).map { it.box }.filter { it.width() > page.width * .02f }
    }

    /** What sets a face apart from others, and how much of a woman it looks (above 0) or of a man. */
    fun face(page: Bitmap, head: RectF): Pair<FloatArray, Float> {
        val c = square(page, head, 1.24f); val s = Panels.shrink(c, 224, 224); val m = net("faces.onnx"); val v = tensor(s, MEAN2, STD2).use { x -> m.run(mapOf(m.inputNames.first() to x)).use { r -> val f = (r.get(0) as OnnxTensor).floatBuffer; FloatArray(f.remaining()).also { f.get(it) } } }
        if (s !== c) s.recycle(); c.recycle(); var n = 0f; for (x in v) n += x * x; val k = 1 / sqrt(n.coerceAtLeast(1e-9f)); for (i in v.indices) v[i] *= k; var w = 0f; for (i in v.indices) w += v[i] * woman[i]; return v to w - .009f
    }
    fun square(page: Bitmap, r: RectF, by: Float): Bitmap { val s = (max(r.width(), r.height()) * by).roundToInt().coerceAtLeast(8); val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); b.eraseColor(Color.BLACK); android.graphics.Canvas(b).drawBitmap(page, s / 2f - r.centerX(), s / 2f - r.centerY(), null); return b }

    /** A balloon's words as they stand there, and the language they look like. */
    fun read(page: Bitmap, r: RectF, common: Set<String>, deep: Int = 0): Pair<String, String> {
        val x0 = (r.left - 4).toInt().coerceAtLeast(0); val y0 = (r.top - 4).toInt().coerceAtLeast(0); val x1 = (r.right + 4).toInt().coerceAtMost(page.width); val y1 = (r.bottom + 4).toInt().coerceAtMost(page.height); if (x1 - x0 < 6 || y1 - y0 < 6) return "" to ""
        val crop = Bitmap.createBitmap(page, x0, y0, x1 - x0, y1 - y0); val n = 252; val k = n / max(crop.width, crop.height).toFloat(); val w = (crop.width * k).roundToInt().coerceIn(1, n); val h = (crop.height * k).roundToInt().coerceIn(1, n); val s = Panels.shrink(crop, w, h); val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); b.eraseColor(crop.getPixel(0, 0) or (255 shl 24)); android.graphics.Canvas(b).drawBitmap(s, (n - w) / 2f, (n - h) / 2f, null)
        val out = ArrayList<Pair<String, Float>>()
        tensor(b, MEAN, STD).use { x -> net("eye.onnx").run(mapOf("x" to x)).use { e -> val cross = e.get(0) as OnnxTensor; val pen = net("pen.onnx"); var last: OrtSession.Result? = null; var none: OnnxTensor? = OnnxTensor.createTensor(env, FloatBuffer.allocate(0), longArrayOf(4, 2, 6, 0, 64)); var t = 1L
            try { for (i in 0 until 200) {
                val past = last?.get(1) as? OnnxTensor ?: none!!
                val r2 = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(t)), longArrayOf(1, 1)).use { a -> OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(i.toLong())), longArrayOf(1, 1)).use { q -> pen.run(mapOf("t" to a, "pos" to q, "past" to past, "cross" to cross)) } }
                last?.close(); none?.close(); none = null; last = r2; val o = (r2.get(0) as OnnxTensor).floatBuffer; var top = 0; for (j in 1 until o.remaining()) if (o.get(j) > o.get(top)) top = j; if (top == 0) break
                var sum = 0.0; val m = o.get(top); for (j in 0 until o.remaining()) sum += exp((o.get(j) - m).toDouble()); out += letters[top] to (1 / sum).toFloat(); t = top.toLong()
            } } finally { last?.close(); none?.close() } } }
        b.recycle(); if (s !== crop) s.recycle(); val lang = out.firstOrNull()?.first?.trim('<', '>').orEmpty(); val said = out.drop(1)
        // a long speech is read better in two halves
        if (said.size > 110 && deep < 2 && lang !in setOf("ja", "zh", "ko")) { val cut = gap(crop); if (crop !== page) crop.recycle(); if (cut > 0) { val a = read(page, RectF(r.left, r.top, r.right, y0 + cut - 0f), common, deep + 1); val z = read(page, RectF(r.left, y0 + cut + 0f, r.right, r.bottom), common, deep + 1); return (a.first + " " + z.first).trim() to lang } } else if (crop !== page) crop.recycle()
        return Script2.clean(said, if (lang == "en") common else emptySet()) to lang
    }
    /** The emptiest row near the middle: the space between two lines. */
    private fun gap(b: Bitmap): Int { val row = IntArray(b.width); var best = 0; var least = Int.MAX_VALUE
        for (y in b.height * 35 / 100..b.height * 65 / 100) { b.getPixels(row, 0, b.width, 0, y, b.width, 1); var ink = 0; for (x in 1 until row.size) ink += abs((row[x] shr 8 and 255) - (row[x - 1] shr 8 and 255)); if (ink < least) { least = ink; best = y } }; return best }

    companion object {
        val READS = setOf("en", "es", "ja", "ko", "zh")
        private val NONE = floatArrayOf(0f, 0f, 0f); private val ONE = floatArrayOf(1f, 1f, 1f); private val MEAN = floatArrayOf(.485f, .456f, .406f); private val STD = floatArrayOf(.229f, .224f, .225f); private val MEAN2 = floatArrayOf(.48145466f, .4578275f, .40821073f); private val STD2 = floatArrayOf(.26862954f, .26130258f, .27577711f)
        fun area(r: RectF) = r.width() * r.height()
        fun cover(a: RectF, b: RectF) = max(0f, min(a.right, b.right) - max(a.left, b.left)) * max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))

        /** A caption stands in a box with four straight corners; a balloon is round, or its tail reaches beyond it. */
        fun boxed(page: Bitmap, r: RectF): Boolean {
            fun at(u: Float, v: Float) = page.getPixel((r.left + r.width() * u).toInt().coerceIn(0, page.width - 1), (r.top + r.height() * v).toInt().coerceIn(0, page.height - 1))
            val all = ArrayList<Int>(); for (i in 1..9) for (j in 1..9) all += at(i / 10f, j / 10f)
            val ink = IntArray(3) { c -> all.map { it shr (16 - 8 * c) and 255 }.sorted()[all.size * 6 / 10] }
            fun like(p: Int) = (0..2).all { abs((p shr (16 - 8 * it) and 255) - ink[it]) < 40 }
            return listOf(.045f to .06f, .955f to .06f, .045f to .94f, .955f to .94f).all { (u, v) -> like(at(u, v)) || like(at(u * .96f + .02f, v * .96f + .02f)) }
        }

        /** Which head says which balloon, of those in one panel; -1 for none. Two balloons side by side are mostly two people. */
        fun speakers(balloons: List<RectF>, heads: List<RectF>, panel: RectF): List<Int> {
            if (heads.isEmpty()) return balloons.map { -1 }; val again = panel.width() * .22f
            fun far(b: RectF, h: RectF): Float { val dx = max(0f, max(b.left - h.right, h.left - b.right)); val dy = max(0f, max(b.top - h.bottom, h.top - b.bottom)); return hypot(dx, dy) + .3f * abs(b.centerX() - h.centerX()) + if (b.centerY() > h.bottom) panel.height() * .12f else 0f }
            val d = balloons.map { b -> heads.map { far(b, it) } }; if (balloons.size > 6 || heads.size > 6) return d.map { l -> l.indices.minByOrNull { l[it] }!! }
            var best: List<Int> = emptyList(); var least = Float.MAX_VALUE; val now = IntArray(balloons.size)
            fun go(i: Int, sum: Float) { if (sum >= least) return; if (i == now.size) { least = sum; best = now.toList(); return }; for (h in heads.indices) { val met = (0 until i).any { now[it] == h }; now[i] = h; go(i + 1, sum + d[i][h] + if (met) again else 0f) } }
            go(0, 0f); return best
        }
    }
}

/** Puts right what was read in a balloon. */
object Script2 {
    /** Letters with how sure the eye was of each. */
    fun clean(raw: List<Pair<String, Float>>, common: Set<String> = emptySet()): String {
        val b = StringBuilder(); val l = if (common.isEmpty()) raw else spell(raw, common); l.forEachIndexed { i, (c, p) -> val mark = c.length == 1 && !c[0].isLetterOrDigit() && !c[0].isWhitespace(); val stray = mark && (p < .6f && c[0] !in "'’" || c[0] in "/\\|_^~<>=[]{}" || c[0] == '(' && i >= l.size - 2); if (!stray) b.append(c) }
        return tidy(b.toString())
    }
    /** Letters that look alike when written by hand. */
    private val ALIKE = listOf("SG", "EB", "FP", "OQ", "OC", "OD", "OU", "VY", "IL", "HN", "KX", "RK", "RP", "UV", "TI", "TY", "EF", "GC", "B8", "O0", "G6", "S5", "I1", "Z2", "DB", "MN", "AH", "TF", "LT", "WV").flatMap { listOf(it[0] to it[1], it[1] to it[0]) }.groupBy({ it.first }, { it.second })
    /** An unknown word in which one unsure letter could be another that makes it a common word becomes that word. Names stay as they are. */
    private fun spell(l: List<Pair<String, Float>>, common: Set<String>): List<Pair<String, Float>> {
        val out = l.toMutableList(); var i = 0
        while (i < l.size) { if (!l[i].first[0].isLetterOrDigit()) { i++; continue }; var e = i; while (e < l.size && (l[e].first[0].isLetterOrDigit() || l[e].first[0] in "'’")) e++
            val w = l.subList(i, e).joinToString("") { it.first }; val low = w.lowercase(); val mixed = w.any { it.isDigit() } && w.any { it.isLetter() }
            if ((w.length > 2 || mixed) && w.any { it.isLetter() } && low !in common && low.replace('’', '\'').substringBefore('\'') !in common) {
                val fit = ArrayList<Pair<Int, Char>>(); for (k in w.indices) if (l[i + k].second < .9f || w[k].isDigit()) for (c in ALIKE[w[k].uppercaseChar()].orEmpty()) if (c.isLetter() && low.replaceRange(k, k + 1, c.lowercase()) in common) fit += k to c
                if (fit.size == 1 || fit.size > 1 && fit.map { it.first }.toSet().size == 1) fit[0].let { (k, c) -> out[i + k] = (if (w[k].isLowerCase()) c.lowercase() else c.toString()) to 1f } }
            i = e }
        return out
    }
    /** Words after which a sentence may well end in "I" or "A". */
    private val BEFORE = "am|and|do|can|was|did|than|but|have|will|should|could|would|may|must|or|plan|type|grade|vitamin|if|so|had|shall|might|dare|as|what|nor|is|it's|here|there|where|neither|only|like|how"
    /** An exclamation mark written with a slant is taken for a letter. */
    private fun shout(t: String) = t.replace(Regex("(?i)(?<!\\b(?:$BEFORE))(?<![.!?…]),? (?:[IYAL]|[/'’])[.!—\\- ]*$"), "!").replace(Regex("(?i)([.!?])[\"”]? I (?=(?:he|she|it|this|they|we|you|the|there|that|i|let|what|now|come|get)\\b)"), "! ")
    private val KEEP = setOf("TV", "USA", "US", "FBI", "CIA", "TNT", "UFO", "NYPD", "OK", "DNA", "ID").minus("US")
    fun tidy(raw: String): String {
        var t = raw.replace(Regex("\\s+"), " ").replace(Regex(" ([,.!?;:…])"), "$1").replace(Regex("\\s*--+\\s*"), " — ").replace(Regex("\\.{4,}"), "...").trim().trimStart(',', '.', ';', ':', '-', ' ').trim()
        if (t.any { it in 'A'..'Z' }) t = shout(t).replace(Regex("[.,]!$"), "!")
        if (Regex("[!?.…\"”'’)] [A-Za-z]$").containsMatchIn(t)) t = t.dropLast(2)
        val up = t.count { it.isUpperCase() }; val low = t.count { it.isLowerCase() }; if (up < 4 && !(up >= 2 && low == 0) || up < low * 2) return t
        // hand lettering is all capitals, which a voice would spell out or shout
        val out = StringBuilder(); var start = true
        for (m in Regex("[\\p{L}\\p{M}'’]+|[^\\p{L}\\p{M}'’]+").findAll(t)) { val w = m.value; if (!w[0].isLetter() && w[0] !in "'’") { out.append(w); if (w.any { it in ".!?…" } && !w.trim().startsWith("...") || '"' in w && out.length < 3) start = true; continue }
            val s = w.lowercase(); out.append(if (w in KEEP) w else if (start || s == "i" || s.startsWith("i'") || s.startsWith("i’")) s.replaceFirstChar { it.uppercase() } else s); start = false }
        return out.toString()
    }
}

/** A comic to be read aloud: balloon after balloon, each with the voice of the one who says it. */
class ComicTale(private val context: Context, book: Book, private val file: (String) -> File?) : Tale(book) {
    /** What looks at comic pages has not been downloaded. */
    class NoEye(val lang: String) : Exception()
    private val print = Print(context, book); private val dir = Cast.home(context, book); private val kept = object : LinkedHashMap<Int, List<Bubble>>(16, .75f, true) { override fun removeEldestEntry(e: Map.Entry<Int, List<Bubble>>) = size > 16 }; private var eye: ComicEye? = null
    override val cast = Cast(dir)
    override val parts get() = print.count
    override fun find(position: Int) = position.coerceIn(0, (parts - 1).coerceAtLeast(0)) to 0
    override fun place(part: Int, at: Int) = part
    override fun done(part: Int, at: Int) = part.toFloat() / parts.coerceAtLeast(1)
    override fun text(part: Int) = Telling(join(bubbles(part)))
    override fun role(part: Int, at: Int) = spot(bubbles(part), at)?.who ?: NARRATOR
    override fun boxes(part: Int, from: Int, to: Int): List<Pair<Int, RectF>> { var x = 0; val out = ArrayList<Pair<Int, RectF>>(); for (b in bubbles(part)) { if (x < to && x + b.text.length > from) out += part to b.box; x += b.text.length + 1 }; return out }
    private var heard: String? = null
    /** A few pages from the middle, so that the language need not be asked for. */
    override fun sample(): String = heard ?: run { val s = StringBuilder(); if (known()) for (p in listOf(parts / 2, parts / 3, parts / 4, 1, 0).distinct().filter { it in 0 until parts }) { if (s.count { it.isLetter() } > 160) break; s.append(join(bubbles(p, null))).append('\n') }; s.toString() }.also { heard = it }
    override val pictures by lazy { sample().count { it.isLetter() } < 40 }
    private fun known() = FILES.all { file(it) != null }

    private fun bubbles(page: Int) = bubbles(page, lang)
    /** Slow the first time a page is asked for. Without a [lang] the eye reads what it can. */
    @Synchronized private fun bubbles(page: Int, lang: String?): List<Bubble> {
        kept[page]?.let { return it }; if (page !in 0 until parts) return emptyList(); val eyes = lang == null || lang in ComicEye.READS; val ai = Ai.now?.takeIf { lang != null && android.os.SystemClock.elapsedRealtime() >= Ai.rest }
        val old = load(dir, page); if (old != null && (old.second == AI || old.second == (if (eyes) EYE else lang) && ai == null)) return ordered(old.first, page).also { kept[page] = it }
        if (!known()) throw NoEye(lang ?: "en"); val e = eye ?: ComicEye { file(it)!! }.also { eye = it }; val b = print.picture(page, 2400) ?: return emptyList()
        try {
            val w = b.width.toFloat(); val h = b.height.toFloat()
            fun part(r: RectF) = RectF(r.left / w, r.top / h, r.right / w, r.bottom / h)
            fun full(r: RectF) = RectF(r.left * w, r.top * h, r.right * w, r.bottom * h)
            val panels = Panels.order(Panels.find(b), book.rtl) { it }.map(::full); val spots = e.find(b); val round = spots.filter { it.kind == 0 }
            class Bit(val text: String, val box: RectF, val caption: Boolean, val panel: Int)
            val words = if (eyes) null else print.words(page, lang)
            val bits = spots.filter { it.kind > 0 }.mapNotNull { s -> val home = round.filter { ComicEye.cover(it.box, s.box) > .7f * ComicEye.area(s.box) }.minByOrNull { ComicEye.area(it.box) }?.takeIf { r -> spots.count { it.kind > 0 && ComicEye.cover(it.box, r.box) > .7f * ComicEye.area(it.box) } == 1 }; val box = home?.box ?: s.box
                val t = if (words == null) e.read(b, s.box, common(context)).first else Script2.tidy(words.raw.filter { q -> part(s.box).contains(q.box.centerX(), q.box.centerY()) }.joinToString(" ") { it.text })
                if (t.count { it.isLetterOrDigit() } < 2 && t.none { it.isLetter() && it.code > 0x2E80 }) null else Bit(t, box, s.kind == 2 || home != null && ComicEye.boxed(b, home.box), panels.indices.maxByOrNull { ComicEye.cover(panels[it], box) * 1e3f - hypot(panels[it].centerX() - box.centerX(), panels[it].centerY() - box.centerY()) } ?: 0) }
            // who is near enough to have said it
            val heads = if (bits.all { it.caption }) emptyList() else e.heads(b); val who = HashMap<Bit, Int>()
            panels.forEachIndexed { i, p -> val here = Panels.order(bits.filter { it.panel == i && !it.caption }, book.rtl, .3f) { it.box }; val near = heads.filter { ComicEye.cover(it, p) > .5f * ComicEye.area(it) }; val met = HashMap<Int, Int>()
                ComicEye.speakers(here.map { it.box }, near, p).forEachIndexed { k, n -> who[here[k]] = if (n < 0) UNSEEN else met.getOrPut(n) { val (f, sex) = e.face(b, near[n]); cast.meet(f, sex, met.values.toSet(), (near[n].width() / w * 10).let { it * it }.coerceIn(.02f, 1.5f)).also { r -> if (!cast.face(r.id).isFile) picture(e, b, near[n], r.id) }.id } } }
            // nobody to be seen: whoever spoke last goes on speaking
            fun last(l: List<Bit>): Int { for (x in l.asReversed()) who[x]?.takeIf { it >= 0 }?.let { return it }; return UNSEEN }
            val spoken = panels.indices.flatMap { i -> Panels.order(bits.filter { it.panel == i && !it.caption }, book.rtl, .3f) { it.box } }; for ((i, x) in spoken.withIndex()) if ((who[x] ?: UNSEEN) == UNSEEN) who[x] = last(spoken.subList(0, i)).let { if (it != UNSEEN) it else last(spoken.subList(i, spoken.size).asReversed()) }
            var l = bits.map { Bubble(it.text, part(it.box), if (it.caption) NARRATOR else who[it] ?: UNSEEN) }; var by = if (eyes) EYE else lang!!
            l = ordered(l, page, panels.map(::part)); if (ai != null && l.isNotEmpty()) asked(ai, b, l, lang!!)?.let { l = it; by = AI }
            cast.save(); save(page, l, by, panels.map(::part)); if (lang != null) kept[page] = l; return l
        } finally { b.recycle() }
    }
    private fun picture(e: ComicEye, b: Bitmap, head: RectF, id: Int) { val c = e.square(b, head, 1.3f); val s = Panels.shrink(c, 160, 160); try { dir.mkdirs(); cast.face(id).outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 86, it) } } catch (_: java.io.IOException) {}; if (s !== c) s.recycle(); c.recycle() }

    /** The panels were stored with the page; the side the book is read from may have changed since. */
    private fun ordered(l: List<Bubble>, page: Int, panels: List<RectF>? = null): List<Bubble> {
        if (panels == null && by(page) == AI && !turned(page)) return l
        return row(l, panels ?: panels(dir, page), book.rtl)
    }
    private fun by(page: Int) = load(dir, page)?.second
    private fun turned(page: Int) = turned(dir, page, book.rtl)

    // ---- with the reader's own key, an AI says who is who ----
    private fun asked(ai: Ai, page: Bitmap, l: List<Bubble>, lang: String): List<Bubble>? = try {
        val s = min(1f, 1600f / max(page.width, page.height)); val small = Panels.shrink(page, (page.width * s).roundToInt(), (page.height * s).roundToInt()); val o = java.io.ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, 85, o); if (small !== page) small.recycle()
        answer(ai.see(o.toByteArray(), ask(l, lang, book.rtl, cast.roles.map { it.name }.filter { it.isNotEmpty() })), l, cast).also { if (it != null) Ai.told?.invoke(null) }
    } catch (e: AiTrouble) { if (e.later) Ai.rest = android.os.SystemClock.elapsedRealtime() + 5 * 60_000; Ai.told?.invoke(e); null } catch (_: java.io.IOException) { null }

    private fun save(page: Int, l: List<Bubble>, by: String, panels: List<RectF>) = try { dir.mkdirs(); at(dir, page).writeText(JSONObject().put("by", by).put("rtl", book.rtl).put("panels", JSONArray(panels.map(::put))).put("bubbles", JSONArray(l.map { JSONObject().put("text", it.text).put("box", put(it.box)).put("who", it.who) })).toString()) } catch (_: java.io.IOException) {}
    @Synchronized override fun close() { print.close(); eye?.close(); eye = null }

    companion object {
        val FILES = listOf("finder.onnx", "eye.onnx", "pen.onnx", "letters.txt", "heads.onnx", "faces.onnx", "woman.bin"); private const val AI = "ai"; private const val EYE = "eye"
        private fun at(dir: File, page: Int) = File(dir, "comic-$page.json")
        private fun put(r: RectF) = JSONArray(listOf(r.left.toDouble(), r.top.toDouble(), r.right.toDouble(), r.bottom.toDouble()))
        private fun box(a: JSONArray) = RectF(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat())
        private fun load(dir: File, page: Int): Pair<List<Bubble>, String>? { val f = at(dir, page); if (!f.isFile) return null; return try { val o = JSONObject(f.readText()); val a = o.getJSONArray("bubbles"); (0 until a.length()).map { a.getJSONObject(it).let { b -> Bubble(b.getString("text"), box(b.getJSONArray("box")), b.getInt("who")) } } to o.getString("by") } catch (_: Exception) { null } }
        private fun panels(dir: File, page: Int): List<RectF>? = try { JSONObject(at(dir, page).readText()).getJSONArray("panels").let { a -> (0 until a.length()).map { box(a.getJSONArray(it)) } } } catch (_: Exception) { null }
        @Volatile private var words: Set<String>? = null
        /** The common words of English, against which unsure letters are held. */
        private fun common(c: Context): Set<String> = words ?: java.util.zip.GZIPInputStream(c.assets.open("voice/english.bin")).bufferedReader().useLines { it.toHashSet() }.also { words = it }
        fun join(l: List<Bubble>) = l.joinToString("\n") { it.text }
        private fun spot(l: List<Bubble>, at: Int): Bubble? { var x = 0; for (b in l) { if (at < x + b.text.length + 1) return b; x += b.text.length + 1 }; return l.lastOrNull() }
        /** The balloons of a page that has been read before, in the order they were read in. */
        fun known(context: Context, book: Book, page: Int): List<Bubble>? { val dir = Cast.home(context, book); val (l, by) = load(dir, page) ?: return null; return if (by == AI && !turned(dir, page, book.rtl)) l else row(l, panels(dir, page), book.rtl) }
        /** Whether a page was read when the book still opened from its other side. */
        private fun turned(dir: File, page: Int, rtl: Boolean) = try { JSONObject(at(dir, page).readText()).optBoolean("rtl") != rtl } catch (_: Exception) { false }
        private fun row(l: List<Bubble>, panels: List<RectF>?, rtl: Boolean): List<Bubble> {
            val p = Panels.order(panels ?: listOf(RectF(0f, 0f, 1f, 1f)), rtl) { it }; val at = l.groupBy { b -> p.indices.maxByOrNull { ComicEye.cover(p[it], b.box) * 1e3f - hypot(p[it].centerX() - b.box.centerX(), p[it].centerY() - b.box.centerY()) } ?: 0 }
            return p.indices.flatMap { i -> Panels.order(at[i].orEmpty(), rtl, .3f) { it.box } }
        }

        fun ask(l: List<Bubble>, lang: String, rtl: Boolean, met: List<String>) = "This is a page of a comic in ${java.util.Locale.forLanguageTag(lang).getDisplayLanguage(java.util.Locale.ENGLISH)}" + (if (rtl) ", read from right to left" else "") + ". It is going to be read aloud with a voice for each character. These balloons and captions were found on it, with their places in percent of the page from the left and the top:\n" +
            l.withIndex().joinToString("\n") { (i, b) -> "${i + 1}: left ${(b.box.left * 100).roundToInt()}, top ${(b.box.top * 100).roundToInt()}, right ${(b.box.right * 100).roundToInt()}, bottom ${(b.box.bottom * 100).roundToInt()}, perhaps: ${b.text.replace('\n', ' ')}" } +
            (if (met.isEmpty()) "" else "\nCharacters named on earlier pages: ${met.joinToString(", ")}. Use the same names for them.") +
            "\nAnswer only with a JSON array in reading order, with one object for each number: {\"n\": number, \"text\": the exact words printed there, \"kind\": \"speech\", \"thought\", \"caption\" or \"sound\", \"who\": the name of the speaker or a short description if the name is not known, \"sex\": \"f\", \"m\" or \"?\"}. For captions and sounds leave \"who\" empty."

        /** What the AI said, put in the places of the balloons; null if it makes no sense. */
        fun answer(said: String, l: List<Bubble>, cast: Cast): List<Bubble>? {
            val a = try { JSONArray(said.substring(said.indexOf('['), said.lastIndexOf(']') + 1)) } catch (_: Exception) { return null }; val out = LinkedHashMap<Int, Bubble>()
            for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; val n = o.optInt("n") - 1; val b = l.getOrNull(n) ?: continue; val t = Script2.tidy(o.optString("text")).take(600).ifBlank { b.text }; val who = o.optString("who").trim().take(40)
                out.putIfAbsent(n, Bubble(t, b.box, if (o.optString("kind") in listOf("caption", "sound")) NARRATOR else if (who.isEmpty() || who == "?" || who.equals("unknown", true)) UNSEEN else cast.named(who, when (o.optString("sex")) { "f" -> true; "m" -> false; else -> null }).id)) }
            // what it left out stays as the device read it
            if (out.size * 2 < l.size) return null; l.indices.filter { it !in out }.forEach { out[it] = l[it] }; return if (out.size == l.size && a.length() >= l.size) out.values.toList() else out.toSortedMap().values.toList()
        }
    }
}
