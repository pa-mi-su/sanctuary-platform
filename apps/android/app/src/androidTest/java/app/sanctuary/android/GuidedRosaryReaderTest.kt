package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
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
}
