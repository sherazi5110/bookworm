package app.bookworm.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Loads the awards, and saves the reader's own data as one JSON file. */
class Store(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, "bookworm.json"))

    private fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }

    fun awards(): Awards = JSONObject(asset("awards.json")).let { root ->
        Awards(root.getJSONArray("sets").strings(), root.getJSONArray("awards").objects().mapIndexed { n, a ->
            Award(n, a.getInt("c"), a.getInt("v"), a.getString("big"), a.getString("small"), a.getString("how"), a.getString("again"), a.getString("wood"))
        })
    }

    fun load(): Memory = try {
        parse(JSONObject(String(file.readFully())))
    } catch (_: java.io.FileNotFoundException) {
        Memory()
    } catch (e: Exception) {
        Journal.trouble("The saved library could not be read", e)
        // never throw away someone's reading history: keep the unreadable file beside the new one
        file.baseFile.takeIf { it.exists() }?.copyTo(File(context.filesDir, "bookworm-unreadable-${System.currentTimeMillis()}.json"))
        Memory()
    }

    @Synchronized
    fun save(m: Memory) {
        val out = file.startWrite()
        try { out.write(json(m).toString().toByteArray()); file.finishWrite(out) } catch (e: java.io.IOException) { file.failWrite(out); Journal.trouble("Saving the library", e) }
    }

    companion object {
        fun settings(s: Settings): JSONObject = json(Memory(settings = s)).getJSONObject("settings")
        fun json(m: Memory) = JSONObject().apply {
            put("version", 1)
            put("settings", m.settings.run { JSONObject().put("night", night).put("type", type).put("single", single).put("ruler", ruler).put("gather", gather).put("darkPages", darkPages).put("textSize", textSize).put("sound", sound).put("awake", awake).put("resume", resume).put("daily", daily).putOpt("folder", folder).put("day", day).put("dark", dark).put("lookUp", lookUp).put("paper", paper).put("paperDark", paperDark).putOpt("ink", ink).putOpt("inkDark", inkDark).put("strong", strong.toDouble()).put("deep", deep.toDouble()).putOpt("glow", glow?.toDouble()).put("warm", warm.toDouble()).put("points", points).put("lead", lead.toDouble()).put("margin", margin.toDouble()).put("trim", trim).put("comic", comic).put("ai", ai).put("aiFrom", aiFrom).put("aiModel", aiModel).put("aiBase", aiBase).put("farBase", farBase).put("farModel", farModel).put("farVoice", farVoice).put("farStyle", farStyle).put("black", dim).putOpt("strip", strip).put("power", power.toDouble()).putOpt("dayOwn", dayOwn).putOpt("darkOwn", darkOwn).put("edges", edges.toDouble()).putOpt("second", second).put("blend", blend).put("hand", hand).put("plain", plain).put("sun", sun).put("spines", spines).put("hideDone", hideDone).put("quiet", quiet).put("contrast", contrast).put("calm", calm).put("hidden", hidden).put("keys", keys).put("sunset", sunset).put("plants", plants).put("sortBy", sortBy).put("goal", goal).put("menus", menus).put("accent", accent).put("today", today).put("unwon", unwon).put("tell", tell).put("met", met)
                .put("voices", JSONObject(voices)).put("pace", pace.toDouble()).put("rest", rest.toDouble()).put("music", music).put("level", level.toDouble()).put("bare", bare).put("skim", skim).put("skipBefore", skipBefore).put("recite", recite).put("sort", sort).put("mute", JSONArray(mute.sorted())).put("follow", follow).put("lit", lit).put("loud", loud.toDouble()).put("scenes", scenes).put("stir", stir.toDouble()).put("captions", with(captions) { JSONObject().put("on", on).put("words", words).put("motion", motion).put("size", size).put("font", font).put("color", color).put("spoken", spoken) }) })
            put("imported", JSONArray(m.imported.map { b ->
                JSONObject().put("id", b.id).put("title", b.title).put("author", b.author).put("genre", b.genre).put("color", b.color)
                    .put("format", b.format.name).put("pages", b.pages).put("w", b.widthMm).put("h", b.heightMm)
                    .put("rtl", b.rtl).put("cover", b.coverPath ?: "").put("file", b.filePath ?: "")
            }))
            put("position", JSONObject(m.position)); put("progress", JSONObject(m.progress.mapValues { it.value.toDouble() }))
            put("recent", JSONArray(m.recent))
            put("marks", JSONObject().apply { m.marks.forEach { (k, v) -> put(k, JSONArray(v)) } })
            put("days", JSONObject().apply { m.days.forEach { (k, d) -> put("$k", JSONArray(listOf(d.seconds, d.pages, if (d.early) 1 else 0, if (d.late) 1 else 0, d.notes, d.heard))) } })
            put("finished", JSONObject(m.finished)); put("earned", JSONObject(m.earned.mapKeys { "${it.key}" }))
            put("highlights", JSONObject().apply { m.highlights.forEach { (k, v) -> put(k, JSONArray(v.map { JSONArray(listOf(it.from, it.to, it.color, it.text, it.day)) })) } })
            put("visits", JSONArray(m.visits.map { JSONArray(listOf(it.book, it.title, it.start, it.seconds, it.pages)) })); put("words", JSONArray(m.words)); putOpt("open", m.open)
            put("tunes", JSONObject(m.tunes)); put("tongues", JSONObject(m.tongues)); put("heard", JSONObject(m.heard)); put("within", JSONObject(m.within)); put("skips", JSONObject().apply { m.skips.forEach { (k, l) -> put(k, JSONArray(l.flatMap { listOf(it.first, it.last) })) } }); put("facts", JSONObject().apply { m.facts.forEach { (k, f) -> put(k, f.json()) } }); put("order", JSONObject().apply { m.order.forEach { (k, v) -> put(k, JSONArray(v)) } })
            put("sides", JSONObject(m.sides)); put("strips", JSONObject(m.strips)); put("homes", JSONObject(m.homes)); put("found", JSONObject(m.found)); put("things", JSONObject().apply { m.things.forEach { (k, v) -> put(k, JSONArray(v.map { JSONArray(listOf(it.id, it.kind, it.at, it.lit, it.gap.toDouble())) })) } }); put("covers", JSONObject().apply { m.covers.forEach { (k, c) -> put(k, c.json()) } })
        }

        fun parse(o: JSONObject): Memory {
            val s = o.getJSONObject("settings")
            fun <T> map(name: String, f: (JSONObject, String) -> T) = o.getJSONObject(name).let { j -> j.keys().asSequence().associateWith { f(j, it) } }
            return Memory(
                Settings(s.getBoolean("night"), s.getBoolean("darkPages"), s.getInt("textSize"), s.getBoolean("sound"), s.optBoolean("awake", true), s.optBoolean("resume"), s.optBoolean("daily", true), if (s.has("folder")) s.getString("folder") else null, s.optInt("day"), s.optInt("dark"), s.optBoolean("black"), if (s.has("strip")) s.getInt("strip") else null, s.optDouble("power", 1.0).toFloat(), s.optInt("hand"), s.optBoolean("met"),
                    s.optJSONObject("voices")?.let { j -> j.keys().asSequence().associateWith(j::getString) }.orEmpty(), s.optDouble("pace", 1.0).toFloat(), s.optDouble("rest", 1.0).toFloat(), s.optString("music", "auto"), s.optDouble("level", .4).toFloat(), s.optBoolean("follow", true), s.optBoolean("lit", true), s.optDouble("loud", 1.0).toFloat(), s.optBoolean("scenes", true), s.optDouble("stir", .5).toFloat(), s.optJSONArray("mute")?.strings().orEmpty().toSet(), s.optJSONObject("captions")?.let { j -> Captions(j.optBoolean("on", true), j.optInt("words", 5), j.optString("motion", "Rise"), j.optInt("size", 1), j.optString("font"), j.optInt("color"), j.optBoolean("spoken", true)) } ?: Captions(), s.optBoolean("bare", true), s.optBoolean("skim", true), s.optBoolean("skipBefore"), s.optBoolean("recite", true), s.optBoolean("sort", true), lookUp = s.optBoolean("lookUp"), paper = s.optInt("paper"), paperDark = s.optInt("paperDark"), ink = if (s.has("ink")) s.getInt("ink") else null, inkDark = if (s.has("inkDark")) s.getInt("inkDark") else null, strong = s.optDouble("strong", .0).toFloat(), deep = s.optDouble("deep", .0).toFloat(), glow = if (s.has("glow")) s.getDouble("glow").toFloat() else null, warm = s.optDouble("warm", .0).toFloat(),
                    points = s.optInt("points"), lead = s.optDouble("lead", 1.0).toFloat(), margin = s.optDouble("margin", 1.0).toFloat(), trim = s.optBoolean("trim"), type = s.optInt("type").coerceIn(0, 2), single = s.optBoolean("single"), ruler = s.optBoolean("ruler"), gather = s.optBoolean("gather", true), comic = s.optInt("comic").coerceIn(0, 2), ai = s.optBoolean("ai"), aiFrom = s.optString("aiFrom", "Gemini"), aiModel = s.optString("aiModel"), aiBase = s.optString("aiBase"), farBase = s.optString("farBase"), farModel = s.optString("farModel"), farVoice = s.optString("farVoice"), farStyle = s.optBoolean("farStyle", true), dayOwn = if (s.has("dayOwn")) s.getInt("dayOwn") else null, darkOwn = if (s.has("darkOwn")) s.getInt("darkOwn") else null, edges = s.optDouble("edges", 1.0).toFloat(), second = if (s.has("second")) s.getInt("second") else null, blend = s.optInt("blend").coerceIn(0, 2),
                    accent = s.optInt("accent", if (s.optInt("day") < 0 && s.has("dayOwn")) -1 else 0), today = s.optBoolean("today", true), unwon = s.optBoolean("unwon", true), tell = s.optBoolean("tell", true), plain = s.optBoolean("plain"), sun = s.optBoolean("sun"), spines = s.optBoolean("spines"), hideDone = s.optBoolean("hideDone"), quiet = s.optBoolean("quiet"), contrast = s.optBoolean("contrast"), calm = s.optBoolean("calm"), hidden = s.optBoolean("hidden"), keys = s.optBoolean("keys"), sunset = s.optBoolean("sunset"), plants = s.optInt("plants"), sortBy = s.optInt("sortBy"), goal = s.optInt("goal"), menus = s.optInt("menus")),
                o.getJSONArray("imported").objects().map {
                    Book(it.getString("id"), it.getString("title"), it.getString("author"), it.getString("genre"), it.getInt("color"),
                        Format.valueOf(it.getString("format")), it.getInt("pages"), it.getInt("w"), it.getInt("h"),
                        coverPath = it.getString("cover").ifEmpty { null }, filePath = it.getString("file").ifEmpty { null }, rtl = it.optBoolean("rtl"))
                },
                map("position") { j, k -> j.getInt(k) }, map("progress") { j, k -> j.getDouble(k).toFloat() },
                o.getJSONArray("recent").strings(),
                map("marks") { j, k -> j.getJSONArray(k).let { a -> (0 until a.length()).map(a::getInt).toSet() } },
                map("days") { j, k -> j.getJSONArray(k).let { Day(it.getInt(0), it.getInt(1), it.getInt(2) == 1, it.getInt(3) == 1, it.getInt(4), it.optInt(5)) } }.mapKeys { it.key.toLong() },
                map("finished") { j, k -> j.getLong(k) }, map("earned") { j, k -> j.getLong(k) }.mapKeys { it.key.toInt() },
                if (o.has("covers")) map("covers") { j, k -> CoverStyle.parse(j.getJSONObject(k)) } else emptyMap(),
                if (o.has("highlights")) map("highlights") { j, k -> j.getJSONArray(k).let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { h -> Highlight(h.getInt(0), h.getInt(1), h.getInt(2), h.getString(3), h.getLong(4)) } } } } else emptyMap(),
                o.optJSONArray("visits")?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { v -> Visit(v.getString(0), v.getString(1), v.getLong(2), v.getInt(3), v.getInt(4)) } } }.orEmpty(),
                o.optJSONArray("words")?.strings().orEmpty(), if (o.has("sides")) map("sides") { j, k -> j.getBoolean(k) } else emptyMap(),
                if (o.has("homes")) map("homes") { j, k -> j.getString(k) } else emptyMap(), if (o.has("found")) map("found") { j, k -> j.getString(k) } else emptyMap(),
                if (o.has("things")) map("things") { j, k -> j.getJSONArray(k).let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { t -> Thing(t.getInt(0), t.getString(1), t.getInt(2), t.getBoolean(3), t.getDouble(4).toFloat()) } } } } else emptyMap(),
                if (o.has("tunes")) map("tunes") { j, k -> j.getString(k) } else emptyMap(), if (o.has("tongues")) map("tongues") { j, k -> j.getString(k) } else emptyMap(), if (o.has("heard")) map("heard") { j, k -> j.getInt(k) } else emptyMap(), if (o.has("within")) map("within") { j, k -> j.getInt(k) } else emptyMap(), if (o.has("order")) map("order") { j, k -> j.getJSONArray(k).let { a -> (0 until a.length()).map(a::getString) } } else emptyMap(), if (o.has("skips")) map("skips") { j, k -> j.getJSONArray(k).let { a -> (0 until a.length() / 2).map { a.getInt(it * 2)..a.getInt(it * 2 + 1) } } } else emptyMap(), if (o.has("facts")) map("facts") { j, k -> Facts.parse(j.getJSONObject(k)) } else emptyMap(), if (o.has("strips")) map("strips") { j, k -> j.getBoolean(k) } else emptyMap(), if (o.has("open")) o.getString("open") else null,
            )
        }
    }
}

fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
fun JSONArray.strings() = (0 until length()).map(::getString)
