package app.sanctuary.android

import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import app.sanctuary.android.ui.theme.*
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
    val ready = player != null && !loading && !failed
    val playLabel = when {
        failed -> label("Retry","Reintentar","Ponów")
        loading -> label("Loading…","Cargando…","Wczytywanie…")
        playing -> label("Pause","Pausar","Pauza")
        ready -> label("Resume","Continuar","Wznów")
        else -> label("Play Rosary","Rezar","Odtwórz")
    }
    Box(Modifier.fillMaxWidth().padding(horizontal=16.dp, vertical=6.dp), contentAlignment=Alignment.Center) {
        Surface(modifier=Modifier.widthIn(max=440.dp).fillMaxWidth(), shape=RoundedCornerShape(30.dp),
            color=SanctuaryGradientTop, contentColor=SanctuaryText, border=BorderStroke(1.dp,SanctuaryTabBorder),shadowElevation=4.dp) {
            Column(Modifier.padding(horizontal=8.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()) {
                    val back = label("Back 15 seconds","Retroceder 15 segundos","Cofnij o 15 sekund")
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .clickable(enabled=ready,role=Role.Button) {
                            player?.let { val t=(it.currentPosition-15000).coerceAtLeast(0); it.seekTo(t); ms=t.toLong() }
                        }.heightIn(min=48.dp).semantics { contentDescription=back },
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Icon(Icons.Filled.Replay,null,tint=if(ready) SanctuaryTabInactive else SanctuaryTabBorder)
                        Text("15 s",color=if(ready) SanctuaryTabInactive else SanctuaryTabBorder,style=MaterialTheme.typography.labelMedium)
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(enabled=!loading,role=Role.Button,onClick=::toggle)
                        .heightIn(min=48.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(48.dp).background(SanctuaryTabActive,CircleShape),contentAlignment=Alignment.Center) {
                            if(loading) CircularProgressIndicator(Modifier.size(20.dp),color=SanctuaryGradientTop,strokeWidth=2.dp)
                            else Icon(if(playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,null,tint=SanctuaryGradientTop,modifier=Modifier.size(28.dp))
                        }
                        Text(playLabel,color=SanctuaryText,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center)
                    }
                    Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                        if(track.cues.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(if (follow) SanctuaryTabActive.copy(alpha=.14f) else androidx.compose.ui.graphics.Color.Transparent)
                                .toggleable(value=follow,role=Role.Switch,onValueChange={ onFollow() })
                                .heightIn(min=48.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                Icon(if(follow) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,null,tint=if(follow) SanctuaryTabActive else SanctuaryTabInactive)
                                Text(if(follow) label("Follow on","Seguimiento: sí","Śledzenie: wł.") else label("Follow off","Seguimiento: no","Śledzenie: wył."),
                                    color=if(follow) SanctuaryTabActive else SanctuaryTabInactive,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center)
                            }
                        }
                    }
                }
                if(follow) track.cues.getOrNull(index)?.bead?.takeIf { it.isNotBlank() }?.let { Text(it,color=SanctuaryTabInactive,style=MaterialTheme.typography.labelMedium) }
                if(follow && track.lines.isNullOrEmpty()) track.cues.getOrNull(index)?.let {
                    Text(it.text,Modifier.heightIn(max=120.dp).verticalScroll(rememberScrollState()))
                }
            }
        }
    }
}
