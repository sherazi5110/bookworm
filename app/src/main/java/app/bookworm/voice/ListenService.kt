package app.bookworm.voice

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import app.bookworm.MainActivity
import app.bookworm.R

/** Keeps the narrator going with the screen off, with buttons on the lock screen, in the notifications and on headphones. */
class ListenService : Service() {
    private var session: MediaSession? = null; private var shown: String? = null; private var face: android.graphics.Bitmap? = null
    /** Without it the phone may fall asleep between two sentences while the screen is off. Held only while something is being read. */
    private val awake by lazy { getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "bookworm:reading").apply { setReferenceCounted(false) } }
    private fun stay(on: Boolean) = try { if (on) awake.acquire(6 * 60 * 60 * 1000L) else if (awake.isHeld) awake.release() else Unit } catch (_: RuntimeException) {}
    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate(); running = this
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Reading aloud", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        session = MediaSession(this, "Bookworm").apply {
            setCallback(object : MediaSession.Callback() { override fun onPlay() { Narrator.current?.resume() }; override fun onPause() { Narrator.current?.pause() }; override fun onStop() { Narrator.current?.stop() }; override fun onSkipToNext() { Narrator.current?.skip(1) }; override fun onSkipToPrevious() { Narrator.current?.skip(-1) } })
            isActive = true
        }
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) { "toggle" -> Narrator.current?.toggle(); "back" -> Narrator.current?.skip(-1); "on" -> Narrator.current?.skip(1); "stop" -> Narrator.current?.stop() }
        show(true); if (Narrator.current?.book == null) end(); return START_NOT_STICKY
    }

    private fun show(front: Boolean) {
        val n = Narrator.current; val b = n?.book; val on = n?.playing == true; stay(on)
        if (b != null && shown != b.look) { shown = b.look; face = b.coverPath?.let { BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = 2 }) }; session?.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, b.title).putString(MediaMetadata.METADATA_KEY_ARTIST, b.author).apply { face?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }.build()) }
        session?.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS).setState(if (on) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
        fun act(name: String, icon: Int, label: String) = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), label, PendingIntent.getService(this, name.hashCode(), Intent(this, ListenService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)).build()
        val note = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_listen).setContentTitle(b?.title ?: "Bookworm").setContentText(b?.author.orEmpty()).setLargeIcon(face).setOngoing(on).setShowWhen(false).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).setDeleteIntent(PendingIntent.getService(this, 9, Intent(this, ListenService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE))
            .addAction(act("back", android.R.drawable.ic_media_previous, "Last sentence")).addAction(act("toggle", if (on) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (on) "Pause" else "Read on")).addAction(act("on", android.R.drawable.ic_media_next, "Next sentence"))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2)).build()
        try { if (front || on) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else { stopForeground(STOP_FOREGROUND_DETACH); getSystemService(NotificationManager::class.java).notify(1, note) } } catch (_: RuntimeException) {}
        if (front && !on) stopForeground(STOP_FOREGROUND_DETACH)
    }
    private fun end() { stay(false); @Suppress("DEPRECATION") stopForeground(true); getSystemService(NotificationManager::class.java).cancel(1); stopSelf() }

    /** Swiped away from the list of apps: the reader wants silence. */
    override fun onTaskRemoved(i: Intent?) { Narrator.current?.stop(); end() }
    override fun onDestroy() { stay(false); running = null; session?.release(); session = null; super.onDestroy() }

    companion object {
        private const val CHANNEL = "listen"; private var running: ListenService? = null
        // Android may refuse if the app is not in front; the voice goes on all the same
        fun start(c: Context) { val r = running; if (r != null) r.show(true) else try { c.startForegroundService(Intent(c, ListenService::class.java)) } catch (_: RuntimeException) {} }
        fun update() { running?.show(false) }
        fun stop(c: Context) { running?.end() }
    }
}
