package app.bookworm.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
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

/** What follows a name in Japanese, with its hyphen. */
private val HONOURS = setOf("chan", "san", "kun", "sama", "sensei", "senpai", "sempai", "dono")

/** A balloon or a caption. [who] is the number of the one who speaks, [NARRATOR] or [UNSEEN]; its box is in parts of the page. */
class Bubble(val text: String, val box: RectF, val who: Int, /** Where each line of it stands, from the first to the last. */ val lines: List<RectF> = emptyList())

/** Captions, signs and noises belong to the narrator. */
const val NARRATOR = -1
/** Someone speaks who is not in the picture. */
const val UNSEEN = -2
/** Words that belong to the picture, such as a shop sign or a painted noise: they are not read aloud. */
const val SIGN = -3
/** A painted noise; its text is the name of the sound. */
const val NOISE = -4

/** Someone who speaks in a comic. */
class Role(val id: Int, var name: String = "", var woman: Float = 0f, var n: Int = 0, var sure: Float = 0f, val faces: ArrayList<FloatArray> = ArrayList(), var voice: String? = null, /** Speaks in dark balloons: a monster, a machine, a voice from beyond. */ val dark: Boolean = false, /** The page they were last met on. */ var page: Int = -9, /** The voice they were given when they first spoke: a woman's or a man's, and which one. */ var slot: Int = -1, var high: Boolean = false, /** How they look, in a few words, and how old they are, as the AI said it. */ var look: String = "", var age: String = "") { val isWoman get() = woman > 0f }

/** Everyone who speaks in one comic, and with which voice. Kept with the book's pages. */
class Cast(private val dir: File) {
    val roles = ArrayList<Role>(); private var unseen: String? = null; /** Two who turned out to be one: the later number and the one that stays. */ private val was = HashMap<Int, Int>()
    init { try { val o = JSONObject(File(dir, "cast.json").readText()); unseen = o.optString("unseen").ifEmpty { null }; o.optJSONObject("was")?.let { w -> w.keys().forEach { was[it.toInt()] = w.getInt(it) } }; val a = o.getJSONArray("roles")
        for (i in 0 until a.length()) a.getJSONObject(i).let { r -> roles += Role(r.getInt("id"), r.optString("name"), r.getDouble("woman").toFloat(), r.getInt("n"), r.optDouble("sure", 1.0).toFloat(), r.getJSONArray("faces").let { f -> (0 until f.length()).mapTo(ArrayList()) { k -> unpack(f.getString(k)) } }, r.optString("voice").ifEmpty { null }, r.optBoolean("dark"), r.optInt("page", -9), r.optInt("slot", -1), r.optBoolean("high"), r.optString("look"), r.optString("age")) } } catch (_: Exception) { roles.clear(); was.clear() } }

    @Synchronized fun save() = try { dir.mkdirs(); File(dir, "cast.json").writeText(JSONObject().put("unseen", unseen.orEmpty()).put("was", JSONObject(was.mapKeys { it.key.toString() })).put("roles", JSONArray(roles.map { r -> JSONObject().put("id", r.id).put("name", r.name).put("woman", r.woman.toDouble()).put("n", r.n).put("sure", r.sure.toDouble()).put("voice", r.voice.orEmpty()).put("dark", r.dark).put("page", r.page).put("slot", r.slot).put("high", r.high).put("look", r.look).put("age", r.age).put("faces", JSONArray(r.faces.map(::pack))) })).toString()) } catch (_: java.io.IOException) {}
    fun face(id: Int) = File(dir, "face-$id.jpg")

    /** The number that [who] goes by now. */
    @Synchronized fun now(who: Int): Int { var w = who; while (true) w = was[w] ?: return w }
    /** The one who speaks in dark balloons. */
    @Synchronized fun shade(page: Int): Role = (roles.firstOrNull { it.dark } ?: Role(next(), woman = -.05f, sure = 9f, dark = true).also { roles += it }).also { it.n++; it.page = page }
    private var last = -1
    private fun next(): Int { last = max(last, max(roles.maxOfOrNull { it.id } ?: -1, was.keys.maxOrNull() ?: -1)) + 1; return last }

    /** Who has this face: someone met before, or someone new. The [taken] stand in the same picture, so it is none of them. */
    @Synchronized fun meet(face: FloatArray, woman: Float, taken: Set<Int>, clear: Float = 1f, page: Int = -9, /** Whether they say something here, and are not only to be seen. */ speaks: Boolean = true): Role? {
        fun few(x: Float) = x.coerceIn(-.06f, .06f)
        // a woman is not a man, however alike they are drawn; whoever was there a page ago is likely to be there still
        fun other(a: Float, b: Float) = a > 0 != b > 0 && min(abs(a), abs(b)) > .015f
        val best = roles.filter { it.id !in taken && it.faces.isNotEmpty() }.map { r -> r to r.faces.map { dot(it, face) }.sortedDescending().take(3).average().toFloat() - abs(few(woman) - few(r.woman)) - (if (other(few(woman), few(r.woman))) .3f else 0f) + if (page >= 0 && abs(page - r.page) <= 1) .05f else 0f }.maxByOrNull { it.second }
        // someone who says nothing here only helps to know one again who is known well already
        if (!speaks && (best == null || best.second < SURE)) return null
        val r = if (best == null || best.second < ALIKE && roles.size < MOST) Role(next()).also { roles += it } else best.first
        r.woman = (r.woman * r.sure + woman * clear) / (r.sure + clear); r.sure += clear; if (speaks) r.n++; r.page = page // a large face says more than a small one
        r.faces += face; if (r.faces.size > 12) r.faces.removeAt(1)
        // someone seen from the side and someone seen from the front may turn out to be the same
        val twin = roles.firstOrNull { o -> o !== r && o.id !in taken && o.faces.size > 1 && r.faces.size > 1 && !(o.voice != null && r.voice != null) && o.woman > 0 == r.woman > 0 && o.faces.flatMap { a -> r.faces.map { dot(a, it) } }.sortedDescending().let { it.take(max(3, it.size / 3)).average() } > SAME } ?: return r
        val (stay, go) = if (twin.id < r.id) twin to r else r to twin; stay.woman = (stay.woman * stay.sure + go.woman * go.sure) / (stay.sure + go.sure); stay.sure += go.sure; stay.n += go.n; stay.page = page; stay.voice = stay.voice ?: go.voice; if (stay.name.isEmpty()) stay.name = go.name
        go.faces.forEach { if (stay.faces.size < 12) stay.faces += it }; roles.remove(go); was[go.id] = stay.id; return stay
    }
    /** Someone the AI has given a name. */
    @Synchronized fun named(name: String, woman: Boolean?, /** Who the device took it for: if they had no name yet, this is it, and they keep their voice. */ seen: Int = UNSEEN, page: Int = -9): Role {
        val r = roles.firstOrNull { it.name.equals(name, true) } ?: roles.firstOrNull { seen >= 0 && it.id == now(seen) && it.name.isEmpty() && !it.dark }?.also { it.name = name } ?: Role(next(), name, if (woman == true) .05f else -.05f, 0, 1f).also { roles += it }
        // the AI has read what they say and what others call them; the device has only seen a face
        if (woman != null && r.woman > 0 != woman) { r.woman = if (woman) .05f else -.05f; r.sure = max(r.sure, 3f) }; r.n++; if (page >= 0) r.page = page; return r
    }
    /** What the AI knows of someone: a real [name] for whoever was only described before, how old they are and how they look. */
    @Synchronized fun learn(name: String, before: String, look: String, age: String) { val r = roles.firstOrNull { it.name.equals(name, true) } ?: roles.firstOrNull { before.isNotEmpty() && it.name.equals(before, true) }?.also { it.name = name } ?: return; if (look.isNotEmpty()) r.look = look.take(80); if (age in listOf("child", "young", "adult", "old")) r.age = age }

    @Synchronized fun chosen(who: Int): String? = if (who == UNSEEN) unseen else roles.firstOrNull { it.id == now(who) }?.voice
    @Synchronized fun choose(who: Int, voice: String?) { if (who == UNSEEN) unseen = voice else roles.firstOrNull { it.id == now(who) }?.voice = voice; save() }

    /** The voice of [who], and how much higher than it was recorded, when [narrator] tells the rest. All come from one pack: another would have to be loaded for every balloon. */
    @Synchronized fun voice(who: Int, narrator: Voice, there: List<Voice>): Pair<Voice, Float> {
        if (who == NARRATOR) return narrator to 1f; val pool = there.filter { it.pack == narrator.pack && it.id != narrator.id }; there.firstOrNull { it.id == chosen(who) && it.pack == narrator.pack }?.let { return it to 1f }
        val role = roles.firstOrNull { it.id == now(who) }
        // a voice once given stays, unless it is plain by now that it was a man's for a woman, or the other way round
        if (role != null && (role.slot < 0 || role.high != role.isWoman && role.sure > .6f && abs(role.woman) > .02f)) { role.high = role.isWoman; role.slot = -1; val used = roles.filter { it.slot >= 0 && it.high == role.high && it.dark == role.dark }.map { it.slot }; role.slot = generateSequence(0) { it + 1 }.first { it !in used }; save() }
        val woman = role?.high == true; val own = pool.filter { it.woman == woman }; val at = role?.slot ?: 0
        if (role?.dark == true) (own.lastOrNull() ?: pool.firstOrNull() ?: narrator).let { return it to if (it.woman) .68f else .8f }
        val free = if (role == null) own.asReversed() else own; val years = when (role?.age) { "child" -> 1.17f; "old" -> .94f; else -> 1f }
        if (free.isNotEmpty()) return free[at % free.size] to TINTS[at / free.size % TINTS.size] * years
        // only the narrator, or only voices of the other kind: the same voice, but higher or deeper
        val v = pool.firstOrNull() ?: narrator; val k = if (woman == v.woman) TINTS[(at + 1) % TINTS.size] else if (woman) 1.22f else .82f; return v to k * (1 + .05f * (at % 3)) * years
    }

    companion object {
        private const val ALIKE = .73f; private const val SURE = .84f; private const val SAME = .77; private const val MOST = 14; private val TINTS = floatArrayOf(1f, .92f, 1.09f)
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
class ComicEye(private val own: ((String) -> ByteArray)? = null, private val file: (String) -> File) : Closeable {
    private val env = OrtEnvironment.getEnvironment(); private val open = HashMap<String, OrtSession>()
    private fun net(n: String) = open.getOrPut(n) { OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); env.createSession(file(n).path, o) } }
    private val letters by lazy { file("letters.txt").readText().split('\n') }
    private val woman by lazy { val b = ByteBuffer.wrap(file("woman.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); FloatArray(b.remaining()).also { b.get(it) } }
    /** Without what comes with the app itself there are no noises and no places. */
    private val brush by lazy { own?.let { f -> SessionOf(f("paint.onnx")) } }
    private fun SessionOf(b: ByteArray) = OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); env.createSession(b, o) }
    val places by lazy { own?.let { Places(it("places.bin")) } }
    override fun close() { if (own != null) brush?.close(); open.values.forEach { it.close() }; open.clear() }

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
    /** A panel, for [Places]. */
    fun look(page: Bitmap, r: RectF): FloatArray { val x = r.left.toInt().coerceIn(0, page.width - 9); val y = r.top.toInt().coerceIn(0, page.height - 9); val c = Bitmap.createBitmap(page, x, y, r.width().toInt().coerceIn(8, page.width - x), r.height().toInt().coerceIn(8, page.height - y)); val s = Panels.shrink(c, 224, 224); val m = net("faces.onnx")
        val v = tensor(s, MEAN2, STD2).use { t -> m.run(mapOf(m.inputNames.first() to t)).use { q -> val f = (q.get(0) as OnnxTensor).floatBuffer; FloatArray(f.remaining()).also { f.get(it) } } }; if (s !== c) s.recycle(); if (c !== page) c.recycle(); var n = 0f; for (q in v) n += q * q; val k = 1 / sqrt(n.coerceAtLeast(1e-9f)); return FloatArray(v.size) { v[it] * k } }

    @androidx.annotation.VisibleForTesting var trace: ((String) -> Unit)? = null
    /** Large letters painted into the picture, away from the [known] words. */
    fun painted(page: Bitmap, known: List<RectF>, /** In black and white only parts of the letters stand out, so what lies close together is taken as one. */ grey: Boolean = false): List<RectF> {
        val net = brush ?: return emptyList(); val w = 640; val k = page.width / w.toFloat(); val h = ((page.height / k / 32).roundToInt() * 32).coerceIn(32, 1920); val ky = page.height / h.toFloat(); val s = Panels.shrink(page, w, h); val p = FloatArray(w * h)
        tensor(s, MEAN, STD).use { x -> net.run(mapOf(net.inputNames.first() to x)).use { (it.get(0) as OnnxTensor).floatBuffer.get(p) } }; if (s !== page) s.recycle()
        val out = ArrayList<RectF>(); val done = BooleanArray(w * h); val stack = IntArray(w * h)
        for (i in p.indices) if (!done[i] && p[i] > .2f) { var n = 0; stack[n++] = i; done[i] = true; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0; var sum = 0f; var all = 0
            while (n > 0) { val q = stack[--n]; val x = q % w; val y = q / w; sum += p[q]; all++; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y); fun go(z: Int) { if (!done[z] && p[z] > .2f) { done[z] = true; stack[n++] = z } }; if (x > 0) go(q - 1); if (x < w - 1) go(q + 1); if (y > 0) go(q - w); if (y < h - 1) go(q + w) }
            val r = RectF(x0 * k, y0 * ky, (x1 + 1) * k, (y1 + 1) * ky); if (min(x1 - x0, y1 - y0) >= (if (grey) 6 else 10) && sum / all > (if (grey) .4f else .6f) && known.none { cover(it, r) > .12f * area(r) }) out += r }
        if (grey) { var again = true; while (again) { again = false; find@ for (i in out.indices) for (j in 0 until i) { val a = out[i]; val c = out[j]; val near = .9f * max(min(a.width(), a.height()), min(c.width(), c.height())); if (max(a.left, c.left) - min(a.right, c.right) < near && max(a.top, c.top) - min(a.bottom, c.bottom) < near) { val r = RectF(a).apply { union(c) }; if (known.any { cover(it, r) > .3f * area(it) }) continue; out.removeAt(i); out[j] = r; again = true; break@find } } }; out.removeAll { min(it.width(), it.height()) < page.width * .022f } }
        return out.sortedByDescending { area(it) }.take(if (grey) 6 else 4)
    }
    /** The sound of a painted noise: slanted letters are easier to read once they stand straight. Null for a sign. */
    fun noise(page: Bitmap, r: RectF, common: Set<String>, grey: Boolean = false): String? {
        // around the part that stood out there may be more of the word
        if (grey) { for (wide in listOf(.25f, .9f)) { val m = wide * max(r.width(), r.height()); val b = RectF(max(2f, r.left - m), max(2f, r.top - m), min(page.width - 2f, r.right + m), min(page.height - 2f, r.bottom + m)); val said = read(page, b, emptySet()).first; trace?.invoke("$wide $said"); (Noise.sound(said) ?: Noise.like(said))?.let { return it } }; return null }
        val m = .3f * min(r.width(), r.height()); val b = RectF(max(0f, r.left - m), max(0f, r.top - m), min(page.width.toFloat(), r.right + m), min(page.height.toFloat(), r.bottom + m)); val c = Bitmap.createBitmap(page, b.left.toInt(), b.top.toInt(), b.width().toInt().coerceAtLeast(8), b.height().toInt().coerceAtLeast(8)); var like: String? = null
        try { for (turn in listOf(0f, 15f, -15f, 30f, -30f)) {
            val t = if (turn == 0f) c else Bitmap.createBitmap(c.width, c.height, Bitmap.Config.ARGB_8888).also { o -> o.eraseColor(c.getPixel(0, 0) or (255 shl 24)); android.graphics.Canvas(o).apply { rotate(turn, c.width / 2f, c.height / 2f); drawBitmap(c, 0f, 0f, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) } }
            val said = read(t, RectF(4f, 4f, t.width - 4f, t.height - 4f), emptySet()).first; if (t !== c) t.recycle(); Noise.sound(said)?.let { return it }
            if (turn == 0f && Regex("[a-z]{3,}").findAll(said.lowercase()).any { it.value in common }) return null; if (like == null) like = Noise.like(said) } } finally { if (c !== page) c.recycle() }
        return like ?: Noise.some(r)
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
    /** What shows who speaks: the tail of each balloon, from its root to its tip; which balloons run into one another; and what colour they are. */
    class Shape(val tails: List<Tail?>, val same: List<Int>, val base: List<Int>)
    class Tail(val from: PointF, val to: PointF)

    /** Finds the shape of the balloons around [words], where they stand out from the picture. One that runs out into the gutter is looked at only as far as its panel goes. */
    fun shapes(page: Bitmap, words: List<RectF>, panels: List<RectF> = emptyList()): Shape {
        val k = min(1f, 900f / page.width); val w = (page.width * k).roundToInt(); val h = (page.height * k).roundToInt(); val s = Panels.shrink(page, w, h); val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h); if (s !== page) s.recycle()
        val mine = IntArray(w * h) { -1 }; val root = IntArray(words.size) { it }; fun top(i: Int): Int { var a = i; while (root[a] != a) a = root[a]; return a }; val stack = IntArray(w * h); val tint = IntArray(words.size) { -1 }; val boxes = words.map { RectF(it.left * k, it.top * k, it.right * k, it.bottom * k) }; val good = BooleanArray(words.size)
        for ((i, r) in boxes.withIndex()) {
            val x0 = r.left.toInt().coerceIn(0, w - 1); val x1 = r.right.toInt().coerceIn(0, w - 1); val y0 = r.top.toInt().coerceIn(0, h - 1); val y1 = r.bottom.toInt().coerceIn(0, h - 1); if (x1 - x0 < 6 || y1 - y0 < 6) continue
            val some = ArrayList<Int>(); for (y in y0..y1 step 2) for (x in x0..x1 step 2) some += px[y * w + x]; val base = IntArray(3) { c -> some.map { it shr (16 - 8 * c) and 255 }.sorted().let { l -> val m = l[l.size / 2]; if (m > 127) l[l.size * 3 / 4] else l[l.size / 4] } }; tint[i] = Color.rgb(base[0], base[1], base[2])
            fun like(c: Int) = (0..2).all { abs((c shr (16 - 8 * it) and 255) - base[it]) < 52 }
            val home = panels.filter { it.contains(words[i].centerX(), words[i].centerY()) }.minByOrNull { area(it) }; val most = max(4 * r.width() * r.height(), (r.width() + 2.5f * r.height()) * 3.5f * r.height())
            for (inside in listOf(false, true)) {
                if (inside && home == null) break; val fx = max(r.width(), r.height()) * 1.1f + w * .05f; var a0 = (r.left - fx).toInt().coerceAtLeast(0); var a1 = (r.right + fx).toInt().coerceAtMost(w - 1); var b0 = (r.top - fx).toInt().coerceAtLeast(0); var b1 = (r.bottom + fx).toInt().coerceAtMost(h - 1)
                if (inside) { a0 = max(a0, (home!!.left * k).toInt() + 3); a1 = min(a1, (home.right * k).toInt() - 3); b0 = max(b0, (home.top * k).toInt() + 3); b1 = min(b1, (home.bottom * k).toInt() - 3) }
                var n = 0; val met = HashSet<Int>(); fun pour(p: Int) { if (mine[p] != i && like(px[p])) { if (mine[p] >= 0) met += mine[p] else { mine[p] = i; stack[n++] = p } } }
                for (y in max(y0, b0)..min(y1, b1)) for (x in max(x0, a0)..min(x1, a1)) pour(y * w + x)
                var all = 0; var open = false
                while (n > 0) { val p = stack[--n]; val x = p % w; val y = p / w; all++
                    if (x <= a0 || x >= a1 || y <= b0 || y >= b1) { if (!inside) { open = true; break } else continue }
                    pour(p - 1); pour(p + 1); pour(p - w); pour(p + w) }
                // what runs off into the picture is no balloon
                if (open || all > most) { for (p in mine.indices) if (mine[p] == i) mine[p] = -1 } else { good[i] = true; met.forEach { root[top(i)] = top(it) }; break }
            }
        }
        val tails = arrayOfNulls<Tail>(words.size); val sets = words.indices.filter { good[it] }.groupBy { top(it) }
        for ((_, set) in sets) tails(mine, w, h, set, boxes).forEach { (i, t) -> tails[i] = Tail(PointF(t.from.x / k, t.from.y / k), PointF(t.to.x / k, t.to.y / k)) }
        return Shape(tails.toList(), words.indices.map { if (good[it]) top(it) else it }, tint.toList())
    }

    /** What is left of a balloon once its round body is taken away: a tail, if it is long enough and does not lead to the next balloon. */
    private fun tails(mine: IntArray, w: Int, h: Int, set: List<Int>, boxes: List<RectF>): Map<Int, Tail> {
        val own = set.toHashSet(); var x0 = w; var x1 = 0; var y0 = h; var y1 = 0; for (p in mine.indices) if (mine[p] in own) { val x = p % w; val y = p / w; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }; if (x1 <= x0 || y1 <= y0) return emptyMap()
        val bw = x1 - x0 + 3; val bh = y1 - y0 + 3; val n = bw * bh; val far = 1 shl 20; val stack = IntArray(n); var top = 0; val out = BooleanArray(n)
        fun full(p: Int): Boolean { val x = p % bw - 1 + x0; val y = p / bw - 1 + y0; return x in x0..x1 && y in y0..y1 && mine[y * w + x] in own }
        // the letters are holes in it
        out[0] = true; stack[top++] = 0; while (top > 0) { val p = stack[--top]; val x = p % bw; val y = p / bw; fun go(q: Int) { if (!out[q] && !full(q)) { out[q] = true; stack[top++] = q } }; if (x > 0) go(p - 1); if (x < bw - 1) go(p + 1); if (y > 0) go(p - bw); if (y < bh - 1) go(p + bw) }
        /** How far each place is from the nearest seed, in thirds of a pixel, and which one that is. */
        fun reach(seed: IntArray): IntArray { val d = IntArray(n) { if (seed[it] >= 0) 0 else far }
            fun take(p: Int, q: Int, c: Int) { if (d[q] + c < d[p]) { d[p] = d[q] + c; seed[p] = seed[q] } }
            for (y in 0 until bh) for (x in 0 until bw) { val p = y * bw + x; if (x > 0) take(p, p - 1, 3); if (y > 0) { take(p, p - bw, 3); if (x > 0) take(p, p - bw - 1, 4); if (x < bw - 1) take(p, p - bw + 1, 4) } }
            for (y in bh - 1 downTo 0) for (x in bw - 1 downTo 0) { val p = y * bw + x; if (x < bw - 1) take(p, p + 1, 3); if (y < bh - 1) { take(p, p + bw, 3); if (x > 0) take(p, p + bw - 1, 4); if (x < bw - 1) take(p, p + bw + 1, 4) } }
            return d }
        val deep = reach(IntArray(n) { if (out[it]) 0 else -1 })
        fun within(r: RectF) = (max(r.top.toInt() - y0 + 1, 0)..min(r.bottom.toInt() - y0 + 1, bh - 1)).maxOfOrNull { y -> (max(r.left.toInt() - x0 + 1, 0)..min(r.right.toInt() - x0 + 1, bw - 1)).maxOfOrNull { deep[y * bw + it] } ?: 0 } ?: 0
        val r = (set.minOf { within(boxes[it]) } * .52f).toInt().coerceAtLeast(6); val body = IntArray(n) { -1 }; var count = 0
        for (i in 0 until n) if (deep[i] >= r && body[i] < 0) { body[i] = count; stack[top++] = i; while (top > 0) { val p = stack[--top]; fun go(q: Int) { if (deep[q] >= r && body[q] < 0) { body[q] = count; stack[top++] = q } }; go(p - 1); go(p + 1); go(p - bw); go(p + bw) }; count++ }
        if (count == 0) return emptyMap(); val near = reach(body); val open = r + 4; val seen = BooleanArray(n); val found = HashMap<Int, Pair<Int, Tail>>()
        for (i in 0 until n) if (!out[i] && near[i] > open && !seen[i]) { seen[i] = true; stack[top++] = i; var tip = i; var foot = i; val to = HashSet<Int>()
            while (top > 0) { val p = stack[--top]; if (near[p] > near[tip]) tip = p; if (near[p] < near[foot]) foot = p; to += body[p]; for (q in intArrayOf(p - 1, p + 1, p - bw, p + bw)) if (q in 0 until n && !out[q]) { if (near[q] > open) { if (!seen[q]) { seen[q] = true; stack[top++] = q } } else to += body[q] } }
            val long = near[tip] - r; if (to.size > 1 || long < max(r * .42f, w * .006f * 3)) continue
            fun at(p: Int) = PointF((p % bw - 1 + x0).toFloat(), (p / bw - 1 + y0).toFloat())
            val a = at(foot); val whose = set.minByOrNull { val b = boxes[it]; hypot(max(0f, max(b.left - a.x, a.x - b.right)), max(0f, max(b.top - a.y, a.y - b.bottom))) }!!
            if ((found[whose]?.first ?: 0) < long) found[whose] = long to Tail(a, at(tip)) }
        return found.mapValues { it.value.second }
    }

    /** The lines of what stands in [r], from the first to the last; [upright] for writing that runs from the top down, column after column from the right. Empty if they cannot be told apart. */
    fun lines(page: Bitmap, r: RectF, upright: Boolean): List<RectF> {
        val more = max(6f, min(r.width(), r.height()) * .07f); val x0 = (r.left - more).toInt().coerceIn(0, page.width - 1); val y0 = (r.top - more).toInt().coerceIn(0, page.height - 1); val cw = ((r.right + more).toInt() - x0).coerceAtMost(page.width - x0); val ch = ((r.bottom + more).toInt() - y0).coerceAtMost(page.height - y0); if (cw < 8 || ch < 8) return emptyList()
        val px = IntArray(cw * ch); page.getPixels(px, 0, cw, x0, y0, cw, ch); val g = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10 }; val l = g.sortedArray(); val base = l[l.size / 2].let { if (it > 127) l[l.size * 3 / 4] else l[l.size / 4] }; val reach = max(base - l[l.size * 3 / 100], l[l.size * 97 / 100] - base); if (reach < 45) return emptyList()
        // the balloon's rim comes in at the corners: whatever hangs together with the edge is no letter
        val dark = BooleanArray(px.size) { abs(g[it] - base) > reach * .5f }; val stack = IntArray(px.size); var top = 0; fun wipe(p: Int) { if (dark[p]) { dark[p] = false; stack[top++] = p } }
        for (x in 0 until cw) { wipe(x); wipe((ch - 1) * cw + x) }; for (y in 0 until ch) { wipe(y * cw); wipe(y * cw + cw - 1) }
        while (top > 0) { val p = stack[--top]; val x = p % cw; val y = p / cw; if (x > 0) wipe(p - 1); if (x < cw - 1) wipe(p + 1); if (y > 0) wipe(p - cw); if (y < ch - 1) wipe(p + cw) }
        val n = if (upright) cw else ch; val m = if (upright) ch else cw; fun ink(a: Int, b: Int) = dark[if (upright) b * cw + a else a * cw + b]
        val sum = IntArray(n) { a -> (0 until m).count { b -> ink(a, b) } }; val least = max(1f, m * .012f); val seg = ArrayList<IntArray>(); var from = -1
        for (a in 0..n) { val on = a < n && sum[a] > least; if (on && from < 0) from = a; if (!on && from >= 0) { seg += intArrayOf(from, a); from = -1 } }
        if (seg.isEmpty()) return emptyList(); val high = seg.map { it[1] - it[0] }.sorted().let { h -> h.filter { it > h.last() * .3f }.let { it[it.size / 2] } }
        // dots and accents belong to the line beside them; two lines that touch are parted
        val out = ArrayList<IntArray>(); for ((i, s) in seg.withIndex()) { val size = s[1] - s[0]
            if (size < high * .4f) { val next = seg.getOrNull(i + 1); val up = out.lastOrNull()?.let { s[0] - it[1] } ?: 9999; val down = next?.let { it[0] - s[1] } ?: 9999; if (min(up, down) < high * .35f) { if (up <= down) out.last()[1] = s[1] else next!![0] = s[0] }; continue }
            val k = (size / high.toFloat()).let { if (it < 1.75f) 1 else it.roundToInt() }; for (j in 0 until k) out += intArrayOf(s[0] + size * j / k, s[0] + size * (j + 1) / k) }
        val pad = high * .16f
        return out.mapNotNull { s -> val on = (0 until m).filter { b -> (s[0] until s[1]).count { a -> ink(a, b) } > 1 }; if (on.isEmpty()) null else { val a = s[0] - pad; val z = s[1] + pad; val b = on.first() - pad * 1.5f; val y = on.last() + 1 + pad * 1.5f; if (upright) RectF(x0 + a, y0 + b, x0 + z, y0 + y) else RectF(x0 + b, y0 + a, x0 + y, y0 + z) } }.let { if (upright) it.asReversed() else it }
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
            // on a page of the same colour the corners say nothing
            if (listOf(-.05f to -.06f, 1.05f to -.06f, -.05f to 1.06f, 1.05f to 1.06f).count { (u, v) -> like(at(u, v)) } > 2) return false
            return listOf(.045f to .06f, .955f to .06f, .045f to .94f, .955f to .94f).all { (u, v) -> like(at(u, v)) || like(at(u * .96f + .02f, v * .96f + .02f)) }
        }

        /** Which head says which balloon, of those in one panel; -1 for none. Two balloons side by side are mostly two people, two that run into one another are one. */
        fun speakers(balloons: List<RectF>, heads: List<RectF>, panel: RectF, tails: List<Tail?> = emptyList(), same: List<Int> = emptyList()): List<Int> {
            if (heads.isEmpty()) return balloons.map { -1 }; val again = panel.width() * .22f; val sets = balloons.indices.groupBy { same.getOrNull(it) ?: (-1 - it) }.values.toList()
            // a tail points at the one who speaks: from its end it is not far, and straight on
            fun aim(h: RectF, t: Tail): Float { val dx = t.to.x - t.from.x; val dy = t.to.y - t.from.y; val hx = h.centerX() - t.to.x; val hy = h.centerY() + h.height() * .2f - t.to.y; val turn = if (h.contains(t.to.x, t.to.y)) 0f else 1 - (dx * hx + dy * hy) / (hypot(dx, dy) * hypot(hx, hy)).coerceAtLeast(1f); return hypot(max(0f, max(h.left - t.to.x, t.to.x - h.right)), max(0f, max(h.top - t.to.y, t.to.y - h.bottom))) + turn * panel.width() * .3f }
            fun far(b: RectF, h: RectF): Float { val dx = max(0f, max(b.left - h.right, h.left - b.right)); val dy = max(0f, max(b.top - h.bottom, h.top - b.bottom)); return hypot(dx, dy) + .3f * abs(b.centerX() - h.centerX()) + if (b.centerY() > h.bottom) panel.height() * .12f else 0f }
            val sure = sets.map { s -> s.any { tails.getOrNull(it) != null } }; val d = sets.mapIndexed { i, s -> heads.map { h -> if (sure[i]) s.mapNotNull { tails.getOrNull(it) }.minOf { aim(h, it) } * 1.5f else s.minOf { far(balloons[it], h) } } }
            var best = d.map { l -> l.indices.minByOrNull { l[it] }!! }
            if (sets.size <= 6 && heads.size <= 6) { var least = Float.MAX_VALUE; val now = IntArray(sets.size)
                fun go(i: Int, sum: Float) { if (sum >= least) return; if (i == now.size) { least = sum; best = now.toList(); return }; for (h in heads.indices) { val met = !sure[i] && (0 until i).any { now[it] == h && !sure[it] }; now[i] = h; go(i + 1, sum + d[i][h] + if (met) again else 0f) } }
                go(0, 0f) }
            val out = IntArray(balloons.size); sets.forEachIndexed { i, s -> s.forEach { out[it] = best[i] } }; return out.toList()
        }
        /** A shadow or a back, all of one colour, is taken for a head now and then. */
        fun blank(b: Bitmap, r: RectF): Boolean { val n = HashMap<Int, Int>(); for (i in 0 until 20) for (j in 0 until 20) { val c = b.getPixel((r.left + r.width() * (i + .5f) / 20).toInt().coerceIn(0, b.width - 1), (r.top + r.height() * (j + .5f) / 20).toInt().coerceIn(0, b.height - 1)); n.merge((Color.red(c) / 40) * 49 + (Color.green(c) / 40) * 7 + Color.blue(c) / 40, 1, Int::plus) }; return n.values.sortedDescending().take(2).sum() > 400 * .82f }
        /** White writing on black. */
        fun dark(c: Int) = c != -1 && max(Color.red(c), max(Color.green(c), Color.blue(c))) < 80
        /** Whether a page has colours; in black and white a dark balloon says nothing about who speaks. */
        fun coloured(b: Bitmap): Boolean { var n = 0; val step = max(1, b.width / 60); var all = 0; for (y in step / 2 until b.height step step) for (x in step / 2 until b.width step step) { val c = b.getPixel(x, y); all++; if (max(Color.red(c), max(Color.green(c), Color.blue(c))) - min(Color.red(c), min(Color.green(c), Color.blue(c))) > 40) n++ }; return n > all * .15f }
    }
}

/** Puts right what was read in a balloon. */
object Script2 {
    /** Letters with how sure the eye was of each. */
    fun clean(raw: List<Pair<String, Float>>, common: Set<String> = emptySet()): String {
        val b = StringBuilder(); val l = if (common.isEmpty()) raw else spell(raw, common); l.forEachIndexed { i, (c, p) -> val mark = c.length == 1 && !c[0].isLetterOrDigit() && !c[0].isWhitespace(); val stray = mark && (p < .6f && c[0] !in "'’" || c[0] in "/\\|_^~<>=[]{}" || c[0] == '(' && i >= l.size - 2); if (!stray) b.append(c) }
        return tidy(if (common.isEmpty()) b.toString() else twins(b.toString(), common))
    }
    private val BIDS = "him|her|them|it|me|you|us|show|showed|shut|pick|give|gave|stand|wake|hurry|come|came|go|going|look|blow|hang|grow|get|got|what's|that's"
    /** A round U whose two sides stand apart is taken for L and I. */
    private fun twins(t: String, common: Set<String>): String = Regex("[A-Za-z]{2,}").replace(t) { m -> val w = m.value; val low = w.lowercase(); if (low in common || !low.contains("li") && !low.contains("l")) return@replace w
        for (k in listOf("li", "l")) { var i = low.indexOf(k); while (i >= 0) { val x = low.replaceRange(i, i + k.length, "u"); if (x.length > 1 && x in common) return@replace if (w[0].isUpperCase()) if (w.all { it.isUpperCase() }) x.uppercase() else x.replaceFirstChar { it.uppercase() } else x; i = low.indexOf(k, i + 1) } }; w }
        .replace(Regex("(?i)\\b($BIDS) l(i?)p\\b")) { it.groupValues[1] + if (it.value.last() == 'P') " UP" else " up" }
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
    /** Puts words together again that were divided at the end of a line: PESSI- MISTIC, but well-known. */
    fun join(t: String, common: Set<String>): String {
        // letters and figures that look alike: 6R06 is GROG, I0 is 10
        val n = Regex("\\b[IOl](?=\\d)|(?<=\\d)[IOl]\\b").replace(t) { if (it.value == "O") "0" else "1" }; val s = Regex("(?<![\\p{L}\\d])[A-Z60]{3,}(?![\\p{L}\\d])").replace(n) { m -> if (m.value.count(Char::isLetter) > 0) m.value.replace('6', 'G').replace('0', 'O') else m.value }
        return Regex("(\\p{L}{2,})[-‐] (\\p{L}{2,})").replace(s) { m -> val (a, b) = m.destructured; val w = (a + b).lowercase(); if (b.lowercase() in HONOURS) "$a-$b" else if (w in common || a.lowercase() !in common || b.lowercase() !in common) a + b else "$a-$b" }
    }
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
    override fun text(part: Int) = Telling(join(said(part)))
    override fun role(part: Int, at: Int) = spot(said(part), at)?.who?.let { cast.now(it) } ?: NARRATOR
    override fun boxes(part: Int, from: Int, to: Int): List<Pair<Int, RectF>> { var x = 0; val out = ArrayList<Pair<Int, RectF>>(); for (b in said(part)) { if (x < to && x + b.text.length > from) covered(b, from - x, to - x).forEach { out += part to it }; x += b.text.length + 1 }; return out }
    /** The page that will be wanted first, so that no other is looked at before it. */
    var first = 0
    /** Told when a page has to be looked at, which takes a while. */
    var looks: ((Int) -> Unit)? = null
    private var heard: String? = null
    /** A few pages from the middle, so that the language need not be asked for. */
    override fun sample(): String = heard ?: run { val s = StringBuilder(); if (known()) for (p in listOf(first, first + 1, first + 2, parts / 2, parts / 3).distinct().filter { it in 0 until parts }) { if (s.count { it.isLetter() } > 60) break; s.append(join(bubbles(p, null).filter { it.who >= UNSEEN })).append('\n') }; s.toString() }.also { heard = it }
    override val pictures by lazy { sample().count { it.isLetter() } < 40 }
    private fun known() = FILES.all { file(it) != null }

    private fun bubbles(page: Int) = bubbles(page, lang)
    /** What is read aloud of a page. */
    private fun said(page: Int) = bubbles(page).filter { it.who >= UNSEEN }
    /** Which side it is read from: what the reader chose, or what the pages turned out to be. */
    @Volatile var right = book.rtl
    /** Told when the pages turn out to be read from the other side. */
    var turned: ((Boolean) -> Unit)? = null
    /** For how many milliseconds the AI may be waited for, before a page is read as the device saw it. */
    var patience: () -> Long = { 3500 }
    /** One look at a page at a time. */
    private val sight = Any(); @Volatile private var shut = false
    private fun worker(name: String) = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, name).apply { isDaemon = true } }
    private val scout = lazy { worker("comic-ahead") }; private val clerk = lazy { worker("comic-ai") }; private val asks = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.Future<List<Bubble>?>>()
    private fun helper() = Ai.now?.takeIf { android.os.SystemClock.elapsedRealtime() >= Ai.rest }

    /** A page as it is going to be read; once it was asked for it stays as it is until the book is opened anew. */
    private fun bubbles(page: Int, lang: String?): List<Bubble> {
        synchronized(kept) { kept[page]?.let { return it } }; if (page !in 0 until parts || shut) return emptyList(); val own = look(page, lang, true); if (lang == null) return own
        val l = if (by(page) == AI || helper() == null || own.none { it.who >= UNSEEN }) own else try { ask(page, lang)?.get(patience(), java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: java.util.concurrent.TimeoutException) { null } catch (_: java.util.concurrent.ExecutionException) { null } catch (_: java.util.concurrent.CancellationException) { null } ?: own
        return synchronized(kept) { kept.getOrPut(page) { l } }.also { ahead(page, lang) }
    }
    /** While this page is being read, the next two are looked at. */
    private fun ahead(page: Int, lang: String) { if (!known() || shut) return; try { scout.value.schedule({ for (p in page + 1..min(page + 2, parts - 1)) { if (shut) break; try { val l = look(p, lang, false); if (helper() != null && by(p) != AI && l.any { it.who >= UNSEEN }) ask(p, lang) } catch (e: Exception) { if (!shut) app.bookworm.data.Journal.trouble("Looking ahead at page $p", e); break } } }, 2, java.util.concurrent.TimeUnit.SECONDS) } catch (_: java.util.concurrent.RejectedExecutionException) {} }
    private fun ask(page: Int, lang: String): java.util.concurrent.Future<List<Bubble>?>? = try { asks.getOrPut(page) { clerk.value.submit(java.util.concurrent.Callable { try { helper()?.let { better(it, page, lang) } } finally { asks.remove(page) } }) } } catch (_: java.util.concurrent.RejectedExecutionException) { null }

    /** What the device itself makes of a page. Slow the first time. Without a [lang] the eye reads what it can. */
    private fun look(page: Int, lang: String?, tell: Boolean): List<Bubble> = synchronized(sight) {
        if (shut) return emptyList(); val eyes = lang == null || lang in ComicEye.READS; val old = load(dir, page); if (old != null && (old.second == AI || old.second == if (eyes) EYE else lang)) return ordered(old.first, page)
        val began = android.os.SystemClock.elapsedRealtime()
        if (!known()) throw NoEye(lang ?: "en"); val e = eye ?: ComicEye({ n -> context.assets.open("voice/$n").use { it.readBytes() } }) { file(it)!! }.also { eye = it }; if (tell) looks?.invoke(page); val b = print.picture(page, 2400) ?: return emptyList()
        try {
            val w = b.width.toFloat(); val h = b.height.toFloat()
            fun part(r: RectF) = RectF(r.left / w, r.top / h, r.right / w, r.bottom / h)
            fun full(r: RectF) = RectF(r.left * w, r.top * h, r.right * w, r.bottom * h)
            val found = Panels.find(b, true); val spots = e.find(b); val round = spots.filter { it.kind == 0 }
            class Bit(val text: String, val box: RectF, val words: RectF, var caption: Boolean, val sign: Boolean, var panel: Int, val boxed: Boolean = false) { var tail: ComicEye.Tail? = null; var set = 0; var dark = false }
            var panels = Panels.order(found, right) { it }.map(::full); fun within(box: RectF) = panels.indices.maxByOrNull { ComicEye.cover(panels[it], box) * 1e3f - hypot(panels[it].centerX() - box.centerX(), panels[it].centerY() - box.centerY()) } ?: 0
            val words = if (eyes) null else print.words(page, lang); val pointers = ArrayList<String>()
            val bits = spots.filter { it.kind > 0 }.mapNotNull { s -> val home = round.filter { ComicEye.cover(it.box, s.box) > .7f * ComicEye.area(s.box) }.minByOrNull { ComicEye.area(it.box) }?.takeIf { r -> spots.count { it.kind > 0 && ComicEye.cover(it.box, r.box) > .7f * ComicEye.area(it.box) } == 1 }; val box = home?.box ?: s.box
                val t = if (words == null) Script2.join(e.read(b, s.box, common(context)).first, common(context)) else Script2.tidy(words.raw.filter { q -> part(s.box).contains(q.box.centerX(), q.box.centerY()) }.joinToString(" ") { it.text })
                if (t.count { it.isLetter() }.let { n -> n == 1 || n == 0 && t.count(Char::isDigit) < 2 } && t.none { it.isLetter() && it.code > 0x2E80 } || POINTER.containsMatchIn(t).also { if (it) pointers += t }) null else Bit(t, box, s.box, s.kind == 2 || home != null && ComicEye.boxed(b, home.box), s.kind == 2 && home == null && painted(t, s.sure, lang, eyes), within(box), home != null && ComicEye.boxed(b, home.box)) }
            val colours = ComicEye.coloured(b)
            // a manga in translation is still read from the right
            if (lang != null) side(page, colours, bits.map { it.text } + pointers, panels.indices.flatMap { i -> Panels.beside(bits.filter { it.panel == i }, { it.words }) { it.text } }.sum())?.let { r -> right = r; turned?.invoke(r); panels = Panels.order(found, right) { it }.map(::full); bits.forEach { it.panel = within(it.box) } }
            // who is near enough to have said it
            val heads = if (bits.all { it.caption }) emptyList() else e.heads(b); val who = HashMap<Bit, Int>(); val free = bits.filter { !it.sign }
            e.shapes(b, free.map { it.words }, panels).let { s -> free.forEachIndexed { i, x -> x.tail = s.tails[i]; x.set = s.same[i]; val dark = ComicEye.dark(s.base[i]); x.dark = colours && dark
                // black and white: the story is told in dark or square boxes; loose words on white, with somebody near, are said by them
                if (!colours) x.caption = dark || x.boxed || x.caption && heads.none { h -> ComicEye.cover(h, panels[x.panel]) > .5f * ComicEye.area(h) } } }
            // dark boxes beside light ones are another voice, not the one that tells the story
            if (bits.none { it.caption && !it.dark && !it.sign }) bits.forEach { if (it.caption) it.dark = false }; bits.forEach { x -> if (x.caption && x.dark) who[x] = cast.shade(page).id }
            val talks = panels.indices.map { i -> Panels.talk(bits.filter { it.panel == i && !it.caption }, right, 1f, { it.box.let { r -> RectF(r.left / w, r.top / w, r.right / w, r.bottom / w) } }) { it.text } }
            panels.forEachIndexed { i, p -> val near = heads.filter { ComicEye.cover(it, p) > .5f * ComicEye.area(it) && !(colours && ComicEye.blank(b, it)) }; val met = HashMap<Int, Int>()
                talks[i].filter { it.dark }.forEach { x -> who[x] = cast.shade(page).also { r -> if (!cast.face(r.id).isFile) picture(e, b, x.box, r.id) }.id }; val here = talks[i].filter { !it.dark }
                ComicEye.speakers(here.map { it.box }, near, p, here.map { it.tail }, here.map { it.set }).let { says ->
                    // everyone who can be seen well is looked at: it helps to know them again
                    fun meet(n: Int, speaks: Boolean): Int = met[n] ?: run { val (f, sex) = e.face(b, near[n]); cast.meet(f, sex, met.values.map(cast::now).toSet(), (near[n].width() / w * 10).let { it * it }.coerceIn(.02f, 1.5f), page, speaks)?.let { r -> if (!cast.face(r.id).isFile) picture(e, b, near[n], r.id); r.id.also { met[n] = it } } ?: UNSEEN }
                    says.forEachIndexed { k, n -> who[here[k]] = if (n < 0) UNSEEN else meet(n, true) }; if (lang != null) for (n in near.indices) if (near[n].width() > w * .075f) meet(n, false) } }
            // nobody to be seen: of two who were talking it is the other one's turn; one alone goes on speaking
            val spoken = talks.flatten().filter { !it.dark }; fun was(i: Int) = who[spoken[i]]?.takeIf { it >= 0 }
            for (i in spoken.indices) if (was(i) == null) { if (i > 0 && spoken[i - 1].set == spoken[i].set) { who[spoken[i]] = who[spoken[i - 1]] ?: UNSEEN; continue }
                val before = (i - 1 downTo max(0, i - 5)).mapNotNull(::was).distinct(); who[spoken[i]] = before.getOrNull(1) ?: before.firstOrNull() ?: (i + 1 until spoken.size).firstNotNullOfOrNull(::was) ?: UNSEEN }
            var l = bits.map { x -> Bubble(x.text, part(x.box), if (x.sign) SIGN else if (x.caption && !x.dark) NARRATOR else who[x] ?: UNSEEN, if (x.sign) emptyList() else e.lines(b, x.words, upright(x.text, x.words)).map(::part)) }; val by = if (eyes) EYE else lang!!
            l = ordered(l, page, panels.map(::part), h / w)
            // what can be heard in the pictures
            val noises = bits.filter { it.sign }.mapNotNull { x -> Noise.sound(x.text)?.let { it to x.words } } + e.painted(b, spots.map { it.box }, !colours).mapNotNull { r -> e.noise(b, r, common(context), !colours)?.let { it to r } }
            l = l + noises.map { (s, r) -> Bubble(s, part(r), NOISE) }; val beds = e.places?.let { q -> val from = heard(page - 1); q.start(from?.first, from?.second); panels.map { q.see(e.look(b, it)).orEmpty() } }.orEmpty()
            cast.save(); save(page, l, by, panels.map(::part), h / w, beds, e.places?.state); app.bookworm.data.Learn.speed("comic.look", android.os.SystemClock.elapsedRealtime() - began, "balloons" to l.count { it.who >= UNSEEN }, "tell" to tell); return l
        } finally { b.recycle() }
    }
    /** What speaks for one side or the other, gathered from page to page: above 0 for the right. */
    private var lean = 0f; private var grey = 0; private var bright = 0
    /** The side the book is read from, if that is plain by now and is not the one it was taken for. */
    private fun side(page: Int, colours: Boolean, texts: List<String>, run: Int): Boolean? {
        if (!right && page > 0) { if (colours) bright++ else grey++ }; val all = texts.joinToString(" ").lowercase(); if (Regex("read (?:this way|from right|right to left)|right[- ]to[- ]left|wrong way|back of (?:the|this) book|start from the other").containsMatchIn(all)) lean += 3f
        lean += (.7f * run).coerceIn(-1.4f, 1.4f); if (right || bright > grey) return null
        val name = "${book.title} ${book.filePath?.substringAfterLast('/').orEmpty()}".lowercase(); val told = if (Panels.MANGA.containsMatchIn(name)) 2.2f else if (Regex("\\b(?:chapter|ch|chap)[ ._-]*\\d").containsMatchIn(name)) 1.3f else 0f
        // a look at how the rest is printed, so that the first pages are not read from the wrong side
        if (told > 0 && grey == 0) for (p in (1..5).map { it * parts / 6 }.distinct().filter { it != page && it in 1 until parts }) print.picture(p, 500)?.let { if (ComicEye.coloured(it)) bright++ else grey++; it.recycle() }; if (bright > grey) return null
        return if (lean + told + min(1.2f, .4f * grey + if (colours) 0f else .4f) >= 2.4f) true else null
    }

    /** How the places stood at the end of [page]. */
    private fun heard(page: Int): Pair<FloatArray, String?>? = try { val o = JSONObject(at(dir, page).readText()); val a = o.getJSONArray("places"); val b = o.getJSONArray("beds"); FloatArray(a.length()) { a.getDouble(it).toFloat() } to (if (b.length() == 0) null else b.getString(b.length() - 1).ifEmpty { null }) } catch (_: Exception) { null }

    /** What is to be heard with a sentence of [part]: behind it, before it and after it. [text] is empty for a page without words. */
    class Stage(val bed: String?, val before: List<String>, val after: List<String>)
    fun stage(part: Int, from: Int, to: Int): Stage {
        val all = bubbles(part); val said = all.filter { it.who >= UNSEEN }; val noises = all.filter { it.who == NOISE }; val p = (panels(dir, part) ?: listOf(RectF(0f, 0f, 1f, 1f))).let { Panels.order(it, right) { r -> r } }; val beds = try { JSONObject(at(dir, part).readText()).optJSONArray("beds")?.let { a -> (0 until a.length()).map { a.getString(it) } } } catch (_: Exception) { null }.orEmpty()
        fun home(b: Bubble) = home(p, b.box)
        fun sounds(l: List<Bubble>) = l.sortedWith(compareBy({ home(it) }, { it.box.centerY() })).map { it.text }
        if (said.isEmpty()) return Stage(beds.lastOrNull()?.ifEmpty { null }, emptyList(), sounds(noises))
        var x = 0; val i = said.indexOfFirst { b -> (from < x + b.text.length + 1).also { if (!it) x += b.text.length + 1 } }.let { if (it < 0) said.size - 1 else it }; val b = said[i]; val mine = home(b); val first = from <= x; val last = to >= x + b.text.length
        // a noise comes after the last balloon that stands no lower in its panel, or after the panel before
        val homes = said.map(::home); fun after(n: Bubble): Int { val h = home(n); return said.indices.lastOrNull { homes[it] == h && said[it].box.centerY() <= n.box.centerY() + .03f } ?: homes.indexOfFirst { it >= h }.let { if (it < 0) said.size else it } - 1 }
        val before = if (first && i == 0) noises.filter { after(it) < 0 } else emptyList(); val after = if (last) noises.filter { after(it) == i } else emptyList()
        return Stage(beds.getOrNull(mine)?.ifEmpty { null }, sounds(before), sounds(after)) }
    /** The words the narrator says on [part], apart from what people say. */
    fun told(part: Int, from: Int) = role(part, from) == NARRATOR

    private fun picture(e: ComicEye, b: Bitmap, head: RectF, id: Int) { val c = e.square(b, head, 1.3f); val s = Panels.shrink(c, 160, 160); try { dir.mkdirs(); cast.face(id).outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 86, it) } } catch (_: java.io.IOException) {}; if (s !== c) s.recycle(); c.recycle() }

    /** The panels were stored with the page; the side the book is read from may have changed since. */
    private fun ordered(l: List<Bubble>, page: Int, panels: List<RectF>? = null, tall: Float = 0f): List<Bubble> {
        if (panels == null && by(page) == AI && !turned(page)) return l
        return row(l, panels ?: panels(dir, page), right, if (tall > 0) tall else tall(dir, page))
    }
    /** Whether loose words are only part of the drawing: a noise, or a sign that nobody has to read. */
    private fun painted(t: String, sure: Float, lang: String?, eyes: Boolean): Boolean { val l = Regex("[\\p{L}']+").findAll(t.lowercase()).map { it.value }.toList(); if (l.size < 2 && t.none { it.code > 0x2E80 }) return true; if (sure < .5f) return true; if (!eyes || lang != null && lang != "en" || l.isEmpty()) return false; val c = common(context); val long = l.filter { it.length > 2 }; return long.isEmpty() || long.count { it in c } < long.size * .5f }
    private fun upright(t: String, r: RectF): Boolean { val far = t.count { it.code in 0x3040..0x9FFF }; if (far * 2 < t.count { it.isLetter() }) return false; val kana = t.any { it.code in 0x3040..0x30FF }; return if (kana) r.width() < r.height() * 2.2f else r.height() > r.width() * 1.6f }
    private fun by(page: Int) = load(dir, page)?.second
    private fun turned(page: Int) = turned(dir, page, right)

    // ---- with the reader's own key, an AI goes over what the device saw ----
    private fun better(ai: Ai, page: Int, lang: String): List<Bubble>? = try {
        val began = android.os.SystemClock.elapsedRealtime(); val l = look(page, lang, false); val o = java.io.ByteArrayOutputStream(); val spoken = l.filter { it.who > NOISE }
        synchronized(sight) { if (shut) null else print.picture(page, 2000) }?.let { b -> val s = min(1f, 2000f / max(b.width, b.height)); val small = Panels.shrink(b, (b.width * s).roundToInt(), (b.height * s).roundToInt()); small.compress(Bitmap.CompressFormat.JPEG, 84, o); if (small !== b) small.recycle(); b.recycle() }
        val before = if (page > 0) load(dir, page - 1)?.first?.filter { it.who >= UNSEEN }?.takeLast(3)?.map { x -> (cast.roles.firstOrNull { it.id == cast.now(x.who) }?.name?.ifEmpty { null } ?: if (x.who == NARRATOR) "caption" else "someone") to x.text }.orEmpty() else emptyList()
        if (o.size() == 0) null else hear(ai.see(o.toByteArray(), ask(spoken, lang, right, cast.roles.filter { it.name.isNotEmpty() }.sortedByDescending { it.page }.take(24).map { r -> r.name + listOf(r.look, r.age).filter { it.isNotEmpty() }.joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" } }, before)), spoken, cast, page)?.let { t ->
            if (t.right != null && t.right != right) { right = t.right; turned?.invoke(right) }
            val all = t.l + (t.noises ?: l.filter { it.who == NOISE }); cast.save(); synchronized(sight) { val j = JSONObject(at(dir, page).readText()); val n = j.optJSONArray("panels")?.length() ?: 1; if (t.bed != null) j.put("beds", JSONArray(List(max(1, n)) { t.bed })); j.put("by", AI).put("rtl", right).put("bubbles", write(all)); at(dir, page).writeText(j.toString()) }
            Ai.told?.invoke(null); val ms = android.os.SystemClock.elapsedRealtime() - began; app.bookworm.data.Journal.note("The AI went over page ${page + 1} in ${ms / 1000} s: ${t.missed} balloons the device had missed"); if (app.bookworm.data.Learn.ai) teach(ai, page, spoken, t, ms, lang); all }
    } catch (e: AiTrouble) { if (!shut) { if (e.later) Ai.hold(e); Ai.told?.invoke(e) }; null } catch (_: java.io.IOException) { null } catch (_: org.json.JSONException) { null }

    /** What the AI did better, for a later version to do by itself: places, order and kinds, and single words. No sentence and no picture. */
    private fun teach(ai: Ai, page: Int, mine: List<Bubble>, t: Told, ms: Long, lang: String) {
        fun kind(w: Int) = when { w == NARRATOR -> "c"; w == SIGN -> "s"; w == UNSEEN -> "u"; else -> "p" }
        fun pc(r: RectF) = JSONArray(listOf(r.left, r.top, r.right, r.bottom).map { (it * 100).roundToInt() })
        val order = t.l.map { b -> mine.indexOfFirst { it.box == b.box } }; val j = try { JSONObject(at(dir, page).readText()) } catch (_: Exception) { return }
        app.bookworm.data.Learn.note("ai", "comic", ms, "from" to ai.maker.name, "lang" to lang, "rtl" to right, "tall" to j.optDouble("tall"), "panels" to JSONArray(panels(dir, page).orEmpty().map(::pc)), "boxes" to JSONArray(t.l.map { pc(it.box) }), "order" to JSONArray(order), "missed" to t.missed,
            "kinds" to JSONArray(t.l.mapIndexed { i, b -> (order[i].takeIf { it >= 0 }?.let { kind(mine[it].who) } ?: "-") + kind(b.who) }), "who" to JSONArray(t.l.mapIndexed { i, b -> JSONArray(listOf(order[i].takeIf { it >= 0 }?.let { cast.now(mine[it].who) }, cast.now(b.who))) }),
            "words" to JSONArray(app.bookworm.data.Learn.words(order.filter { it >= 0 }.flatMap { mine[it].text.split(Regex("\\s+")) }, t.l.filterIndexed { i, _ -> order[i] >= 0 }.flatMap { it.text.split(Regex("\\s+")) }).map { JSONArray(it) }), "noises" to JSONArray(t.painted.map { JSONArray(listOf(it.first.take(24), it.second)) }))
    }

    private fun save(page: Int, l: List<Bubble>, by: String, panels: List<RectF>, tall: Float, beds: List<String>, places: FloatArray?) = try { dir.mkdirs(); at(dir, page).writeText(JSONObject().put("by", by).put("rtl", right).put("tall", tall.toDouble()).put("beds", JSONArray(beds)).put("places", JSONArray(places?.map { it.toDouble() }.orEmpty())).put("panels", JSONArray(panels.map(::put))).put("bubbles", write(l)).toString()) } catch (_: java.io.IOException) {}
    override fun close() { shut = true; if (scout.isInitialized()) scout.value.shutdownNow(); if (clerk.isInitialized()) clerk.value.shutdownNow(); synchronized(sight) { print.close(); eye?.close(); eye = null } }

    companion object {
        val FILES = listOf("finder.onnx", "eye.onnx", "pen.onnx", "letters.txt", "heads.onnx", "faces.onnx", "woman.bin"); private const val AI = "ai"; private const val EYE = "eye4"; private val POINTER = Regex("(?i)^\\W*read this way\\W*$")
        private fun at(dir: File, page: Int) = File(dir, "comic-$page.json")
        private fun write(l: List<Bubble>) = JSONArray(l.map { JSONObject().put("text", it.text).put("box", put(it.box)).put("who", it.who).put("lines", JSONArray(it.lines.map(::put))) })
        private fun put(r: RectF) = JSONArray(listOf(r.left.toDouble(), r.top.toDouble(), r.right.toDouble(), r.bottom.toDouble()))
        private fun box(a: JSONArray) = RectF(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat())
        private fun load(dir: File, page: Int): Pair<List<Bubble>, String>? { val f = at(dir, page); if (!f.isFile) return null; return try { val o = JSONObject(f.readText()); val a = o.getJSONArray("bubbles"); (0 until a.length()).map { a.getJSONObject(it).let { b -> Bubble(b.getString("text"), box(b.getJSONArray("box")), b.getInt("who"), b.optJSONArray("lines")?.let { a2 -> (0 until a2.length()).map { box(a2.getJSONArray(it)) } }.orEmpty()) } } to o.getString("by") } catch (_: Exception) { null } }
        private fun panels(dir: File, page: Int): List<RectF>? = try { JSONObject(at(dir, page).readText()).getJSONArray("panels").let { a -> (0 until a.length()).map { box(a.getJSONArray(it)) } } } catch (_: Exception) { null }
        @Volatile private var words: Set<String>? = null
        /** The common words of English, against which unsure letters are held. */
        private fun common(c: Context): Set<String> = words ?: java.util.zip.GZIPInputStream(c.assets.open("voice/english.bin")).bufferedReader().useLines { it.toHashSet() }.also { words = it }
        fun join(l: List<Bubble>) = l.joinToString("\n") { it.text }
        private fun spot(l: List<Bubble>, at: Int): Bubble? { var x = 0; for (b in l) { if (at < x + b.text.length + 1) return b; x += b.text.length + 1 }; return l.lastOrNull() }
        /** The balloons of a page that has been read before, in the order they were read in. */
        fun known(context: Context, book: Book, page: Int): List<Bubble>? { val dir = Cast.home(context, book); val (l, by) = load(dir, page) ?: return null; return (if (by == AI && !turned(dir, page, book.rtl)) l else row(l, panels(dir, page), book.rtl, tall(dir, page))).filter { it.who >= UNSEEN } }
        private fun tall(dir: File, page: Int) = try { JSONObject(at(dir, page).readText()).optDouble("tall", 1.5).toFloat() } catch (_: Exception) { 1.5f }
        /** The lines of [b] that hold its letters from [from] to [to]: long lines hold more of them. */
        fun covered(b: Bubble, from: Int, to: Int): List<RectF> {
            if (b.lines.isEmpty()) return listOf(b.box); fun long(r: RectF) = max(r.width(), r.height() * .7f)
            val all = b.lines.sumOf { long(it).toDouble() }.toFloat(); val n = b.text.length.coerceAtLeast(1); val a = from.coerceAtLeast(0) / n.toFloat() * all; val z = to.coerceAtMost(n) / n.toFloat() * all; var x = 0f
            val part = b.lines.map { r -> val s = long(r); val c = (min(z, x + s) - max(a, x)).coerceAtLeast(0f); x += s; c / s }; val most = part.max(); return b.lines.filterIndexed { i, _ -> part[i] >= min(.35f, most) }
        }
        /** Whether a page was read when the book still opened from its other side. */
        private fun turned(dir: File, page: Int, rtl: Boolean) = try { JSONObject(at(dir, page).readText()).optBoolean("rtl") != rtl } catch (_: Exception) { false }
        private fun home(p: List<RectF>, b: RectF) = p.indices.maxByOrNull { ComicEye.cover(p[it], b) * 1e3f - hypot(p[it].centerX() - b.centerX(), p[it].centerY() - b.centerY()) } ?: 0
        private fun row(l: List<Bubble>, panels: List<RectF>?, rtl: Boolean, tall: Float): List<Bubble> {
            val p = Panels.order(panels ?: listOf(RectF(0f, 0f, 1f, 1f)), rtl) { it }; val loud = l.filter { it.who <= SIGN }; val at = l.filter { it.who > SIGN }.groupBy { home(p, it.box) }
            return p.indices.flatMap { i -> Panels.talk(at[i].orEmpty(), rtl, tall, { it.box }) { it.text } } + loud
        }

        fun ask(l: List<Bubble>, lang: String, rtl: Boolean, met: List<String>, before: List<Pair<String, String>> = emptyList()) = "This is a page of a comic in ${java.util.Locale.forLanguageTag(lang).getDisplayLanguage(java.util.Locale.ENGLISH)}" + (if (rtl) ", read from right to left" else "") + ". It is going to be performed aloud: a narrator for the captions, a voice of their own for each character, and sounds for what can be heard in the pictures. An app on the device has already found these balloons and captions, with their places in percent of the page from the left and the top. It makes mistakes with words, order and kind, and it misses some:\n" +
            l.withIndex().joinToString("\n") { (i, b) -> "${i + 1}: left ${(b.box.left * 100).roundToInt()}, top ${(b.box.top * 100).roundToInt()}, right ${(b.box.right * 100).roundToInt()}, bottom ${(b.box.bottom * 100).roundToInt()}, perhaps: ${b.text.replace('\n', ' ')}" } +
            (if (before.isEmpty()) "" else "\nThe page before ended with: " + before.joinToString(" / ") { (n, t) -> "$n: ${t.replace('\n', ' ').take(160)}" }) +
            (if (met.isEmpty()) "" else "\nCharacters met so far: ${met.joinToString("; ")}. Use exactly these names for them.") +
            "\nLook at the whole page first: which way it is read, who is in each panel, and whose mouth each tail points to. Balloons joined to each other belong to one speaker. A white box and a dark box that answer each other are two voices, so give each a name. A person who is only described so far gets their real name as soon as it is known." +
            "\nAnswer only with one JSON object:" +
            "\n{\"direction\": \"ltr\" or \"rtl\", \"people\": [{\"name\": the name, \"before\": what they were called in the list above if that was only a description, else \"\", \"look\": a few words, \"age\": \"child\", \"young\", \"adult\" or \"old\"}]," +
            "\n\"items\": in the order they are read, one object for each number and for each balloon or caption that was missed: {\"n\": number, or 0 if it was missed, \"box\": [left, top, right, bottom] in percent, only if it was missed, \"text\": the exact words printed there, with words that were divided at the end of a line put together, \"kind\": \"speech\", \"thought\", \"caption\", \"place\" for the name of a place or a time, \"sound\" for a painted noise, or \"skip\" for page numbers, signatures, advertisements and what is no text, \"who\": the name of the speaker or a short description if the name is not known, \"sex\": \"f\", \"m\" or \"?\"}. For all but speech and thought leave \"who\" empty, unless a caption is a character's own voice." +
            "\n\"sounds\": painted noises and other things that would clearly be heard, at most 6: {\"text\": the painted letters or \"\", \"sound\": one of the names below, \"box\": [left, top, right, bottom] in percent}," +
            "\n\"place\": what is heard in the background of most of the page: one of ${Director.BED_NAMES.sorted().joinToString(", ")}; or \"\" for nothing}" +
            "\nNames of sounds: ${(Sounds.ALL - Director.BED_NAMES).sorted().joinToString(", ")}."

        /** What the AI made of a page. [noises] and [bed] are null when it said nothing about them; [painted] are the letters of noises and the sounds they stand for. */
        class Told(val l: List<Bubble>, val noises: List<Bubble>?, val bed: String?, val right: Boolean?, val missed: Int, val painted: List<Pair<String, String>>)

        /** What the AI said, put in the places of the balloons; null if it makes no sense. */
        fun answer(said: String, l: List<Bubble>, cast: Cast): List<Bubble>? = hear(said, l, cast)?.l
        fun hear(said: String, l: List<Bubble>, cast: Cast, page: Int = -9): Told? {
            val from = said.indexOfAny(charArrayOf('{', '[')); if (from < 0) return null; val o: JSONObject; val a: JSONArray
            try { if (said[from] == '{') { o = JSONObject(said.substring(from, said.lastIndexOf('}') + 1)); a = o.optJSONArray("items") ?: return null } else { o = JSONObject(); a = JSONArray(said.substring(from, said.lastIndexOf(']') + 1)) } } catch (_: Exception) { return null }
            fun box(j: JSONObject): RectF? = j.optJSONArray("box")?.takeIf { it.length() == 4 }?.let { b -> val v = FloatArray(4) { (b.optDouble(it, -1.0) / 100).toFloat() }; if (v.any { it.isNaN() || it < -.02f || it > 1.02f } || v[2] - v[0] < .008f || v[3] - v[1] < .005f) null else RectF(v[0].coerceIn(0f, 1f), v[1].coerceIn(0f, 1f), v[2].coerceIn(0f, 1f), v[3].coerceIn(0f, 1f)) }
            val out = ArrayList<Pair<Int, Bubble>>(); val seen = HashSet<Int>(); var missed = 0
            for (i in 0 until a.length()) { val j = a.optJSONObject(i) ?: continue; val n = j.optInt("n") - 1; val b = l.getOrNull(n); val kind = j.optString("kind"); val sound = kind == "sound" || kind == "skip"
                if (b == null) { // one the device had not seen; what lies on another it had seen is that one again
                    val r = box(j) ?: continue; if (sound || l.any { ComicEye.cover(it.box, r) > .5f * min(ComicEye.area(it.box), ComicEye.area(r)) } || out.any { ComicEye.cover(it.second.box, r) > .5f * ComicEye.area(r) }) continue; val t = Script2.tidy(j.optString("text")).take(600); if (t.none { it.isLetterOrDigit() } || missed >= 12) continue; missed++; out += -1 to Bubble(t, r, voice(j, kind, UNSEEN, cast, page)); continue }
                if (!seen.add(n)) continue; val t = Script2.tidy(j.optString("text")).take(600).ifBlank { b.text }; out += n to Bubble(t, b.box, if (kind == "skip" || sound && (b.who == SIGN || Noise.sound(t) != null)) SIGN else if (sound) NARRATOR else voice(j, kind, b.who, cast, page), b.lines) }
            // what it left out stays as the device read it, after the one it stood behind
            if (seen.size * 2 < l.size || out.isEmpty()) return null
            for (n in l.indices) if (n !in seen) { val at = out.indexOfFirst { it.first == n - 1 }; out.add(if (at >= 0) at + 1 else if (n == 0) 0 else out.size, n to l[n]) }
            o.optJSONArray("people")?.let { p -> for (i in 0 until min(30, p.length())) p.optJSONObject(i)?.let { cast.learn(it.optString("name").trim().take(40), it.optString("before").trim().take(40), it.optString("look").trim(), it.optString("age")) } }
            val painted = ArrayList<Pair<String, String>>(); val noises = o.optJSONArray("sounds")?.let { s -> (0 until min(8, s.length())).mapNotNull { i -> val j = s.optJSONObject(i) ?: return@mapNotNull null; val n = j.optString("sound"); if (n !in Sounds.ALL || n in Director.BED_NAMES) return@mapNotNull null; val r = box(j) ?: return@mapNotNull null; j.optString("text").trim().takeIf { it.isNotEmpty() }?.let { painted += it to n }; Bubble(n, r, NOISE) } }
            return Told(out.map { it.second }, noises, if (o.has("place")) o.optString("place").takeIf { it in Director.BED_NAMES } ?: "" else null, when (o.optString("direction")) { "rtl" -> true; "ltr" -> false; else -> null }, missed, painted)
        }
        private fun voice(j: JSONObject, kind: String, seen: Int, cast: Cast, page: Int): Int { val who = j.optString("who").trim().take(40); val nobody = who.isEmpty() || who == "?" || who.equals("unknown", true) || who.equals("narrator", true)
            return if (kind == "place" || kind == "caption" && nobody) NARRATOR else if (nobody) (if (seen >= 0) seen else UNSEEN) else cast.named(who, when (j.optString("sex")) { "f" -> true; "m" -> false; else -> null }, seen, page).id }
    }
}
