package app.bookworm

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.bookworm.ui.App
import app.bookworm.ui.Pictures

class BookwormApp : Application() { override fun onCreate() { super.onCreate(); app.bookworm.data.Journal.open(this) }
    val pictures by lazy { Pictures(this) } }

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(SystemBarStyle.auto(0, 0) { model.memory.settings.night }, SystemBarStyle.auto(0, 0) { model.memory.settings.night })
        if (state == null) take(intent)
        // phones and tablets with a fast screen often hold apps at 60 pictures a second unless they ask for more
        @Suppress("DEPRECATION") val screen: android.view.Display? = windowManager.defaultDisplay
        screen?.let { s -> s.supportedModes.filter { it.physicalWidth == s.mode.physicalWidth && it.physicalHeight == s.mode.physicalHeight }.maxByOrNull { it.refreshRate }?.let { best -> window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId } } }
        setContent { App(model, (application as BookwormApp).pictures, ::bars) }
    }

    /** The volume buttons turn the pages of an open book, if the reader wants that. */
    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
        val on = when (e.keyCode) { android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> true; android.view.KeyEvent.KEYCODE_VOLUME_UP -> false; else -> return super.dispatchKeyEvent(e) }
        if (e.action == android.view.KeyEvent.ACTION_DOWN) turned = if (e.repeatCount > 0) turned else model.leaf?.invoke(on) == true
        return turned || super.dispatchKeyEvent(e)
    }
    private var turned = false

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    /** Also when the reader comes back from Android's page where looking through the storage is allowed. */
    override fun onResume() { super.onResume(); model.gather() }
    override fun onStop() { super.onStop(); model.saveNow(); smooth() }

    // how smooth the screens are: of all pictures, how many came late, for each place in the app
    private val late = HashMap<String, IntArray>(); private var worst = 0L
    private val watch = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ -> val ms = m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000; val a = late.getOrPut(place) { IntArray(3) }; a[0]++; if (ms > 34) a[1]++; if (ms > 250) a[2]++; worst = maxOf(worst, ms) }
    private val place get() = if (model.stage) "narrator" else if (model.reading != null) "reader" else model.tab.name
    override fun onStart() { super.onStart(); if (app.bookworm.data.Learn.on) window.addOnFrameMetricsAvailableListener(watch, android.os.Handler(mainLooper)) }
    private fun smooth() { try { window.removeOnFrameMetricsAvailableListener(watch) } catch (_: IllegalArgumentException) {}
        for ((p, a) in late) if (a[0] > 120) app.bookworm.data.Learn.note("speed", "screen.$p", a[1] * 1000L / a[0], "frames" to a[0], "late" to a[1], "stuck" to a[2], "worst" to worst); late.clear(); worst = 0 }

    /** A book opened from the file manager or another app. */
    private fun take(i: Intent?) { if (i?.action == Intent.ACTION_VIEW) i.data?.let { uri: Uri -> model.import(listOf(uri)) } }

    private fun bars(reading: Boolean, dark: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run {
        isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        // the status bar is never shown; a swipe from the top edge brings it back for a moment
        hide(WindowInsetsCompat.Type.statusBars()); if (reading) hide(WindowInsetsCompat.Type.navigationBars()) else show(WindowInsetsCompat.Type.navigationBars())
    }
}
