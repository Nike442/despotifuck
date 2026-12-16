package io.github.nike442.despotifuck.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import io.github.nike442.despotifuck.OpenRequest
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.ServiceCompat
import io.github.nike442.despotifuck.MainActivity
import io.github.nike442.despotifuck.R

/**
 * Android's own media session (android.media.session, the kind the official Spotify app uses) plus its
 * notification card. The Galaxy Watch, lock screen, Now Bar, notification and earbuds all control playback
 * through it. The Media3 session we had before showed our song on the watch, but the watch's presses never arrived.
 */
class SystemMediaSession(
    private val service: Service,
    private val onCommand: (command: String, from: String) -> Unit,
    private val onLog: (String) -> Unit,
) {
    private val nm = service.getSystemService(NotificationManager::class.java)
    private val session = MediaSession(service, "DeSpotiFUCK")
    private val openApp = PendingIntent.getActivity(
        service,
        0,
        Intent(service, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(OpenRequest.EXTRA, OpenRequest.NOW_PLAYING),
        // UPDATE_CURRENT: an older PendingIntent without the extra would otherwise be reused
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    private var media = MediaState()
    private val toggle = PlayPauseToggle()
    private var art: Bitmap? = null
    private var metadataKey: List<Any?>? = null
    private var cardKey: List<Any?>? = null
    private var foreground = false
    private val hold = ForegroundHold()
    private val main = Handler(Looper.getMainLooper())
    private val holdEnds = Runnable { refreshCard() }
    private var released = false

    private val callback = object : MediaSession.Callback() {
        override fun onPlay() = command(PlayerCommand.PLAY)
        override fun onPause() = command(PlayerCommand.PAUSE)
        override fun onStop() = command(PlayerCommand.PAUSE)
        override fun onSkipToNext() = command(PlayerCommand.NEXT)
        override fun onSkipToPrevious() = command(PlayerCommand.PREV)

        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val key = if (Build.VERSION.SDK_INT >= 33) {
                mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION")
                mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            }
            onLog("diag: media button ${key?.let { KeyEvent.keyCodeToString(it.keyCode) }} action=${key?.action} from ${caller()}")
            if (key?.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                // decided here: Android would flip the last reported state, which lags behind quick presses
                if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) {
                    command(toggle.press(SystemClock.elapsedRealtime(), media.playing))
                }
                return true
            }
            return super.onMediaButtonEvent(mediaButtonIntent) // turns the key into onPlay/onPause/onSkipTo…
        }
    }

    init {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Now playing", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }
        )
        session.setCallback(callback, Handler(Looper.getMainLooper()))
        session.setSessionActivity(openApp)
        update(MediaState())
        session.isActive = true
    }

    fun update(m: MediaState) {
        if (m.title != media.title || m.artist != media.artist) art = null // new song: no old cover until its own arrives
        media = m
        val p = SystemMediaState.playback(m)
        session.setPlaybackState(
            PlaybackState.Builder()
                .setState(p.state, p.positionMs, p.speed, SystemClock.elapsedRealtime())
                .setActions(p.actions)
                .build()
        )
        refreshMetadata()
        refreshCard()
    }

    fun setArtwork(bitmap: Bitmap?) {
        art = bitmap
        refreshMetadata()
        refreshCard()
    }

    /** No song any more (Log out): the card, the Now Bar and the watch show nothing. */
    fun clear() {
        art = null
        update(MediaState())
    }

    fun release() {
        released = true
        main.removeCallbacks(holdEnds)
        session.isActive = false
        session.release()
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        nm.cancel(NOTIFICATION_ID)
    }

    private fun command(cmd: String) = onCommand(cmd, caller())

    /** Which app sent the command, e.g. com.samsung.wearable.watch7plugin for the watch. */
    private fun caller(): String =
        if (Build.VERSION.SDK_INT >= 28) runCatching { session.currentControllerInfo.packageName }.getOrDefault("?") else "?"

    private fun refreshMetadata() {
        val m = media
        val duration = SystemMediaState.durationMs(m)
        val key = listOf(m.title, m.artist, m.album, duration, art)
        if (key == metadataKey) return
        metadataKey = key
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, m.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, m.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, m.album)
                .apply {
                    duration?.let { putLong(MediaMetadata.METADATA_KEY_DURATION, it) }
                    art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
                }
                .build()
        )
    }

    /** Re-posts the card only when something on it changes (position updates arrive often). */
    private fun refreshCard() {
        if (released) return // a late report from the engine must not bring the card back (review, 2026-12-15)
        val m = media
        val mode = SystemMediaState.card(m)
        val now = SystemClock.elapsedRealtime()
        val keep = hold.keep(mode, now)
        val key = listOf(mode, keep, m.title, m.artist, art)
        if (key == cardKey) return
        cardKey = key
        main.removeCallbacks(holdEnds)
        hold.releaseInMs(now)?.let { main.postDelayed(holdEnds, it) }
        when (mode) {
            CardMode.HIDDEN -> {
                ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
                foreground = false
                nm.cancel(NOTIFICATION_ID)
            }
            CardMode.PLAYING -> {
                val n = notification(m)
                if (foreground) nm.notify(NOTIFICATION_ID, n) else goForeground(n)
            }
            CardMode.PAUSED -> {
                // a pause stays in the foreground for a while (ForegroundHold): the blip between songs must not lose it
                if (foreground && !keep) {
                    ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_DETACH)
                    foreground = false
                }
                nm.notify(NOTIFICATION_ID, notification(m))
            }
        }
    }

    private fun goForeground(n: Notification) {
        try {
            ServiceCompat.startForeground(service, NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            foreground = true
        } catch (e: Exception) {
            // Android 12+ can refuse this while the app is in the background. Show the card anyway.
            onLog("diag: couldn't run in the foreground: ${e.javaClass.simpleName}")
            nm.notify(NOTIFICATION_ID, n)
        }
    }

    private fun notification(m: MediaState): Notification {
        val playPause = if (m.playing) {
            button(android.R.drawable.ic_media_pause, "Pause", SystemMediaState.BUTTON_PAUSE)
        } else {
            button(android.R.drawable.ic_media_play, "Play", SystemMediaState.BUTTON_PLAY)
        }
        return Notification.Builder(service, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_dsf)
            .setContentTitle(m.title)
            .setContentText(m.artist)
            .setLargeIcon(art)
            .setContentIntent(openApp)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .addAction(button(android.R.drawable.ic_media_previous, "Previous", SystemMediaState.BUTTON_PREV))
            .addAction(playPause)
            .addAction(button(android.R.drawable.ic_media_next, "Next", SystemMediaState.BUTTON_NEXT))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    /** Notification button; the press comes back to the service's onStartCommand with [action]. */
    private fun button(icon: Int, label: String, action: String): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource("android", icon),
            label,
            PendingIntent.getService(
                service,
                action.hashCode(),
                Intent(service, service.javaClass).setAction(action),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        ).build()

    companion object {
        // Same channel and id Media3 used, so the phone keeps treating it as the same "Now playing" card.
        private const val CHANNEL = "default_channel_id"
        private const val NOTIFICATION_ID = 1001
    }
}
