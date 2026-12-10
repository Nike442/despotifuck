package io.github.nike442.despotifuck.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import io.github.nike442.despotifuck.OpenRequest
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.nike442.despotifuck.MainActivity
import io.github.nike442.despotifuck.R

/**
 * Android 16 "Live Update" (promoted ongoing notification). One UI 8 shows it as the status-bar chip
 * next to the clock and in the Now Bar. The media card itself (MediaStyle) can't be promoted, so this is
 * a second, silent notification that only exists while music plays.
 */
class LiveChip(private val context: Context, private val onLog: (String) -> Unit = {}) {
    private var reported = false
    private val nm = context.getSystemService(NotificationManager::class.java)
    private var shown: String? = null

    init {
        if (Build.VERSION.SDK_INT >= 36) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Now playing chip", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Song name next to the clock while music plays"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
            )
        }
    }

    /** null on Android < 16; otherwise whether the system currently allows our chip. */
    fun canPromote(): Boolean? = if (Build.VERSION.SDK_INT >= 36) nm.canPostPromotedNotifications() else null

    /**
     * Shows/refreshes the chip. [progress] is 0..1000 of the current track (null = unknown).
     * Same track + same progress bucket = no re-post, so calling this often is cheap.
     */
    fun update(title: String, artist: String, playing: Boolean, progress: Int?) {
        if (Build.VERSION.SDK_INT < 36) return
        if (!playing || title.isEmpty()) {
            if (shown != null) nm.cancel(ID)
            shown = null
            return
        }
        val key = "$title|$artist|${progress?.div(20)}"
        if (key == shown) return
        shown = key
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(OpenRequest.EXTRA, OpenRequest.NOW_PLAYING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(artist)
            .setShortCriticalText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setContentIntent(open)
            .setStyle(
                // Progress style is what One UI turns into the full pill (name + progress ring) next to the clock.
                Notification.ProgressStyle()
                    .addProgressSegment(Notification.ProgressStyle.Segment(PROGRESS_MAX))
                    .setProgress(progress ?: 0)
                    .setProgressIndeterminate(progress == null)
            )
            .build()
        nm.notify(ID, notification)
        if (!reported) {
            reported = true
            val posted = nm.activeNotifications.firstOrNull { it.id == ID }?.notification
            onLog(
                "diag: chip promotable=${notification.hasPromotableCharacteristics()} " +
                    "promoted=${posted?.let { it.flags and Notification.FLAG_PROMOTED_ONGOING != 0 }} " +
                    "canPost=${nm.canPostPromotedNotifications()}"
            )
        }
    }

    fun clear() {
        if (Build.VERSION.SDK_INT >= 36) nm.cancel(ID)
        shown = null
    }

    companion object {
        private const val CHANNEL = "now_playing_chip"
        private const val ID = 4242
        const val PROGRESS_MAX = 1000
    }
}
