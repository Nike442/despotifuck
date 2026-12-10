package io.github.nike442.despotifuck.ui.nowplaying

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Centre-crop for a TextureView, which stretches the video to the view: the factors to scale it back by. */
object VideoCrop {
    fun scale(videoW: Int, videoH: Int, viewW: Int, viewH: Int): Pair<Float, Float> {
        if (videoW <= 0 || videoH <= 0 || viewW <= 0 || viewH <= 0) return 1f to 1f
        val video = videoW.toFloat() / videoH
        val view = viewW.toFloat() / viewH
        return if (video > view) video / view to 1f else 1f to view / video
    }
}

/**
 * Spotify's looping moving video, silent: volume 0 and no audio focus, so the music never notices it. It fades in
 * over the cover on its first frame, pauses while the app isn't visible, and is released when it leaves the screen
 * or the song changes. Any error calls [onFailed] (the cover stays).
 */
@Composable
fun CanvasVideo(url: String, onFailed: () -> Unit, modifier: Modifier = Modifier, covered: Boolean = false) {
    var firstFrameOf by remember { mutableStateOf<String?>(null) }
    val failed by rememberUpdatedState(onFailed)
    val holder = remember { VideoHolder(onFirstFrame = { firstFrameOf = it }, onError = { failed() }) }
    LaunchedEffect(url) { holder.setUrl(url) }
    LaunchedEffect(covered) { holder.covered(covered) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watcher = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> holder.started(true)
                Lifecycle.Event.ON_STOP -> holder.started(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(watcher)
        onDispose {
            lifecycle.removeObserver(watcher)
            holder.release()
        }
    }
    val alpha by animateFloatAsState(if (firstFrameOf == url) 1f else 0f, tween(400), label = "video")
    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                isOpaque = false
                holder.view = this
                surfaceTextureListener = holder
            }
        },
        modifier = modifier.graphicsLayer { this.alpha = alpha },
    )
}

/** One MediaPlayer at a time on the TextureView's surface. Main thread only. */
private class VideoHolder(
    private val onFirstFrame: (String) -> Unit,
    private val onError: () -> Unit,
) : TextureView.SurfaceTextureListener {
    var view: TextureView? = null
    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    private var url: String? = null
    private var prepared = false
    private val gate = VideoGate()
    private var videoW = 0
    private var videoH = 0

    fun setUrl(u: String) {
        if (u == url) return
        url = u
        release()
        start()
    }

    private fun start() {
        val s = surface ?: return
        val u = url ?: return
        if (player != null) return
        val p = MediaPlayer()
        player = p
        try {
            p.setSurface(s)
            p.setVolume(0f, 0f)
            p.isLooping = true
            p.setOnPreparedListener { mp ->
                prepared = true
                if (gate.plays) mp.start()
            }
            p.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstFrame(u)
                false
            }
            p.setOnVideoSizeChangedListener { _, w, h ->
                videoW = w
                videoH = h
                applyCrop()
            }
            p.setOnErrorListener { _, _, _ ->
                release()
                onError()
                true
            }
            p.setDataSource(u)
            p.prepareAsync()
        } catch (e: Exception) {
            release()
            onError()
        }
    }

    fun started(on: Boolean) = follow(gate.started(on))

    fun covered(on: Boolean) = follow(gate.covered(on))

    private fun follow(plays: Boolean) {
        val p = player?.takeIf { prepared } ?: return
        if (plays && !p.isPlaying) p.start() else if (!plays && p.isPlaying) p.pause()
    }

    fun release() {
        player?.release()
        player = null
        prepared = false
    }

    private fun applyCrop() {
        val v = view ?: return
        if (v.width == 0 || v.height == 0) return
        val (sx, sy) = VideoCrop.scale(videoW, videoH, v.width, v.height)
        v.setTransform(Matrix().apply { setScale(sx, sy, v.width / 2f, v.height / 2f) })
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        surface = Surface(st)
        start()
        applyCrop()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = applyCrop()

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        release()
        surface?.release()
        surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
}

/** Whether the moving video runs: only while the app is on screen and nothing (the full lyrics) covers it. */
class VideoGate {
    private var started = true
    private var covered = false
    val plays: Boolean get() = started && !covered

    /** The app came to the front (true) or went to the background (false); gives [plays]. */
    fun started(on: Boolean): Boolean {
        started = on
        return plays
    }

    /** Something opened over the video (true) or closed (false); gives [plays]. */
    fun covered(on: Boolean): Boolean {
        covered = on
        return plays
    }
}
