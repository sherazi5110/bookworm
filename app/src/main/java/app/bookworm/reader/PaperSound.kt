package app.bookworm.reader

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.Random
import kotlin.math.*

/** The sound of a page: thousands of tiny fibre clicks, louder the faster the paper moves, and a soft pat as it lands. */
class PaperSound {
    private var loop: AudioTrack? = null; private var pat: AudioTrack? = null
    @Volatile var on = true
        set(v) { field = v; if (!v) hush() }

    /** Slow; call it off the main thread. */
    fun prepare() {
        if (loop != null) return
        try { val s = rustle(); val p = pat(s); loop = track(s).apply { setLoopPoints(0, s.size, -1); setVolume(0f) }; pat = track(p) } catch (_: RuntimeException) { loop = null; pat = null }
    }

    private fun track(s: ShortArray) = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2).build().also { t -> if (t.write(s, 0, s.size) != s.size || t.state != AudioTrack.STATE_INITIALIZED) { t.release(); throw IllegalStateException("No audio") } }

    /** [speed] in dp a second. */
    fun move(speed: Float) = safely { val t = loop ?: return@safely; if (!on) return@safely; val k = min(1f, speed / 2600); t.setVolume(if (k < .015f) 0f else (.05f + .3f * k) * 2f); t.playbackRate = (RATE * (.9f + .25f * k)).toInt(); if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play() }
    fun hush() = safely { loop?.let { it.setVolume(0f); if (it.playState == AudioTrack.PLAYSTATE_PLAYING) it.pause() } }
    fun land(k: Float) = safely { hush(); val t = pat ?: return@safely; if (!on) return@safely; t.stop(); t.reloadStaticData(); t.setVolume(k); t.play() }
    /** Sound is a nicety: a phone that refuses it must never stop someone reading. */
    private inline fun safely(f: () -> Unit) { try { f() } catch (_: IllegalStateException) { loop = null; pat = null } }

    fun release() { loop?.release(); pat?.release(); loop = null; pat = null }

    companion object {
        const val RATE = 44100

        fun rustle(): ShortArray {
            val r = Random(7); val n = RATE * 2; val d = FloatArray(n); var slow = 0f
            for (i in 0 until n) { slow = slow * .995f + (r.nextFloat() * 2 - 1) * .1f; d[i] = (r.nextFloat() * 2 - 1) * .045f * (1 + slow) }
            repeat(1500) { val a = r.nextFloat().pow(3) * .9f; val l = RATE * (.0004f + r.nextFloat() * .0032f); val s = (r.nextFloat() * n).toInt(); for (i in 0 until (l * 4).toInt()) d[(s + i) % n] += (r.nextFloat() * 2 - 1) * a * exp(-i / l) }
            // only the dry, high part of the noise, with paper's own ring around 3.6 kHz
            val hp = Biquad.high(900f); val pk = Biquad.peak(3600f, 7f); repeat(2) { for (i in 0 until n) { val v = pk.run(hp.run(d[i])); if (it == 1) d[i] = v } }
            return ShortArray(n) { (d[it].coerceIn(-1f, 1f) * 32000).toInt().toShort() }
        }

        fun pat(s: ShortArray): ShortArray {
            val r = Random(3); var y = 0f
            return ShortArray(RATE / 5) { i -> val t = i.toFloat() / RATE; val f = 1500 * (240f / 1500).pow(min(1f, t / .14f)); val a = 1 - exp(-2 * PI.toFloat() * f / RATE); y += a * ((r.nextFloat() * 2 - 1) - y); (y * .9f * exp(-t * 26) * 32000 * min(1f, i / 60f)).toInt().toShort() }
        }
    }

    private class Biquad(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float) {
        private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f
        fun run(x: Float): Float { val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2; x2 = x1; x1 = x; y2 = y1; y1 = y; return y }
        companion object {
            fun high(f: Float): Biquad { val w = 2 * PI.toFloat() * f / RATE; val c = cos(w); val al = sin(w) / 1.414f; val a0 = 1 + al; return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - al) / a0) }
            fun peak(f: Float, db: Float): Biquad { val w = 2 * PI.toFloat() * f / RATE; val c = cos(w); val al = sin(w) / 2; val a = 10f.pow(db / 40); val a0 = 1 + al / a; return Biquad((1 + al * a) / a0, -2 * c / a0, (1 - al * a) / a0, -2 * c / a0, (1 - al / a) / a0) }
        }
    }
}
