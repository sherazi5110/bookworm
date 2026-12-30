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

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    override fun onStop() { super.onStop(); model.saveNow() }

    /** A book opened from the file manager or another app. */
    private fun take(i: Intent?) { if (i?.action == Intent.ACTION_VIEW) i.data?.let { uri: Uri -> model.import(listOf(uri)) } }

    private fun bars(reading: Boolean, dark: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run {
        isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        // the status bar is never shown; a swipe from the top edge brings it back for a moment
        hide(WindowInsetsCompat.Type.statusBars()); if (reading) hide(WindowInsetsCompat.Type.navigationBars()) else show(WindowInsetsCompat.Type.navigationBars())
    }
}
