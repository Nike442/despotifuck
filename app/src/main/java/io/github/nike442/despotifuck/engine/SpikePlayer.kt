package io.github.nike442.despotifuck.engine

import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

data class PlayerSnapshot(
    val title: String,
    val artist: String,
    val artUri: String?,
    val playWhenReady: Boolean,
    val positionMs: Long,
    val durationMs: Long,
)

/**
 * Media3 face of the hidden web player. The playlist is always three items
 * [previous placeholder, current track, next placeholder] with the current one in the middle,
 * so the system shows working ⏮/⏭ buttons; seeking to a neighbour sends prev/next to the page.
 */
@UnstableApi
class SpikePlayer(looper: Looper, private val send: (String) -> Unit) : SimpleBasePlayer(looper) {

    private var snapshot = PlayerSnapshot("", "", null, false, 0, C.TIME_UNSET)

    private var artwork: ByteArray? = null

    fun onPageState(s: PageMessage.State) {
        snapshot = toPlayerSnapshot(s)
        invalidateState()
    }

    /** Cover art as encoded image bytes (shown on the lock screen, notification and Now Bar). */
    fun onArtwork(bytes: ByteArray?) {
        artwork = bytes
        invalidateState()
    }

    override fun getState(): State {
        val current = MediaItemData.Builder("current")
            .setMediaItem(MediaItem.Builder().setMediaId("current").build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(snapshot.title)
                    .setArtist(snapshot.artist)
                    .setArtworkUri(snapshot.artUri?.let(Uri::parse))
                    .apply { artwork?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
                    .build()
            )
            .setDurationUs(if (snapshot.durationMs == C.TIME_UNSET) C.TIME_UNSET else snapshot.durationMs * 1000)
            .setIsSeekable(false)
            .build()
        val placeholder = { id: String ->
            MediaItemData.Builder(id).setMediaItem(MediaItem.Builder().setMediaId(id).build()).build()
        }
        return State.Builder()
            .setAvailableCommands(
                Player.Commands.Builder().addAll(
                    COMMAND_PLAY_PAUSE,
                    COMMAND_SEEK_TO_NEXT,
                    COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    COMMAND_SEEK_TO_PREVIOUS,
                    COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    COMMAND_GET_CURRENT_MEDIA_ITEM,
                    COMMAND_GET_METADATA,
                    COMMAND_GET_TIMELINE,
                ).build()
            )
            .setPlaylist(listOf(placeholder("prev"), current, placeholder("next")))
            .setCurrentMediaItemIndex(1)
            .setPlaybackState(if (snapshot.title.isEmpty()) STATE_IDLE else STATE_READY)
            .setPlayWhenReady(snapshot.playWhenReady, PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setContentPositionMs(snapshot.positionMs)
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        send(if (playWhenReady) CMD_PLAY else CMD_PAUSE)
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when {
            seekCommand == COMMAND_SEEK_TO_NEXT || seekCommand == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM || mediaItemIndex == 2 ->
                send(CMD_NEXT)
            seekCommand == COMMAND_SEEK_TO_PREVIOUS || seekCommand == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM || mediaItemIndex == 0 ->
                send(CMD_PREV)
        }
        return Futures.immediateVoidFuture()
    }

    companion object {
        const val CMD_PLAY = """{"cmd":"play"}"""
        const val CMD_PAUSE = """{"cmd":"pause"}"""
        const val CMD_NEXT = """{"cmd":"next"}"""
        const val CMD_PREV = """{"cmd":"prev"}"""

        fun toPlayerSnapshot(s: PageMessage.State): PlayerSnapshot {
            val duration = if (s.durationMs > 0) s.durationMs else C.TIME_UNSET
            val position = s.positionMs.coerceAtLeast(0).let { if (duration != C.TIME_UNSET) it.coerceAtMost(duration) else it }
            return PlayerSnapshot(s.title, s.artist, s.artUrl, s.playing, position, duration)
        }
    }
}
