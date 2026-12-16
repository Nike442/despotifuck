package io.github.nike442.despotifuck.ui.nowplaying

import io.github.nike442.despotifuck.lyrics.Lyrics
import io.github.nike442.despotifuck.spotify.PlayerState
import io.github.nike442.despotifuck.spotify.Repeat
import io.github.nike442.despotifuck.spotify.TrackInfo
import kotlin.math.abs

/**
 * What the Now Playing screen knows beyond Gecko's title/artist/cover/position. Everything song-specific belongs to
 * [uri] (the exact Spotify id); answers that arrive for another song are dropped.
 */
data class NowPlayingState(
    val uri: String? = null,
    val info: TrackInfo? = null,
    val liked: Boolean? = null,
    val likeBusy: Boolean = false,
    val videoUrl: String? = null,
    val lyrics: Lyrics? = null,
    val player: PlayerState? = null,
    val inAd: Boolean = false,
    val message: String? = null,
    /** Gecko's title for the song it's playing. */
    val title: String = "",
) {
    /**
     * ♡, lyrics, the video and the details are drawn only for a song that isn't an ad and whose id is confirmed: the
     * id's own details carry the title Gecko is playing. A mismatch means the id belongs to another song.
     */
    val showsSongDetails: Boolean get() = !inAd && uri != null && info != null && info.title == title

    fun song(uri: String?): NowPlayingState =
        if (uri == this.uri) this else copy(uri = uri, info = null, liked = null, likeBusy = false, videoUrl = null, lyrics = null)

    fun ad(on: Boolean): NowPlayingState = if (on == inAd) this else copy(inAd = on)

    fun titled(title: String): NowPlayingState = if (title == this.title) this else copy(title = title)

    fun withInfo(uri: String, info: TrackInfo): NowPlayingState = if (uri != this.uri) this else copy(info = info)

    fun withLiked(uri: String, liked: Boolean): NowPlayingState = if (uri != this.uri) this else copy(liked = liked)

    fun withVideo(uri: String, url: String?): NowPlayingState = if (uri != this.uri) this else copy(videoUrl = url)

    fun withLyrics(uri: String, lyrics: Lyrics): NowPlayingState = if (uri != this.uri) this else copy(lyrics = lyrics)

    fun withPlayer(p: PlayerState): NowPlayingState = copy(player = p)

    fun likeTapped(): NowPlayingState {
        val current = liked ?: return this
        if (likeBusy || !showsSongDetails) return this
        return copy(liked = !current, likeBusy = true)
    }

    /** What a ♡ tap sends: the song and its new liked value. */
    data class LikeSend(val uri: String, val liked: Boolean)

    /** A ♡ tap: the new state, and what to send, or null when the tap changes nothing (busy, unconfirmed, an ad). */
    fun likeTap(): Pair<NowPlayingState, LikeSend?> {
        val next = likeTapped()
        val u = uri
        val l = next.liked
        return if (next === this || u == null || l == null) this to null else next to LikeSend(u, l)
    }

    fun likeDone(uri: String, ok: Boolean): NowPlayingState {
        val said = if (ok) message else LIKE_FAILED
        if (uri != this.uri) return copy(message = said)
        return copy(likeBusy = false, liked = if (ok) liked else liked?.not(), message = said)
    }

    fun shuffleTapped(): NowPlayingState = player?.let { copy(player = it.copy(shuffle = !it.shuffle)) } ?: this

    fun repeatTapped(): NowPlayingState = player?.let { copy(player = it.copy(repeat = it.repeat.next())) } ?: this

    /**
     * Spotify refused a shuffle change: undo only that, and only if no newer tap changed it since (a failure can
     * come ~20 s later, after the player was rebuilt; stress review 2026-12-15).
     */
    fun shuffleFailed(wanted: Boolean): NowPlayingState {
        val p = player ?: return this
        if (p.shuffle != wanted) return this
        return copy(player = p.copy(shuffle = !wanted), message = COMMAND_FAILED)
    }

    /** The same for repeat: back to [was] if it still shows [wanted]. */
    fun repeatFailed(wanted: Repeat, was: Repeat): NowPlayingState {
        val p = player ?: return this
        if (p.repeat != wanted) return this
        return copy(player = p.copy(repeat = was), message = COMMAND_FAILED)
    }

    fun messageShown(): NowPlayingState = copy(message = null)

    companion object {
        const val LIKE_FAILED = "Couldn't update Liked Songs"
        const val COMMAND_FAILED = "Couldn't change that"
    }
}

/** The seek bar's numbers: where a touch lands, and what the bar shows while a seek is on its way. */
object SeekMath {
    /** A seek never lands in the last second (Spotify would skip to the next song). */
    const val END_GUARD_MS = 1_000L

    /** After a release the bar shows the target until the reported position is this close to it… */
    const val CLOSE_ENOUGH_MS = 1_500L

    /** …or this long has passed. */
    const val HOLD_MAX_MS = 2_000L

    data class Held(val targetMs: Long, val sinceMs: Long)

    fun target(fraction: Float, durationMs: Long): Long {
        if (durationMs <= 0) return 0
        val max = (durationMs - END_GUARD_MS).coerceAtLeast(0)
        return (fraction.coerceIn(0f, 1f).toDouble() * durationMs).toLong().coerceIn(0, max)
    }

    fun shown(estimateMs: Long, dragMs: Long?, held: Held?, nowMs: Long): Long = when {
        dragMs != null -> dragMs
        held == null -> estimateMs
        nowMs - held.sinceMs >= HOLD_MAX_MS -> estimateMs
        abs(estimateMs - held.targetMs) <= CLOSE_ENOUGH_MS -> estimateMs
        else -> held.targetMs
    }
}
