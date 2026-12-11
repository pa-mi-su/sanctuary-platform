package app.sanctuary.android

import android.content.ComponentName
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import java.util.UUID

/** UI mirror of the service's player; OS media buttons and reader buttons use the same clock. */
internal class NarrationPlayback(private val url: String, private val title: String, private val preload: Boolean) : Player.Listener {
    private val id = UUID.randomUUID().toString()
    private var controller: MediaController? = null
    var connected by mutableStateOf(false); private set
    var started by mutableStateOf(false); private set
    var playing by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var position by mutableLongStateOf(0); private set
    var duration by mutableLongStateOf(0); private set
    private var speed = 1f
    private fun owns(p: Player) = p.currentMediaItem?.mediaId == id
    fun attach(p: MediaController) {
        controller = p
        connected = true
        p.addListener(this)
        if (preload) prepareItem(p)
    }
    fun detach() {
        controller?.let {
            it.removeListener(this)
            if (owns(it)) { it.stop(); it.clearMediaItems() }
        }
        controller = null
        connected = false
    }
    fun connectionFailed() { failed = true }
    fun seek(ms: Long) {
        position = ms.coerceAtLeast(0)
        controller?.takeIf(::owns)?.seekTo(position)
    }
    fun setSpeed(rate: Float) {
        speed = rate
        controller?.takeIf(::owns)?.setPlaybackSpeed(rate)
    }
    fun toggle() {
        val p = controller ?: return
        if (owns(p) && p.playWhenReady && !failed && p.playbackState != Player.STATE_ENDED) { p.pause(); return }
        if (!owns(p)) prepareItem(p)
        else if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        p.setPlaybackSpeed(speed)
        p.play()
    }
    private fun prepareItem(p: Player) {
        val media = MediaItem.Builder().setMediaId(id).setUri(url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
        p.pause()
        p.setMediaItem(media, position)
        p.setPlaybackSpeed(speed)
        p.prepare()
    }
    fun refresh() {
        val p = controller ?: return
        if (!owns(p)) return
        failed = p.playerError != null
        started = !failed && p.playbackState != Player.STATE_ENDED
        playing = started && p.playWhenReady
        loading = playing && p.playbackState == Player.STATE_BUFFERING
        duration = p.duration.coerceAtLeast(0)
        position = p.currentPosition.coerceAtLeast(0)
    }
    override fun onEvents(player: Player, events: Player.Events) = refresh()
}

@Composable
internal fun rememberNarrationPlayback(url: String, title: String, preload: Boolean = false): NarrationPlayback {
    val context = LocalContext.current.applicationContext
    val state = remember(url, title, preload) { NarrationPlayback(url, title, preload) }
    DisposableEffect(state) {
        if (url.isBlank()) return@DisposableEffect onDispose {}
        val token = SessionToken(context, ComponentName(context, NarrationService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var closed = false
        future.addListener({
            if (!closed) runCatching { state.attach(future.get()) }.onFailure { state.connectionFailed() }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            closed = true
            state.detach()
            MediaController.releaseFuture(future)
        }
    }
    LaunchedEffect(state, state.playing) {
        while (state.playing) { state.refresh(); delay(125) }
    }
    return state
}
