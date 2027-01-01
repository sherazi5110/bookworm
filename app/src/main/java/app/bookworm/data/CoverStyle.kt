package app.bookworm.data

import org.json.JSONArray
import org.json.JSONObject

/** Something placed on a cover: an ornament, a sticker or a picture. [x] and [y] are its middle, 0 to 1 across the cover; [size] is its width. */
data class Extra(val kind: String, val x: Float = .5f, val y: Float = .6f, val size: Float = .4f, val turn: Float = 0f, val color: Int? = null)

/** What a reader has changed about a book's cover. Null means "as the book came". */
data class CoverStyle(
    val binding: String? = null, val grain: Float = 1f, val strength: Float = 1f, val wear: Float? = null,
    val color: Int? = null, val drawing: Boolean = true,
    val title: String? = null, val font: String? = null, val titleSize: Float = 1f, val titleY: Float = 0f, val ink: Int? = null, val showTitle: Boolean = true,
    val sideFont: String? = null, val sideSize: Float = 1f, val sideInk: Int? = null, val bands: String = "none",
    val corner: Int = -1, val cornerSize: Float = .17f,
    val extras: List<Extra> = emptyList(),
    val photo: String? = null, // a new picture for the front, instead of the one that came with the book
    val titleX: Float = .5f, val sideY: Float = .5f, // where the title stands across the cover, and along the spine
    val sideTop: String? = null, val sideLow: String? = null, val sideBack: String? = null, val sideArt: Float = 1f, val sideArtInk: Int? = null, // designs on the spine: above the title, below it and behind it
    val sideTitle: String? = null, val sideNote: String? = null, val sideWay: Int = 0, // the spine's own words ("" for none), a second line such as the author, and which way they run: 0 as the language does, 1 down, 2 up, 3 across
    val faceArt: String? = null, val faceBand: String? = null, val faceSize: Float = 1f, val faceInk: Int? = null, val faceDepth: Float = .4f, val tint: Float = 0f, // designs on the front: all over it, and in a band at its head and foot
) {
    /** Whether the title is lettered on the front. A picture usually has it already, so there it waits until the reader changes something about it. */
    fun titled(picture: Boolean) = showTitle && (!picture || title != null || font != null || ink != null || titleSize != 1f || titleX != .5f || titleY != 0f)

    fun json(): JSONObject = JSONObject().apply {
        put("tint", tint.toDouble())
        putOpt("sideTitle", sideTitle); putOpt("sideNote", sideNote); put("sideWay", sideWay); putOpt("faceArt", faceArt); putOpt("faceBand", faceBand); put("faceSize", faceSize.toDouble()); putOpt("faceInk", faceInk); put("faceDepth", faceDepth.toDouble())
        putOpt("photo", photo); put("titleX", titleX.toDouble()); put("sideY", sideY.toDouble()); putOpt("sideTop", sideTop); putOpt("sideLow", sideLow); putOpt("sideBack", sideBack); put("sideArt", sideArt.toDouble()); putOpt("sideArtInk", sideArtInk); putOpt("binding", binding); put("grain", grain.toDouble()); put("strength", strength.toDouble()); putOpt("wear", wear?.toDouble()); putOpt("color", color); put("drawing", drawing)
        putOpt("title", title); putOpt("font", font); put("titleSize", titleSize.toDouble()); put("titleY", titleY.toDouble()); putOpt("ink", ink); put("showTitle", showTitle)
        putOpt("sideFont", sideFont); put("sideSize", sideSize.toDouble()); putOpt("sideInk", sideInk); put("bands", bands); put("corner", corner); put("cornerSize", cornerSize.toDouble())
        put("extras", JSONArray(extras.map { e -> JSONObject().put("kind", e.kind).put("x", e.x.toDouble()).put("y", e.y.toDouble()).put("size", e.size.toDouble()).put("turn", e.turn.toDouble()).putOpt("color", e.color) }))
    }

    companion object {
        fun parse(o: JSONObject): CoverStyle {
            fun f(k: String, d: Float) = o.optDouble(k, d.toDouble()).toFloat();
            fun i(k: String) = if (o.has(k)) o.getInt(k) else null;
            fun s(k: String) = if (o.has(k)) o.getString(k) else null
            return CoverStyle(
                s("binding"), f("grain", 1f), f("strength", 1f), if (o.has("wear")) f("wear", 0f) else null, i("color"), o.optBoolean("drawing", true),
                s("title"), s("font"), f("titleSize", 1f), f("titleY", 0f), i("ink"), o.optBoolean("showTitle", true), s("sideFont"), f("sideSize", 1f), i("sideInk"), o.optString("bands", "none").let { if (it == "lines") "none" else it }  /* lines used to be on every spine */, o.optInt("corner", -1), f("cornerSize", .17f),
                (o.optJSONArray("extras") ?: JSONArray()).objects().map { e -> Extra(e.getString("kind"), e.getDouble("x").toFloat(), e.getDouble("y").toFloat(), e.getDouble("size").toFloat(), e.getDouble("turn").toFloat(), if (e.has("color")) e.getInt("color") else null) },
                s("photo"), f("titleX", .5f), f("sideY", .5f), s("sideTop"), s("sideLow"), s("sideBack"), f("sideArt", 1f), i("sideArtInk"),
                s("sideTitle"), s("sideNote"), o.optInt("sideWay", 0), s("faceArt"), s("faceBand"), f("faceSize", 1f), i("faceInk"), f("faceDepth", .4f), f("tint", 0f),
            )
        }
    }
}
