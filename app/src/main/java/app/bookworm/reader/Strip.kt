package app.bookworm.reader

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import app.bookworm.ui.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A piece of a page, no taller than the screen can hold at once. */
private class Slice(val page: Int, val from: Float, val to: Float)

/** A comic as one long strip, page under page, the way webtoons are drawn. [at] is the page to show, [said] what is being read aloud. */
@Composable
internal fun Strip(pages: ComicPages, at: Int, width: Dp, height: Dp, said: List<Pair<Int, RectF>>, line: Int, follow: Boolean, dark: Boolean, onAt: (Int) -> Unit, onTap: () -> Unit) {
    val dens = LocalDensity.current; val w = minOf(width, 900.dp); val px = with(dens) { w.roundToPx() }; val shapes by produceState<List<Float>?>(null, pages) { value = withContext(Dispatchers.IO) { List(pages.count) { pages.shape(it) } } }
    val tall = shapes ?: return; val slices = remember(tall) { tall.flatMapIndexed { p, s -> val n = kotlin.math.ceil(s / 1.6f).toInt().coerceAtLeast(1); List(n) { Slice(p, it / n.toFloat(), (it + 1) / n.toFloat()) } } }
    val state = rememberLazyListState(slices.indexOfFirst { it.page == at }.coerceAtLeast(0)); val seen by rememberUpdatedState(onAt); val here by rememberUpdatedState(at); val tap by rememberUpdatedState(onTap); val colour = LocalLook.current.bar1
    // the page across the middle of the screen is the one that is being read
    fun mid(): Int { val i = state.layoutInfo; val y = (i.viewportStartOffset + i.viewportEndOffset) / 2; return (i.visibleItemsInfo.firstOrNull { y < it.offset + it.size } ?: i.visibleItemsInfo.lastOrNull())?.let { slices.getOrNull(it.index)?.page } ?: here }
    LaunchedEffect(state, slices) { snapshotFlow { mid() }.distinctUntilChanged().collect { if (state.isScrollInProgress && it != here) seen(it) } }
    LaunchedEffect(at, slices) { if (!state.isScrollInProgress && state.layoutInfo.visibleItemsInfo.none { slices.getOrNull(it.index)?.page == at }) state.scrollToItem(slices.indexOfFirst { it.page == at }.coerceAtLeast(0)) }
    LaunchedEffect(said, follow) { val (page, r) = said.firstOrNull() ?: return@LaunchedEffect; if (!follow) return@LaunchedEffect
        val i = slices.indexOfFirst { it.page == page && r.top < it.to }; if (i >= 0) state.animateScrollToItem(i, ((r.top - slices[i].from) * tall[page] * px - with(dens) { height.toPx() } * .3f).roundToInt()) }
    LazyColumn(Modifier.fillMaxSize().semantics { contentDescription = "All pages, one under another" }.pointerInput(Unit) { detectTapGestures { tap() } }, state, horizontalAlignment = Alignment.CenterHorizontally) {
        items(slices, { it.page * 1000 + (it.from * 999).roundToInt() }) { s ->
            val image by produceState<ImageBitmap?>(null, s, px) { value = withContext(Dispatchers.IO) { pages.piece(s.page, s.from, s.to, px) }?.asImageBitmap() }; val h = w * (tall[s.page] * (s.to - s.from))
            Canvas(Modifier.width(w).height(h)) { val y = -s.from * tall[s.page] * size.width
                image?.let { drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt() + 1)) } ?: drawRect(Color.Gray.copy(alpha = .12f)); if (dark) drawRect(Color.Black.copy(alpha = .18f))
                for ((i, q) in said.withIndex()) { val (p, r) = q; if (p == s.page && r.bottom > s.from && r.top < s.to) drawContext.canvas.run { save(); clipRect(0f, 0f, size.width, size.height); drawRoundRect(colour.copy(alpha = if (i == line) .40f else .13f), Offset(r.left * size.width, y + r.top * tall[p] * size.width), Size(r.width() * size.width, r.height() * tall[p] * size.width), CornerRadius(8.dp.toPx())); if (i == line) drawRoundRect(colour, Offset(r.left * size.width, y + r.top * tall[p] * size.width), Size(r.width() * size.width, r.height() * tall[p] * size.width), CornerRadius(8.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())); restore() } } }
        }
    }
}
