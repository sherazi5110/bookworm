package app.bookworm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bookworm.AppModel
import app.bookworm.R
import app.bookworm.Tab
import app.bookworm.reader.Reader
import kotlinx.coroutines.delay

@Composable
fun App(model: AppModel, pictures: Pictures, bars: (reading: Boolean, dark: Boolean) -> Unit) {
    val set = model.memory.settings; val night by animateFloatAsState(if (set.night) 1f else 0f, tween(520), label = "night")
    val reading = model.reading
    LaunchedEffect(reading != null, set.night, set.darkPages) { bars(reading != null, if (reading != null) set.darkPages else set.night) }
    val wall = rememberBackdrop().also { it.keep() }; val page = rememberBackdrop(); val pageBack = rememberBackdrop(); var covered by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalLook provides remember(night, set.day, set.dark, set.dayOwn, set.darkOwn, set.dim, set.strip, set.power, set.edges, set.second, set.blend) { Look(night, set.dayOwn?.takeIf { set.day < 0 }?.let { ownTint(androidx.compose.ui.graphics.Color(it), false) } ?: DAYS.getOrElse(set.day) { DAYS[0] }, set.darkOwn?.takeIf { set.dark < 0 }?.let { ownTint(androidx.compose.ui.graphics.Color(it), true) } ?: NIGHTS.getOrElse(set.dark) { NIGHTS[0] }, set.dim, set.strip?.let { androidx.compose.ui.graphics.Color(it) }, set.power, set.edges, set.second?.takeIf { set.blend > 0 }?.let { androidx.compose.ui.graphics.Color(it) }, set.blend == 2) }, LocalPictures provides pictures, LocalLight provides rememberLight()) {
        BoxWithConstraints(Modifier.fillMaxSize().background(LocalLook.current.solid)) {
            val wide = maxWidth >= 720.dp || maxWidth > maxHeight; val low = maxHeight < 520.dp; val tall = maxHeight > maxWidth
            val inset = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical).asPaddingValues(); val top = inset.calculateTopPadding(); val bottom = inset.calculateBottomPadding()
            val navRoom = bottom + if (wide) 8.dp else 92.dp; val W = maxWidth; val H = maxHeight
            Box(Modifier.fillMaxSize().drawWithContent { if (!covered) drawContent() }) {
                Box(Modifier.fillMaxSize().backdrop(page)) {
                    Box(Modifier.fillMaxSize().backdrop(wall)) {
                        Wall(LocalLook.current)
                    }
                    CompositionLocalProvider(LocalBackdrop provides wall) {
                        AnimatedContent(model.tab, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "tab") { t ->
                            when (t) {
                                Tab.Library -> Library(model, wide, low, W, H, if (wide) top + 78.dp else top, navRoom)
                                Tab.Awards -> AwardsScreen(model, wide, W, top, navRoom)
                                Tab.Add -> AddScreen(model, wide, W, top, navRoom)
                                Tab.Settings -> SettingsScreen(model, wide, if (wide) top + 78.dp else top, navRoom, wall)
                            }
                        }
                    }
                }
                CompositionLocalProvider(LocalBackdrop provides page) {
                    AnimatedVisibility(!model.asking, if (wide) Modifier.align(Alignment.TopCenter) else Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                        NavBar(model.tab, wide, Modifier.padding(top = if (wide) top + 10.dp else 30.dp, bottom = if (wide) 40.dp else bottom + 12.dp).padding(horizontal = 16.dp)) { model.tab = it }
                    }
                }
            }
            CompositionLocalProvider(LocalBackdrop provides page) { if (model.detail == null && model.editing == null && model.place == null) NowReading(model, Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).padding(bottom = bottom + if (wide) 14.dp else 92.dp)) }
            LaunchedEffect(model.narrator.problem) { model.narrator.problem?.let { model.message = it; model.narrator.problem = null } }
            BackHandler(model.tab != Tab.Library && reading == null) { model.tab = Tab.Library }

            // ---- one book and its cover editor fill the screen; an award opens over it ----
            val full = rememberBackdrop()
            // [under] means the next screen is opening over this one, or closing to show it: it stays put so that the library does not flash through
            val spot: @Composable (Boolean, Boolean, @Composable () -> Unit) -> Unit = { on, under, content ->
                AnimatedVisibility(on, enter = if (under) EnterTransition.None else fadeIn(tween(220)) + scaleIn(spring(1f, 500f), .95f), exit = if (under) fadeOut(tween(60, 260)) else fadeOut(tween(170)) + scaleOut(targetScale = .97f)) {
                    Box(Modifier.fillMaxSize().solid()) { Box(Modifier.fillMaxSize().backdrop(full)) { Wall(LocalLook.current) }; CompositionLocalProvider(LocalBackdrop provides full, content = content) }
                }
            }
            val edit = model.editing; var lastEdit by remember { mutableStateOf(edit) }; if (edit != null) lastEdit = edit; LaunchedEffect(edit, model.detail) { if (edit == null) { delay(400); lastEdit = null } }
            val shown = model.detail; var last by remember { mutableStateOf(shown?.id) }; if (shown != null) last = shown.id
            BackHandler(shown != null) { model.detail = null }
            spot(shown != null && model.editing == null, lastEdit != null && lastEdit?.id == last) { last?.let(model::book)?.let { b -> key(b.id) { BookPage(model, b, wide, W, H, top, bottom) { model.detail = null } } } }
            spot(edit != null, false) { lastEdit?.let { b -> key(b.id) { Studio(model, b, wide, W, H, top, bottom) } } }

            val place = model.place; var lastPlace by remember { mutableStateOf(place) }; if (place != null) lastPlace = place
            BackHandler(place != null) { model.place = null }
            spot(place != null && shown == null, false) { when (lastPlace) { app.bookworm.Place.History -> HistoryScreen(model, wide, top, bottom, full); null -> {} } }

            CompositionLocalProvider(LocalBackdrop provides page) {
                val award = model.openAward; var lastAward by remember { mutableStateOf(award) }; if (award != null) lastAward = award; val close = { model.openAward = null }
                BackHandler(award != null) { close() }
                AnimatedVisibility(award != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                    Box(Modifier.fillMaxSize().background(LocalLook.current.scrim).tap("Close", close).padding(top = top, bottom = bottom), Alignment.Center) { Box(Modifier.animateEnterExit(scaleIn(spring(1f, 500f), .8f), scaleOut(targetScale = .96f)), Alignment.Center) { lastAward?.let { AwardCard(model, it, close) } } }
                }
            }

            CompositionLocalProvider(LocalBackdrop provides page) {
                val held = model.held; var lastHeld by remember { mutableStateOf(held) }; if (held != null) lastHeld = held; val close = { model.held = null }
                BackHandler(held != null) { close() }
                AnimatedVisibility(held != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                    Box(Modifier.fillMaxSize().background(LocalLook.current.scrim.copy(alpha = .34f)).tap("Close", close).padding(top = top, bottom = bottom).padding(14.dp), Alignment.Center) { Box(Modifier.animateEnterExit(scaleIn(spring(1f, 500f), .9f), scaleOut(targetScale = .96f))) { lastHeld?.let { HeldCard(model, it, H - top - bottom - 28.dp, close) } } }
                }
            }

            CompositionLocalProvider(LocalBackdrop provides if (model.detail != null || model.editing != null) full else page) {
                val f = model.finding; var last by remember { mutableStateOf(f) }; if (f != null) last = f; val close = { model.finding = null }
                AnimatedVisibility(f != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                    Box(Modifier.fillMaxSize().background(LocalLook.current.scrim.copy(alpha = .34f)).tap("Close", close).imePadding().padding(top = top, bottom = bottom).padding(14.dp), Alignment.Center) { Box(Modifier.animateEnterExit(scaleIn(spring(1f, 500f), .9f), scaleOut(targetScale = .96f))) { last?.let { key(it) { FindCard(model, it, H - top - bottom - 28.dp, close) } } } }
                }
            }

            if (reading != null) key(reading.id) { DisposableEffect(Unit) { onDispose { covered = false } }; Reader(model, reading.copy(rtl = model.memory.sides[reading.id] ?: reading.rtl), W, H, WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(), 0.dp, pageBack) { covered = it } }

            // ---- the narrator's own screen ----
            val air = rememberBackdrop(); val teller = model.narrator; val staged = model.stage && teller.book?.let { model.book(it.id) ?: it }?.comic == false; var act by remember { mutableStateOf(teller.book) }; if (staged) act = teller.book
            LaunchedEffect(teller.book == null) { if (teller.book == null) model.stage = false }
            AnimatedVisibility(staged, enter = slideInVertically(spring(.9f, 260f)) { it } + fadeIn(tween(160)), exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(260, 60))) {
                act?.let { a -> val b = model.book(a.id) ?: a; key(b.id) { Stage(model, b, W, H, if (reading != null) WindowInsets.displayCutout.asPaddingValues().calculateTopPadding() else top, bottom, air, { model.stage = false }) { model.stage = false; if (model.reading?.id != b.id) model.openAt(b, model.memory.heard[b.id] ?: model.memory.position[b.id] ?: 0) } } }
            }

            var hello by remember { mutableStateOf(!set.met) }; LaunchedEffect(set.met) { if (set.met) { delay(600); hello = false } else hello = true }
            if (hello) spot(!set.met, false) { Welcome(model, wide, W, H, top, bottom) }

            Ask(set.met && !hello && !model.asked && reading == null, "Help improve Bookworm?", ASK, "Yes, help", full, "No, thanks", { model.share(false, false) }) { model.share(true, true) }

            // ---- short messages, and awards as they are won ----
            val won = model.won.firstOrNull(); val note = model.message
            LaunchedEffect(note) { if (note != null) { delay(4500); model.message = null } }
            LaunchedEffect(won) { if (won != null) { delay(3600); model.won = model.won.drop(1) } }
            CompositionLocalProvider(LocalLook provides if (reading != null && !staged) LocalLook.current.at(if (set.darkPages) 1f else 0f) else LocalLook.current, LocalBackdrop provides if (staged) air else if (reading != null) pageBack else if (model.detail != null || model.editing != null || model.place != null) full else page) {
                AnimatedVisibility(won != null || note != null, Modifier.align(Alignment.TopCenter).padding(top = top + if (wide) 84.dp else 14.dp).padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, slideInVertically(spring(.7f, 300f)) { -it * 2 } + fadeIn(), slideOutVertically { -it * 2 } + fadeOut()) {
                    Row(Modifier.widthIn(max = 460.dp).heightIn(min = 56.dp).sheet(30.dp, LocalLook.current.panel.copy(alpha = .62f), blur = 5.dp, depth = 24.dp).then(if (won != null) Modifier.tap("See this award") { val a = won.n; if (reading == null) { model.won = model.won.drop(1); model.openAward = a } } else Modifier).padding(horizontal = 22.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        if (won != null) { Trophy(won, true, 52.dp, null); Column { Words("New award", 15.sp); Words("${won.big} ${won.small}", 18.sp, weight = FontWeight.Bold) } }
                        else Words(note ?: "", 16.sp, weight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
