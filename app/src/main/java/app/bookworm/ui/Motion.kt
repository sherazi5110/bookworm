package app.bookworm.ui

import android.animation.ValueAnimator
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Runs springs only while something is moving, in small fixed steps so that they behave the same at 60 and 120 Hz. */
class Ticker(private val scope: CoroutineScope) {
    private var job: Job? = null
    /** Without movement, [rest] puts everything at once where it would have come to lie. */
    fun wake(step: (dt: Float) -> Unit, rest: () -> Unit, frame: () -> Boolean) {
        if (still || !ValueAnimator.areAnimatorsEnabled()) { job?.cancel(); rest(); return }
        if (job?.isActive == true) return
        job = scope.launch {
            var last = withFrameNanos { it }; var left = 0f; var busy = true
            while (busy) withFrameNanos { now -> left += ((now - last) / 1e9f).coerceAtMost(.05f); last = now; while (left > STEP) { step(STEP); left -= STEP }; busy = frame() }
        }
    }
    companion object { private const val STEP = 1 / 240f; /** Nothing wobbles. */ var still = false }
}

/** A soft body: it flattens under a finger, leans towards it, and rings like jelly when it is let go. */
@Stable
class Jelly(scope: CoroutineScope) {
    private val ticker = Ticker(scope); private var v = 0f; private var vx = 0f; private var vy = 0f; private var x = 0f; private var y = 0f; private var s = 0f; private var gx = 0f; private var gy = 0f
    var held by mutableStateOf(false); private set
    var squash by mutableFloatStateOf(0f); private set
    var lean by mutableStateOf(Offset.Zero); private set

    /** [at] runs from -1 to 1 across the body. */
    fun press(at: Offset) { held = true; gx = at.x; gy = at.y; v += 15f; go() }
    fun release() { held = false; gx = 0f; gy = 0f; v -= 9f; go() }
    fun kick(force: Float) { v += force; go() }

    private fun go() = ticker.wake({ dt ->
        v += (((if (held) .55f else 0f) - s) * 520f - v * 9f) * dt; s += v * dt
        vx += ((gx - x) * 420f - vx * 13f) * dt; x += vx * dt; vy += ((gy - y) * 420f - vy * 13f) * dt; y += vy * dt
    }, { s = 0f; x = 0f; y = 0f; v = 0f; vx = 0f; vy = 0f; squash = 0f; lean = Offset.Zero }) {
        val busy = held && abs(.55f - s) > .004f || !held && abs(s) > .004f || abs(v) > .05f || abs(vx) + abs(vy) > .05f || abs(gx - x) + abs(gy - y) > .01f
        if (!busy && !held) { s = 0f; x = 0f; y = 0f; v = 0f; vx = 0f; vy = 0f }
        squash = s; lean = Offset(x, y); busy
    }
}

@Composable fun rememberJelly(): Jelly { val scope = rememberCoroutineScope(); return remember { Jelly(scope) } }

/**
 * Waits as long as the finger is down. Compose's own wait gives up as soon as anything else uses the touch, and every button
 * does, so a press would let go at once. This one only gives up when a list starts to scroll under the finger.
 */
suspend fun AwaitPointerEventScope.untilLifted(id: PointerId) {
    while (true) { val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == id } ?: return; if (!c.pressed || c.isConsumed && c.positionChanged()) return }
}

/** Stops touches from reaching what lies behind, without turning the panel into one big button for screen readers. */
fun Modifier.solid() = this.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false).consume(); untilLifted(currentEvent.changes[0].id) } }

/** [amount] is how far it gives: small things about .13, wide ones less. */
fun Modifier.jelly(j: Jelly, amount: Float = .13f) = this.pointerInput(j) {
    awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial)
        j.press(Offset((d.position.x / size.width * 2 - 1).coerceIn(-1f, 1f), (d.position.y / size.height * 2 - 1).coerceIn(-1f, 1f)))
        try { untilLifted(d.id) } finally { j.release() }
    }
}.wobble(j, amount)

/** The movement alone, for things that are not pressed themselves. */
fun Modifier.wobble(j: Jelly, amount: Float) = this.graphicsLayer {
    scaleX = 1 + j.squash * amount; scaleY = 1 - j.squash * amount
    rotationY = j.lean.x * 60f * amount; rotationX = -j.lean.y * 60f * amount; cameraDistance = 9f
}

/** Icons give a little more than the button they are on. */
fun Modifier.jiggle(j: Jelly) = this.graphicsLayer { scaleX = 1 + j.squash * .34f; scaleY = 1 - j.squash * .34f; rotationZ = -j.squash * 15f }

/** Where the lamp is. It hangs above and to the left, and moves across the glass and the books as the device is tilted. */
@Stable
class Light {
    var x by mutableFloatStateOf(0f); var y by mutableFloatStateOf(0f)
    /** How many lists are moving. The light waits for them, so that nothing has to be lit afresh in the middle of a scroll. */
    var moving = 0
}

/** Holds the light still while [state] scrolls. */
@Composable
fun Steady(state: androidx.compose.foundation.gestures.ScrollableState) {
    val light = LocalLight.current
    LaunchedEffect(state) { var on = false; try { snapshotFlow { state.isScrollInProgress }.collect { if (it != on) { on = it; light.moving += if (it) 1 else -1 } } } finally { if (on) light.moving-- } }
}

val LocalLight = staticCompositionLocalOf { Light() }

@Composable
fun rememberLight(): Light {
    val light = remember { Light() }; val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        val sensors = context.getSystemService(SensorManager::class.java) ?: return@LaunchedEffect; val gravity = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return@LaunchedEffect
        if (!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val ear = object : SensorEventListener {
                var ready = false; var rx = 0f; var ry = 0f; var sx = 0f; var sy = 0f
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
                override fun onSensorChanged(e: SensorEvent) {
                    val a = e.values[0] / 9.81f; val b = e.values[1] / 9.81f; if (!ready) { rx = a; ry = b; sx = a; sy = b; ready = true }
                    // the way the device is usually held becomes the middle again after a few seconds
                    rx += (a - rx) * .006f; ry += (b - ry) * .006f; sx += (a - sx) * .18f; sy += (b - sy) * .18f
                    val x = ((sx - rx) * 2.2f).coerceIn(-1f, 1f); val y = ((sy - ry) * 2.2f).coerceIn(-1f, 1f)
                    if (light.moving > 0) return
                    if (abs(x - light.x) > .035f) light.x = x; if (abs(y - light.y) > .035f) light.y = y
                }
            }
            sensors.registerListener(ear, gravity, SensorManager.SENSOR_DELAY_UI)
            try { awaitCancellation() } finally { sensors.unregisterListener(ear) }
        }
    }
    return light
}
