package app.sanctuary.android

import android.media.MediaPlayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.sanctuary.android.data.RosaryNarration
import kotlinx.coroutines.delay

@Composable
internal fun RosaryPlayerBar(track: RosaryNarration, follow: Boolean, onFollow: () -> Unit, onCue: (Int) -> Unit) {
    val owner = LocalLifecycleOwner.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var ms by remember { mutableLongStateOf(0L) }
    fun label(en: String, es: String, pl: String) = when(track.language) { "es" -> es; "pl" -> pl; else -> en }
    fun release() {
        val old = player
        player = null; loading = false; playing = false
        old?.setOnPreparedListener(null); old?.setOnCompletionListener(null); old?.setOnErrorListener(null); old?.release()
    }
    fun toggle() {
        runCatching {
            val current = player
            if (current == null) {
                val next = createSpokenMediaPlayer()
                player = next; loading = true; failed = false; ms = 0
                next.setOnPreparedListener {
                    if (it === player) {
                        loading = false
                        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            runCatching { it.start(); playing = true }.onFailure { release(); failed = true }
                        }
                    }
                }
                next.setOnCompletionListener { if (it === player) { release(); ms = 0 } }
                next.setOnErrorListener { it, _, _ -> if (it === player) { release(); failed = true }; true }
                next.setDataSource(track.audioUrl); next.prepareAsync()
            } else if (playing) { current.pause(); playing = false }
              else if (!loading) { current.start(); playing = true }
        }.onFailure { release(); failed = true }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (loading) release() else if (playing) { player?.pause(); playing = false }
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); release() }
    }
    LaunchedEffect(playing) { while (playing) { ms = player?.currentPosition?.toLong() ?: 0L; delay(250) } }
    val index = if (player == null || loading) -1 else track.cues.indexOfLast { it.startMs <= ms }
    LaunchedEffect(index) { onCue(index) }
    Surface(tonalElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = ::toggle, enabled = !loading) {
                    Text(when {
                        failed -> label("Retry audio","Reintentar audio","Spróbuj ponownie")
                        loading -> label("Loading…","Cargando…","Wczytywanie…")
                        playing -> label("Pause","Pausar","Wstrzymaj")
                        else -> label("Play Rosary","Escuchar el rosario","Odtwórz różaniec")
                    })
                }
                if (track.cues.isNotEmpty()) {
                    TextButton(onClick = onFollow) {
                        Text(if (follow) label("Following audio","Siguiendo el audio","Śledzenie nagrania") else label("Follow audio","Seguir el audio","Śledź nagranie"))
                    }
                }
            }
            track.cues.getOrNull(index)?.bead?.takeIf { it.isNotBlank() }?.let { Text(it,style=MaterialTheme.typography.labelLarge) }
            if(follow && track.lines.isNullOrEmpty()) track.cues.getOrNull(index)?.let {
                Text(it.text,Modifier.heightIn(max=120.dp).verticalScroll(rememberScrollState()))
            }
        }
    }
}
