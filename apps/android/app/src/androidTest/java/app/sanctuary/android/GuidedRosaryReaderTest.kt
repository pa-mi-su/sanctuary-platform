package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import app.sanctuary.android.data.PrayerDetail
import app.sanctuary.android.data.RosarySection
import org.junit.Rule
import org.junit.Test

class GuidedRosaryReaderTest {
    @get:Rule val compose = createComposeRule()
    private val opening = "In the name of the Father, and of the Son, and of the Holy Spirit. Amen."
    private val repeated = "Hail Mary, full of grace.\n\n".repeat(24)
    private val closing = "Hail, Holy Queen."
    private val prayer = PrayerDetail(id="guided", slug="rosary_glorious_mysteries",title="Glorious Mysteries",
        alternateTitle=null,body=opening+repeated+closing,note=null,category="rosary",imageUrl=null,sourceTitle=null,sourceType=null,tags=emptyList(),
        readingSections=listOf(RosarySection("Opening prayers",0,opening.length),RosarySection("The Resurrection",opening.length,opening.length+repeated.length),
            RosarySection("Closing prayers",opening.length+repeated.length,opening.length+repeated.length+closing.length)))

    private fun show(detail: PrayerDetail) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            MaterialTheme { GuidedRosaryReader(detail,false,false,{},{},false,{},{}) }
        }
    }

    @Test fun openingIsReadableAndContentsJumpsToClosingAndBackAtLargeTextSize() {
        show(prayer)
        compose.onNodeWithText(opening).assertIsDisplayed()
        compose.onNodeWithText("Contents").performClick()
        compose.onNodeWithText("Closing prayers").performClick()
        compose.onNodeWithText(closing).assertIsDisplayed()
        compose.onNodeWithText("Contents").performClick()
        compose.onNodeWithText("Opening prayers").performClick()
        compose.onNodeWithText(opening).assertIsDisplayed()
    }

    @Test fun malformedSectionNeverHidesTheFreeformPrayer() {
        show(prayer.copy(body=opening,readingSections=listOf(RosarySection("Broken",0,9999))))
        compose.onNodeWithText(opening).assertIsDisplayed()
        compose.onNodeWithText("Contents").assertDoesNotExist()
    }

    @Test fun narrowReaderKeepsSpeedAndContentsReachableAtLargeTextSize() {
        val detail = prayer.copy(narration = app.sanctuary.android.data.RosaryNarration("unused", "en", emptyList()))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                val speed = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
                Box(Modifier.width(320.dp)) {
                    GuidedRosaryReader(detail, false, false, {}, {}, false, {}, {},
                        speed = speed.floatValue, onSpeed = { speed.floatValue = it })
                }
            }
        }
        compose.onNodeWithContentDescription("Playback speed: 1×").performClick()
        compose.onNodeWithText("1.25×").performClick()
        compose.onNodeWithContentDescription("Playback speed: 1.25×").assertIsDisplayed()
        compose.onNodeWithText("Contents").performClick()
        compose.onNodeWithText("Closing prayers").performClick()
        compose.onNodeWithText(closing).assertIsDisplayed()
    }

    @Test fun playbackDockPlaysPausesRewindsAndTogglesFollow() {
        val cache = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = java.io.File.createTempFile("rosary-dock", ".wav", cache)
        try {
            // Silent local PCM: exercise the real player without a network, account or paid recording.
            val pcm = ByteArray(16000 * 20)
            val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000)
                .putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size)
            file.outputStream().use { it.write(header.array()); it.write(pcm) }
            val cues = listOf(0L, 500L, 6000L, 12000L).map { app.sanctuary.android.data.RosaryCue(it, "Amen.", "", "") }
            val track = app.sanctuary.android.data.RosaryNarration(file.absolutePath, "en", cues)
            val follow = androidx.compose.runtime.mutableStateOf(true)
            val active = androidx.compose.runtime.mutableIntStateOf(-1)
            val seek = androidx.compose.runtime.mutableStateOf<RosarySeek?>(null)
            val speed = androidx.compose.runtime.mutableFloatStateOf(1f)
            compose.setContent { MaterialTheme { androidx.compose.foundation.layout.Column {
                NarrationSpeedMenu("en",speed.floatValue,{speed.floatValue=it})
                RosaryPlayerBar(track, follow.value, { follow.value = !follow.value }, { active.intValue = it },seek.value,speed.floatValue)
            } } }
            compose.onNodeWithContentDescription("Back 15 seconds").assertIsNotEnabled()
            compose.onNodeWithText("Follow on").assertIsOn().performClick()
            compose.onNodeWithText("Follow off").assertIsOff()
            compose.runOnIdle { seek.value=RosarySeek(1); speed.floatValue=.75f }
            compose.waitUntil(2000) { active.intValue == 1 }
            compose.onNodeWithText("Play Rosary").assertIsDisplayed()
            compose.onNodeWithText("Play Rosary").performClick()
            compose.waitUntil(10000) { active.intValue == 1 }
            compose.onNodeWithText("Follow off").assertIsOff().performClick()
            compose.onNodeWithText("Follow on").assertIsOn()
            compose.onNodeWithText("Pause").performClick()
            compose.onNodeWithText("Resume").assertIsDisplayed()
            compose.runOnIdle { seek.value=RosarySeek(2) }
            compose.waitUntil(3000) { active.intValue == 2 }
            compose.onNodeWithContentDescription("Playback speed: 0.75×").performClick()
            compose.onNodeWithText("2×").performClick()
            compose.onNodeWithText("Resume").assertIsDisplayed()
            compose.onNodeWithText("Resume").performClick()
            // 6 s of media must take roughly 3 s at 2×, not 6 s of wall time.
            compose.waitUntil(5000) { active.intValue == 3 }
            compose.runOnIdle { seek.value=RosarySeek(1) }
            compose.waitUntil(3000) { active.intValue == 1 }
            compose.onNodeWithText("Follow on").assertIsOn()
            compose.onNodeWithText("Pause").performClick()
            compose.onNodeWithContentDescription("Back 15 seconds").performClick()
            compose.waitUntil(3000) { active.intValue == 0 }
            compose.onNodeWithText("Resume").performClick()
            compose.onNodeWithText("Pause").assertIsDisplayed()
        } finally { file.delete() }
    }
    @Test fun followingMovesToTheRightOccurrenceAndLeavesReferencesUnspoken() {
        val count=60
        val body="Amen.\n".repeat(count)+"John 2"
        val cues=(0 until count).map { app.sanctuary.android.data.RosaryCue(it*1000L,"Amen.","","") }
        val rows=cues.indices.map { app.sanctuary.android.data.RosaryLine(6*it,6*it+5,it,null,null) }+
            app.sanctuary.android.data.RosaryLine(count*6,body.length,null,null,null)
        val detail=prayer.copy(body=body,readingSections=emptyList(),narration=app.sanctuary.android.data.RosaryNarration("https://example.org/audio","en",cues,rows))
        val cue=androidx.compose.runtime.mutableIntStateOf(-1)
        compose.setContent { MaterialTheme { GuidedRosaryReader(detail,false,false,{},{},false,{},{},cue.intValue,true,{}) } }
        compose.onNodeWithText("John 2").assertDoesNotExist()
        compose.runOnIdle { cue.intValue=count-1 }
        compose.waitForIdle()
        compose.onNodeWithText("John 2").assertIsDisplayed()
    }

    @Test fun manualModeDoesNotHighlightOrMoveAndRejoiningUsesTheLatestCue() {
        val phrases = (0..79).map { "Prayer line $it." }
        var start = 0
        val lines = phrases.mapIndexed { index, text ->
            app.sanctuary.android.data.RosaryLine(start, start + text.length, index, null, null)
                .also { start += text.length + 1 }
        }
        val track = app.sanctuary.android.data.RosaryNarration("local", "en", phrases.mapIndexed { i,t -> app.sanctuary.android.data.RosaryCue(i*1000L,t,"","") }, lines)
        val detail = prayer.copy(body=phrases.joinToString("\n"), narration=track, readingSections=emptyList())
        val cue = androidx.compose.runtime.mutableIntStateOf(-1)
        val follow = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent { MaterialTheme {
            GuidedRosaryReader(detail,false,false,{},{},false,{},{},cue.intValue,follow.value,{ cue.intValue=it })
        } }
        compose.runOnIdle { org.junit.Assert.assertTrue(follow.value); cue.intValue=50 }
        compose.onNodeWithText(phrases[50]).assertIsSelected().assertIsDisplayed()
        compose.onNode(hasScrollAction()).performTouchInput { swipeDown() }
        compose.runOnIdle { org.junit.Assert.assertTrue(follow.value) }
        val visiblePhrase=compose.onAllNodes(hasClickAction() and hasText("Prayer line",substring=true)).fetchSemanticsNodes().first {
            it.boundsInRoot.height > 0 && it.boundsInRoot.top>=0
        }.config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        compose.onNodeWithText(visiblePhrase).performClick()
        compose.onNodeWithText(visiblePhrase).assertIsSelected()
        compose.runOnIdle { follow.value=false; cue.intValue=79 }
        compose.onAllNodes(isSelected()).assertCountEquals(0)
        compose.onNodeWithText(phrases[79]).assertDoesNotExist()
        compose.runOnIdle { follow.value=true }
        compose.onNodeWithText(phrases[79]).assertIsDisplayed().assertIsSelected()
        compose.runOnIdle { follow.value=false }
        compose.onNodeWithText(phrases[79]).assertIsDisplayed()
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }
}
