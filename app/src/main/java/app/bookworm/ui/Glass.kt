package app.bookworm.ui

import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil

/** What is behind the glass: a live recording of everything drawn with [backdrop], on top of what is [under] it. */
class Backdrop(val layer: GraphicsLayer, val under: Backdrop?) {
    var origin by mutableStateOf(Offset.Zero)
    /** Keeps a finished picture of what never changes, so that every pane in front of it only has to copy it. */
    fun keep() { layer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen }
    fun draw(s: DrawScope, at: Offset) { under?.draw(s, at); with(s) { translate(origin.x - at.x, origin.y - at.y) { drawLayer(layer) } } }
}

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberBackdrop(under: Backdrop? = null): Backdrop { val l = rememberGraphicsLayer(); return remember(l, under) { Backdrop(l, under) } }

fun Modifier.backdrop(b: Backdrop) = this
    .onGloballyPositioned { b.origin = it.positionInRoot() }
    .drawWithContent { b.layer.record { this@drawWithContent.drawContent() }; drawLayer(b.layer) }

/**
 * Clear glass with a rounded edge. Near the edge the surface curves away like a quarter circle, so what is behind it is
 * pulled in from further inside the pane, red, green and blue by slightly different amounts. Optics follow the design,
 * which follows github.com/ybouane/liquidglass (MIT).
 */
private const val PANE = """
uniform shader behind;
uniform float2 size;
uniform float pad;
uniform float radius;
uniform float depth;
uniform float push;
uniform float gleam;
uniform float2 lamp;

half4 main(float2 xy) {
    float2 p = xy - size * .5;
    float2 h = size * .5 - pad;
    float2 q = abs(p) - (h - radius);
    float inside = radius - length(max(q, 0.)) - min(max(q.x, q.y), 0.);
    float round = min(max(radius, depth), min(h.x, h.y));
    float2 o = max(abs(p) - (h - round), 0.);
    float l = length(o);
    float2 n = l > .001 ? o / l * sign(p) : float2(0.);
    float u = clamp(1. - inside / depth, 0., 1.);
    float m = 1. - sqrt(1. - u * u);
    float2 off = -n * m * depth * push;
    half4 c = behind.eval(xy + off * 1.11);
    c.r = behind.eval(xy + off).r;
    c.b = behind.eval(xy + off * 1.22).b;
    half grey = dot(c.rgb, half3(.213, .715, .072));
    c.rgb = clamp(mix(half3(grey), c.rgb, 1.4), 0., 1.);
    float facing = dot(n, lamp);
    c.rgb += half3(half(m * gleam * (max(0., facing) * .30 + max(0., -facing) * .20)));
    c.rgb *= half(1. - m * .10 * (1. - abs(facing)));
    return half4(clamp(c.rgb, 0., 1.), c.a);
}
"""

/** Hammered glass: a sheet of small uneven dimples, each one a lens that shows its own bent scrap of what is behind. */
private const val HAMMERED = """
uniform shader behind;
uniform float2 size;
uniform float cell;
uniform float2 lamp;
float2 rnd(float2 p) { return fract(sin(float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)))) * 43758.5453); }
half4 main(float2 xy) {
    float2 g = xy / float2(cell, cell * 1.38);
    float2 id = floor(g); float a = 9.; float b = 9.; float2 v = float2(0.);
    for (int j = -1; j < 2; j++) { for (int i = -1; i < 2; i++) {
        float2 c = id + float2(float(i), float(j)); float2 u = g - (c + .5 + (rnd(c) - .5) * .95); float d = dot(u, u);
        if (d < a) { b = a; a = d; v = u; } else if (d < b) { b = d; }
    } }
    float e = min(1., (sqrt(b) - sqrt(a)) / .16);
    float side = min(min(xy.x, size.x - xy.x), min(xy.y, size.y - xy.y));
    float2 f = clamp(v * 1.5, -1., 1.) * (.35 + .65 * e) * min(1., side / (cell * 1.7));
    half4 c = behind.eval(xy + f * cell * 1.77);
    c.rgb = mix(half3(dot(c.rgb, half3(.213, .715, .072))), c.rgb, 1.2);
    float light = dot(v, lamp);
    float hi = min(.85, pow(max(0., light * 1.55), 5.) * .95);
    float lo = max(0., -light - .18) * .42 + (1. - e) * .1;
    c.rgb = mix(c.rgb, half3(1.), half(hi)); c.rgb *= half(1. - lo);
    return c;
}
"""

/** Fluted glass: every rib is an upright lens, so each shows its own slice of what is behind, softened downwards. */
private const val FLUTED = """
uniform shader behind;
uniform float2 size;
uniform float cell;
uniform float2 lamp;
half4 main(float2 xy) {
    float u = fract(xy.x / cell) * 2. - 1.;
    float x = xy.x - u * abs(u) * cell * 1.35;
    half4 c = half4(0.);
    for (int i = -3; i < 4; i++) { c += behind.eval(float2(x, xy.y + float(i) * cell * .22)); }
    c /= 7.;
    c.rgb = mix(half3(dot(c.rgb, half3(.213, .715, .072))), c.rgb, 1.35);
    float s = sign(lamp.x) * u;
    float hi = pow(max(0., s), 7.) * .55 + pow(max(0., -s), 16.) * .30 + exp(-pow((s - .28) / .16, 2.)) * .12;
    float lo = smoothstep(.2, .85, -s) * .22;
    c.rgb = mix(c.rgb * half(1. - lo), half3(1.), half(hi * (.55 + .45 * (1. - xy.y / size.y))));
    return c;
}
"""

/** Liquid: soft blobs that touch run together; the surface is then lit like something round and wet. */
private const val LIQUID = """
uniform shader blob;
uniform float2 lamp;
uniform float reach;
half4 main(float2 xy) {
    half4 c = blob.eval(xy);
    float a = smoothstep(.36, .46, float(c.a));
    if (a <= 0.) { return half4(0.); }
    float2 g = float2(float(blob.eval(xy + float2(reach, 0.)).a - blob.eval(xy - float2(reach, 0.)).a), float(blob.eval(xy + float2(0., reach)).a - blob.eval(xy - float2(0., reach)).a));
    half3 col = c.rgb / max(c.a, half(.01));
    float3 n = normalize(float3(-g * 1.9, 1.));
    float3 h = normalize(float3(lamp * .8, 1.) + float3(0., 0., 1.));
    float spec = pow(max(0., dot(n, h)), 42.) * .75 * smoothstep(.02, .22, length(g));
    float3 h2 = normalize(float3(-lamp * 1.1, .8) + float3(0., 0., 1.));
    float back = pow(max(0., dot(n, h2)), 26.) * .4;
    float shade = max(0., dot(normalize(g + 1e-5), lamp)) * min(1., length(g) * 1.3) * .30;
    col = col * half(1. - shade) + half3(half(spec + back));
    return half4(clamp(col, 0., 1.) * half(a), half(a));
}
"""

@RequiresApi(33)
fun liquidEffect(blur: Float, lamp: Offset, reach: Float): RenderEffect {
    val s = RuntimeShader(LIQUID); s.setFloatUniform("lamp", lamp.x, lamp.y); s.setFloatUniform("reach", reach)
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(s, "blob"), RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL))
}

enum class Kind { Pane, Hammered, Fluted }

/** The direction the light comes from, as a unit vector on the screen. */
fun Light.lamp(): Offset = Offset(-.51f - x * .9f, -.86f + y * .5f).let { it / it.getDistance() }

/** One lens: records what is behind it and shows it bent. */
class Pane(private val layer: GraphicsLayer) {
    private var shader: Any? = null; private var key: Any? = null

    /** Draws the lens over [size], letting [pad] more show around it for outlines that move. */
    fun draw(s: DrawScope, back: Backdrop, at: Offset, size: Size, radius: Float, depth: Float, push: Float, blur: Float, lamp: Offset, kind: Kind = Kind.Pane, pad: Float = 0f, gleam: Float = 1f) = with(s) {
        val full = Size(size.width + pad * 2, size.height + pad * 2); val px = IntSize(ceil(full.width).toInt(), ceil(full.height).toInt()); if (px.width <= 0 || px.height <= 0) return@with
        val now = listOf(px, radius, depth, (push * 50).toInt(), blur, (lamp.x * 40).toInt(), (lamp.y * 40).toInt(), kind, (gleam * 50).toInt())
        if (now != key && Build.VERSION.SDK_INT >= 31) {
            key = now
            layer.renderEffect = (if (Build.VERSION.SDK_INT >= 33) effect(full, pad, radius, depth, push, blur, lamp, kind, gleam) else RenderEffect.createBlurEffect(9.dp.toPx(), 9.dp.toPx(), Shader.TileMode.CLAMP)).asComposeRenderEffect()
        }
        layer.record(size = px) { back.draw(this, at - Offset(pad, pad)) }
        translate(-pad, -pad) { drawLayer(layer) }
    }

    @RequiresApi(33)
    private fun DrawScope.effect(full: Size, pad: Float, radius: Float, depth: Float, push: Float, blur: Float, lamp: Offset, kind: Kind, gleam: Float): RenderEffect {
        val r = shader as? RuntimeShader ?: RuntimeShader(when (kind) { Kind.Pane -> PANE; Kind.Hammered -> HAMMERED; Kind.Fluted -> FLUTED }).also { shader = it }
        r.setFloatUniform("size", full.width, full.height); r.setFloatUniform("lamp", lamp.x, lamp.y)
        if (kind == Kind.Pane) { r.setFloatUniform("pad", pad); r.setFloatUniform("radius", radius); r.setFloatUniform("depth", depth.coerceAtLeast(1f)); r.setFloatUniform("push", push); r.setFloatUniform("gleam", gleam) } else r.setFloatUniform("cell", if (kind == Kind.Hammered) 13.dp.toPx() else 15.dp.toPx())
        val lens = RenderEffect.createRuntimeShaderEffect(r, "behind")
        return if (blur > .3f) RenderEffect.createChainEffect(lens, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)) else lens
    }
}

/** Lines laid over each other look as soft as a blur, and cost the graphics chip next to nothing. */
private val SOFT = listOf(25.dp, 20.dp, 15.5.dp, 11.dp, 7.dp)

/** Light catches a glass edge in a few places only; between them it thins out to nothing. The bright spots follow the lamp. */
class Rim {
    private var made = Size.Zero; private var night: Look? = null; private var shaders: List<SweepGradient> = emptyList(); private val m = Matrix()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun draw(s: DrawScope, path: Path, size: Size, look: Look, light: Light, strength: Float = 1f) = with(s) {
        if (made != size || night !== look) {
            made = size; night = look; val d = look.mix(Color(92, 100, 116), Color.Black)
            fun sweep(cx: Float, cy: Float, vararg stops: Pair<Float, Color>) = SweepGradient(size.width * cx, size.height * cy, stops.map { it.second.toArgb() }.toIntArray(), stops.map { it.first }.toFloatArray())
            fun w(a: Float) = Color.White.copy(alpha = a)
            fun k(a: Float) = d.copy(alpha = a)
            shaders = listOf(
                sweep(.54f, .52f, 0f to k(0f), .09f to k(.5f), .18f to k(.05f), .31f to k(0f), .43f to k(.28f), .52f to k(0f), .6f to k(0f), .69f to k(.55f), .78f to k(.08f), .9f to k(0f), 1f to k(0f)),
                sweep(.46f, .42f, 0f to w(.12f), .07f to w(1f), .13f to w(.5f), .21f to w(.03f), .3f to w(0f), .36f to w(.35f), .42f to w(.02f), .5f to w(.12f), .57f to w(.95f), .63f to w(.3f), .71f to w(0f), .83f to w(.03f), .9f to w(.45f), 1f to w(.12f)),
                sweep(.46f, .42f, 0f to w(0f), .08f to w(.6f), .19f to w(0f), .37f to Color(140, 235, 255).copy(alpha = .34f), .47f to w(0f), .57f to Color(255, 190, 150).copy(alpha = .55f), .68f to w(0f), .9f to w(.25f), 1f to w(0f)),
            )
        }
        val n = look.night; val bright = strength * look.edges * (1 - .52f * n); val haze = .17f * (1 - .62f * n); val turn = light.x * 46f + light.y * 20f; val c = drawContext.canvas.nativeCanvas; val p = path.asAndroidPath()
        fun stroke(i: Int, from: Float, width: Float, blur: Boolean) { val cx = size.width * if (i == 0) .54f else .46f; val cy = size.height * if (i == 0) .52f else .42f; m.setRotate(from - 90 + turn, cx, cy); m.postScale((size.width / size.height).coerceIn(.2f, 12f), 1f, cx, cy); shaders[i].setLocalMatrix(m); line.shader = shaders[i]; line.strokeWidth = width; line.alpha = (255 * bright * if (blur) haze else 1f).toInt().coerceIn(0, 255); c.drawPath(p, line) }
        clipPath(path) { for (w in SOFT) stroke(2, 288f, w.toPx(), true); stroke(0, 20f, 2.8.dp.toPx(), false); stroke(1, 288f, (3.2f - 1.2f * n).dp.toPx(), false) }
    }
}

/** Shadows that fall downwards and narrow under the thing that casts them, with the light it lets through in the middle. */
class Shade {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val filters = HashMap<Int, BlurMaskFilter>()
    fun cast(s: DrawScope, size: Size, radius: Float, color: Color, drop: Dp, blur: Dp, spread: Dp) = with(s) {
        val g = spread.toPx(); val y = drop.toPx(); val sigma = blur.toPx() / 2; p.color = color.toArgb(); p.maskFilter = filters.getOrPut(sigma.toInt()) { BlurMaskFilter(sigma.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL) }
        val r = (radius + g).coerceAtLeast(2f); if (size.width + 2 * g > 2 && size.height + 2 * g > 2) drawContext.canvas.nativeCanvas.drawRoundRect(-g, y - g, size.width + g, size.height + y + g, r, r, p)
    }
}

/** A piece of real glass behind this content. Android 13 and later bend light, 12 blurs it, older versions tint it. */
fun Modifier.glass(radius: Dp = 28.dp, tint: Color = Color.Unspecified, blur: Dp = 1.4.dp, depth: Dp = 74.dp, kind: Kind = Kind.Pane, shadow: Boolean = true, motion: Jelly? = null, rim: Float = 1f) = composed {
    val back = LocalBackdrop.current; val look = LocalLook.current; val light = LocalLight.current; val layer = rememberGraphicsLayer(); val pane = remember(layer) { Pane(layer) }; val edge = remember { Rim() }; val shade = remember { Shade() }
    var at by remember { mutableStateOf(Offset.Zero) }; val color = if (tint == Color.Unspecified) look.glass else tint
    onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        val r = radius.toPx().coerceAtMost(size.minDimension / 2); val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
        if (shadow) {
            val small = size.minDimension < 90.dp.toPx()
            shade.cast(this, size, r, look.shadow.copy(alpha = .62f), if (small) 11.dp else 20.dp, if (small) 18.dp else 36.dp, if (small) (-7).dp else (-16).dp)
            shade.cast(this, size, r, look.shadow.copy(alpha = .20f), 8.dp, 30.dp, (-8).dp)
        }
        if (look.plain) { drawRoundRect(look.panel, cornerRadius = CornerRadius(r)); return@drawBehind }
        val push = 1f + (motion?.let { abs(it.squash) * 1.1f } ?: 0f)
        clipPath(shape) {
            if (back != null && Build.VERSION.SDK_INT >= 31) { pane.draw(this, back, at, size, r, depth.toPx().coerceAtMost(size.minDimension / 2), push, blur.toPx(), light.lamp(), kind, gleam = look.gleam); drawRect(color) }
            else drawRect(color.copy(alpha = (color.alpha * 1.9f).coerceAtMost(.93f)))
            if (kind == Kind.Pane) sheen(light, look)
        }
        if (rim > 0) edge.draw(this, shape, size, look, light, rim)
    }
}

/** A solid panel with a soft shadow. */
fun Modifier.sheet(radius: Dp, tint: Color = Color.Unspecified, blur: Dp = 0.dp, depth: Dp = 0.dp) = composed {
    val look = LocalLook.current; val shade = remember { Shade() }
    drawBehind { val r = radius.toPx().coerceAtMost(size.minDimension / 2); shade.cast(this, size, r, look.fall, 10.dp, 30.dp, 0.dp); drawRoundRect(look.panel, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r)) }
}

/** The room reflected in a flat pane: bright at the corner by the lamp, clear in the middle. It slides as the lamp moves. */
fun DrawScope.sheen(light: Light, look: Look) {
    val k = (1 - .72f * look.night) * look.edges.coerceAtMost(1.2f); val d = light.x * .28f; fun w(a: Float) = Color.White.copy(alpha = a * k)
    drawRect(Brush.linearGradient(0f to w(.30f), .16f to w(.20f), .38f to w(.05f), .62f to w(.03f), 1f to w(.16f), start = Offset(size.width * d, 0f), end = Offset(size.width * (.75f + d), size.height + size.width * .3f)))
}

/** A plain soft shadow for things that are not glass. */
fun DrawScope.softShadow(radius: Float, color: Color, spread: Float, drop: Float, strength: Float) {
    val steps = 7
    for (i in 0 until steps) {
        val g = spread * (i / (steps - 1f)) - spread * .35f
        drawRoundRect(color.copy(alpha = strength / steps), Offset(-g, -g + drop), Size(size.width + g * 2, size.height + g * 2), CornerRadius((radius + g).coerceAtLeast(0f)))
    }
}
