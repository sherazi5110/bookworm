package app.bookworm.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.bookworm.AppModel

/** The first thing a new reader sees: hello, how the room should look, and how the shelves work. */
@Composable
fun Welcome(model: AppModel, wide: Boolean, W: Dp, H: Dp, top: Dp, bottom: Dp) {
    var step by rememberSaveable { mutableIntStateOf(0) }; val low = H < 520.dp; val end = { model.settings { it.copy(met = true) } }; val look = LocalLook.current; val back = LocalBackdrop.current
    BackHandler { if (step > 0) step-- else end() }
    val gather = rememberGather(model); val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) { end(); model.import(l) } }
    Column(Modifier.fillMaxSize().solid().padding(top = top, bottom = bottom), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(52.dp), Arrangement.End) { if (step < 2) Flat("Skip", Modifier.width(86.dp)) { end() } }
        AnimatedContent(step, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { val s = if (targetState > initialState) 1 else -1; (slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { it / 5 * s } + fadeIn(tween(320, 90))) togetherWith (slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { -it / 5 * s } + fadeOut(tween(200))) }, contentAlignment = Alignment.Center, label = "step") { n ->
            CompositionLocalProvider(LocalBackdrop provides back) {
                val text: @Composable (String, String) -> Unit = { t, w -> Heading(t, if (wide && !low) 46.sp else 34.sp, align = TextAlign.Center); Words(w, 18.sp, Modifier.widthIn(max = 460.dp), align = TextAlign.Center) }
                val column = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 8.dp)
                when (n) {
                    0 -> if (low) Row(Modifier.fillMaxSize().padding(horizontal = 40.dp), Arrangement.spacedBy(30.dp), Alignment.CenterVertically) { Still(Modifier.weight(1f), .8f); Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { text("Welcome to Bookworm", HELLO) } }
                    else Column(column, Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Still(Modifier.widthIn(max = 560.dp).fillMaxWidth(), if (wide) 1.5f else ((W.value - 44) / 340).coerceIn(.8f, 1.2f)); Spacer(Modifier.height(18.dp)); text("Welcome to Bookworm", HELLO) }
                    1 -> Column(column, Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        text("Make the room yours", "You can change all of this later in Settings.")
                        Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().sheet(32.dp, look.glass, 3.dp).padding(22.dp), Arrangement.spacedBy(12.dp)) { RoomChoices(model) }
                    }
                    else -> Column(column, Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        text("Fill your shelves", "Bookworm can find your EPUBs, Kindle books and comics by itself, if you allow it. PDF, Word and other files you choose yourself.")
                        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().sheet(32.dp, look.glass, 3.dp).padding(22.dp), Arrangement.spacedBy(16.dp)) {
                            for ((o, t, w) in listOf(Triple("mantel", "Tap a book", "It comes out of the shelf and turns to show its cover. Tap again to read."), Triple("fern", "Hold a book or an ornament", "Change its cover, move it, swap it or take it away. Hold and slide an ornament to stand it anywhere."), Triple("diya", "Tap a lamp or a candle", "It lights up. Tap again to put it out.")))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { val f = THINGS.getValue(o); val k = 58f / maxOf(f.w, f.h); Box(Modifier.size(60.dp), Alignment.Center) { Figure(f, 1f, Modifier.size((f.w * k).dp, (f.h * k).dp)) }; Column(Modifier.weight(1f)) { Words(t, 18.sp, weight = FontWeight.SemiBold); Words(w, 16.sp, color = look.soft) } }
                        }
                    }
                }
            }
        }
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp), Arrangement.spacedBy(if (low) 6.dp else 12.dp), Alignment.CenterHorizontally) {
            if (!low) Canvas(Modifier.size(64.dp, 8.dp).semantics { stateDescription = "Step ${step + 1} of 3" }) { for (i in 0..2) drawCircle(look.text.copy(alpha = if (i == step) 1f else .28f), 4.dp.toPx(), Offset((12 + i * 20).dp.toPx(), center.y)) }
            if (step < 2) MainButton(if (step == 0) "Start" else "Next", Modifier.fillMaxWidth()) { step++ } else if (low) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MainButton("Find my books", Modifier.weight(1.2f)) { end(); gather() }; GlassButton("Choose books", Modifier.weight(1.2f)) { pick.launch(arrayOf("*/*")) }; GlassButton("Later", Modifier.weight(1f)) { end() } }
            else { MainButton("Find books on this device", Modifier.fillMaxWidth(), Icons.search) { end(); gather() }; GlassButton("Choose books myself", Modifier.fillMaxWidth()) { pick.launch(arrayOf("*/*")) }; GlassButton("I'll do it later", Modifier.fillMaxWidth()) { end() } }
        }
    }
}

private const val HELLO = "Your own library, on glass shelves. Tap the lamp to light it."

/** A short shelf with a lamp that can be lit. */
@Composable
private fun Still(modifier: Modifier, S: Float) {
    val look = LocalLook.current; val light = LocalLight.current; val p = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }; val blurs = remember(S) { HashMap<Int, android.graphics.BlurMaskFilter>() }
    val lit = remember { mutableStateMapOf<String, Boolean>() }
    Box(modifier.height((205 * S).dp), Alignment.TopCenter) {
        Box(Modifier.requiredSize((340 * S).dp, (205 * S).dp)) {
            Canvas(Modifier.fillMaxSize()) { shelf(150f, S * density, look, light.x, p, blurs, 340f) }
            Brackets(150f, listOf(60f, 280f), S, false, { 0f }, Modifier.fillMaxSize())
            var x = 26f
            for (k in listOf("bonsai", "lamp", "candles")) {
                val o = THINGS.getValue(k); val s = .82f; val on by animateFloatAsState(if (lit[k] == true) 1f else 0f, tween(420), label = "lit")
                Box(Modifier.offset((x * S).dp, ((150 - o.h * s) * S).dp).size((o.w * s * S).dp, (o.h * s * S).dp).drawBehind { if (on > 0) lampLight(Offset(size.width * o.source.x, size.height * o.source.y), 150 * S * density, on, look, false) }.then(if (o.lights) Modifier.tap(o.name) { lit[k] = lit[k] != true }.semantics { stateDescription = if (lit[k] == true) "Lit" else "Off" } else Modifier)) { Figure(o, on, Modifier.fillMaxSize()) }
                x += o.w * s + 8
            }
            Brackets(150f, listOf(60f, 280f), S, true, { 0f }, Modifier.fillMaxSize())
        }
    }
}
