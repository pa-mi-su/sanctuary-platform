package app.sanctuary.android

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.sanctuary.android.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sanctuary.android.data.RosaryNarration

internal class RosarySeek(val cue: Int)
private val narrationSpeeds = listOf(.75f, 1f, 1.25f, 1.5f, 2f)
internal fun speedLabel(rate: Float, lang: String): String =
    java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag(lang)).format(rate) + "×"

@Composable
internal fun NarrationSpeedMenu(lang: String, speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = when(lang) { "es" -> "Velocidad"; "pl" -> "Prędkość"; else -> "Playback speed" }
    Box {
        TextButton(onClick={open=true}, modifier=Modifier.semantics { contentDescription="$title: ${speedLabel(speed,lang)}" }) {
            Icon(Icons.Filled.Speed,null,tint=SanctuaryTabActive,modifier=Modifier.size(28.dp))
            Spacer(Modifier.width(7.dp))
            Text(speedLabel(speed,lang),color=SanctuaryText,fontSize=20.sp,fontWeight=FontWeight.SemiBold)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}) {
            Text(title,Modifier.padding(horizontal=16.dp,vertical=8.dp),style=MaterialTheme.typography.labelMedium)
            narrationSpeeds.forEach { rate ->
                DropdownMenuItem(text={ Text(speedLabel(rate,lang)) },
                    trailingIcon={ if(rate==speed) Icon(Icons.Filled.Check,null) },
                    onClick={ open=false; onSpeed(rate) })
            }
        }
    }
}

@Composable
internal fun RosaryPlayerBar(track: RosaryNarration, follow: Boolean, onFollow: () -> Unit,
                            onCue: (Int) -> Unit, seek: RosarySeek? = null, speed: Float = 1f, title: String = "Rosary") {
    var connectionAttempt by remember { mutableIntStateOf(0) }
    val audio = key(connectionAttempt) { rememberNarrationPlayback(track.audioUrl, title) }
    val playing = audio.playing
    val loading = audio.loading
    val failed = audio.failed
    var positioned by remember(track.audioUrl) { mutableStateOf(false) }
    LaunchedEffect(audio.started) { if (audio.started) positioned = false }
    fun label(en: String, es: String, pl: String) = when(track.language) { "es" -> es; "pl" -> pl; else -> en }
    LaunchedEffect(seek) { seek?.let { track.cues.getOrNull(it.cue)?.let { cue -> positioned = true; audio.seek(cue.startMs) } } }
    LaunchedEffect(speed) { audio.setSpeed(speed) }
    val index = if (!audio.started && !positioned) -1 else track.cues.indexOfLast { it.startMs <= audio.position }
    LaunchedEffect(index) { onCue(index) }
    val ready = audio.started && !loading && !failed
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
                            audio.seek(audio.position - 15_000)
                        }.heightIn(min=48.dp).semantics { contentDescription=back },
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Icon(Icons.Filled.Replay,null,tint=if(ready) SanctuaryTabInactive else SanctuaryTabBorder)
                        Text("15 s",color=if(ready) SanctuaryTabInactive else SanctuaryTabBorder,style=MaterialTheme.typography.labelMedium)
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(enabled=audio.connected || failed,role=Role.Button) {
                        if (audio.connected) audio.toggle() else connectionAttempt++
                    }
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
