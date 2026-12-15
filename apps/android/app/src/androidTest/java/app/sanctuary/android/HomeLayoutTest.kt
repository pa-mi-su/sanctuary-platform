package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun storyBackButtonStaysPinnedWhenTranscriptScrolls() = verifyPinnedTranscriptBack("story")
    @Test fun scriptureBackButtonStaysPinnedWhenTranscriptScrolls() = verifyPinnedTranscriptBack("scripture")

    @Test fun playableStoryOffersRosarySpeedsWithoutContentsOnlyToMembers() {
        val member = mutableStateOf(false)
        val story = app.sanctuary.android.data.SleepStory("speed", "speed", "Quiet evening",
            "https://example.invalid/art", "https://example.invalid/story.mp3")
        compose.setContent { app.sanctuary.android.ui.theme.SanctuaryTheme {
            SleepStoryAudioPlayer(story, member.value, onUnlock = {}, load = { it }, onDismiss = {})
        } }
        compose.onNodeWithContentDescription("Playback speed: 1×").assertDoesNotExist()
        compose.runOnIdle { member.value = true }
        compose.onNodeWithContentDescription("Playback speed: 1×").assertIsDisplayed().performClick()
        for (rate in listOf("0.75×", "1.25×", "1.5×", "2×")) compose.onNodeWithText(rate).assertIsDisplayed()
        compose.onNodeWithText("1.5×").performClick()
        compose.onNodeWithContentDescription("Playback speed: 1.5×").assertIsDisplayed()
        compose.onNodeWithText("Contents").assertDoesNotExist()
    }

    private fun verifyPinnedTranscriptBack(kind: String) {
        val open = mutableStateOf(true)
        val story = app.sanctuary.android.data.SleepStory(
            "pinned-$kind", "pinned-$kind", "A quiet $kind", "", "",
            kind = kind, scriptureReference = "Psalm 23", bibleTranslation = "Test translation",
            transcript = (1..160).joinToString("\n\n") { "Quiet passage $it for a peaceful evening." },
            availability = "coming_soon"
        )
        compose.setContent { app.sanctuary.android.ui.theme.SanctuaryTheme {
            if (open.value) SleepStoryAudioPlayer(story, member = true, onUnlock = {},
                load = { it }, onDismiss = { open.value = false })
        } }
        val back = compose.onNodeWithContentDescription("Back")
        compose.onNodeWithContentDescription("Playback speed: 1×").assertDoesNotExist()
        compose.onNodeWithText("Members only").assertDoesNotExist()
        back.assertIsDisplayed()
        val initialBounds = back.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText(if (kind == "story") "Story text" else "Scripture text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Quiet passage 1 for a peaceful evening.", substring = true).assertExists()
        compose.onNodeWithTag("sleep-transcript-scroll").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.ScrollBy
        ) { it(0f, 10_000f) }
        compose.onNodeWithText(story.title).assertIsNotDisplayed()
        back.assertIsDisplayed()
        assertEquals(initialBounds, back.fetchSemanticsNode().boundsInRoot)
        back.performClick()
        compose.runOnIdle { assertEquals(false, open.value) }
    }

    @Test fun shortEdgeSwipeReturnsButInteriorAndVerticalSwipesDoNot() {
        var backs=0
        compose.setContent { MaterialTheme { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().leftEdgeSwipeBack { backs++ }.then(Modifier.testTag("edge-page"))) } }
        compose.onNodeWithTag("edge-page").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(2f,100f),androidx.compose.ui.geometry.Offset(180f,105f),250) }
        compose.runOnIdle { assertEquals(1,backs) }
        compose.onNodeWithTag("edge-page").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(2f,100f),androidx.compose.ui.geometry.Offset(20f,400f),250) }
        compose.runOnIdle { assertEquals(1,backs) }
    }

    @Test fun fullScreenSleepDetailBlendsBarsAndSupportsEdgeBack() {
        val open=mutableStateOf(true)
        val story=app.sanctuary.android.data.SleepStory("detail","detail","Prepared Scripture","","",kind="scripture",scriptureReference="Psalm 22",bibleTranslation="Douay–Rheims",description="A peaceful reading",availability="coming_soon")
        compose.setContent { app.sanctuary.android.ui.theme.SanctuaryTheme {
            if(open.value) SleepStoryAudioPlayer(story,member=false,onUnlock={},load={it},onDismiss={open.value=false})
        } }
        compose.onNodeWithText("Prepared Scripture").assertIsDisplayed()
        compose.onNodeWithText("Members only").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
        compose.waitForIdle()
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.waitForIdle(500,5000)
        val screenshot=instrumentation.uiAutomation.takeScreenshot()
        val resources=instrumentation.targetContext.resources
        val statusId=resources.getIdentifier("status_bar_height","dimen","android")
        val statusHeight=resources.getDimensionPixelSize(statusId)
        val above=screenshot.getPixel(5,statusHeight-2)
        val below=screenshot.getPixel(5,statusHeight+2)
        // A solid status strip creates a sharp colour jump; the backdrop is smooth.
        org.junit.Assert.assertTrue(kotlin.math.abs(android.graphics.Color.red(above)-android.graphics.Color.red(below))<=8)
        org.junit.Assert.assertTrue(kotlin.math.abs(android.graphics.Color.green(above)-android.graphics.Color.green(below))<=8)
        org.junit.Assert.assertTrue(kotlin.math.abs(android.graphics.Color.blue(above)-android.graphics.Color.blue(below))<=8)
        val file=java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"sleep-detail-header.png")
        java.io.FileOutputStream(file).use { screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("cp ${file.absolutePath} /data/local/tmp/sanctuary-sleep-detail-header.png")).use { it.readBytes() }
        compose.onNodeWithText("Play Session").performClick()
        compose.onNodeWithText("Unlock with a free account").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        instrumentation.uiAutomation.waitForIdle(200,3000)
        compose.onNodeWithText("Unlock with a free account").assertDoesNotExist()
        compose.onNodeWithText("Prepared Scripture").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        instrumentation.uiAutomation.waitForIdle(200,3000)
        compose.onNodeWithText("Prepared Scripture").assertDoesNotExist()
        compose.runOnIdle { open.value=true }
        compose.onNodeWithText("Prepared Scripture").assertIsDisplayed()
        compose.onNodeWithTag("sleep-detail-page").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(2f,400f),androidx.compose.ui.geometry.Offset(220f,405f),250) }
        compose.onNodeWithText("Prepared Scripture").assertDoesNotExist()
    }

    @Test fun miniCarouselsOpenAllFiveDestinations() {
        var opened: HomeAction? = null
        compose.setContent { MaterialTheme { Column {
            HomeFeatureShelf("home.discover", listOf(HomeAction.Daily, HomeAction.Patronage, HomeAction.Intentions)) { opened = it }
            HomeFeatureShelf("home.routines", listOf(HomeAction.Rosary, HomeAction.Prayers)) { opened = it }
        } } }
        listOf("Daily Mass Readings" to HomeAction.Daily, "Patronage" to HomeAction.Patronage, "Prayers" to HomeAction.Prayers,
            "Rosary" to HomeAction.Rosary, "Intentions" to HomeAction.Intentions).forEach { (label, action) ->
            val shelf = if (action == HomeAction.Prayers || action == HomeAction.Rosary) "home.routines" else "home.discover"
            compose.onNodeWithTag("home-shelf-" + shelf).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(action, opened) }
        }
    }

    @Test fun comingSoonEntriesOpenDetailsButDoNotClaimAudioIsReady() {
        var opened = false
        val item = app.sanctuary.android.data.SleepStory("one", "one", "The Garden After Evening Prayer", "https://example.org/cover.jpg", "", availability = "coming_soon")
        compose.setContent { MaterialTheme { HomeSleepShelf(listOf(item)) { opened = true } } }
        compose.onNodeWithText("Bible Stories for Sleep").assertIsDisplayed()
        compose.onNodeWithText("The Garden After Evening Prayer").assertIsDisplayed().performClick()
        compose.onAllNodesWithText("Coming soon").onFirst().assertIsDisplayed()
        compose.runOnIdle { assertEquals(true, opened) }
    }
    @Test fun playSessionShowsUnlockAndDismissKeepsDetailOpen() {
        var selectedStep: AuthStep? = null
        val item = app.sanctuary.android.data.SleepStory("preview", "preview", "Story preview", "", "")
        compose.setContent {
            app.sanctuary.android.ui.theme.SanctuaryTheme {
                SleepStoryAudioPlayer(
                    story = item, member = false,
                    onUnlock = { selectedStep = it }, load = { error("Guest must not fetch protected detail") },
                    onDismiss = { error("Dismissing the prompt must not dismiss the player") }
                )
            }
        }
        compose.onNodeWithTag("sleep-unlock-prompt").assertDoesNotExist()
        compose.onNodeWithText("Play Session").performClick()
        compose.onNodeWithTag("sleep-unlock-prompt").assertIsDisplayed()
        compose.onNodeWithText("Dismiss").performClick()
        compose.onNodeWithTag("sleep-unlock-prompt").assertDoesNotExist()
        compose.onNodeWithText("Story preview").assertExists()
        compose.onNodeWithText("Play Session").assertIsDisplayed().performClick()
        compose.onNodeWithText("Sign in").performClick()
        compose.runOnIdle { assertEquals(AuthStep.Login, selectedStep) }
        compose.onNodeWithTag("sleep-unlock-prompt").assertDoesNotExist()
        compose.onNodeWithText("Play Session").performClick()
        compose.onNodeWithText("Register").performClick()
        compose.runOnIdle { assertEquals(AuthStep.Register, selectedStep) }
        compose.onNodeWithTag("sleep-unlock-prompt").assertDoesNotExist()
    }

    @Test fun verticalSwipeOnCarouselScrollsHomeParent() {
        val scroll = androidx.compose.foundation.lazy.LazyListState()
        compose.setContent { MaterialTheme {
            androidx.compose.foundation.lazy.LazyColumn(state = scroll, modifier = Modifier.fillMaxSize()) {
                item { HomeFeaturedCarousel(isObscured = true, onOpen = {}) }
                items(20) { androidx.compose.material3.Text("Below carousel $it", modifier = Modifier.height(80.dp)) }
            }
        } }
        compose.onNodeWithTag("home-featured-pager").performTouchInput { swipeUp() }
        compose.runOnIdle { org.junit.Assert.assertTrue(scroll.firstVisibleItemIndex > 0 || scroll.firstVisibleItemScrollOffset > 0) }
    }

    @Test fun singleBibleStoryShelfPreservesPassageReference() {
        val item = app.sanctuary.android.data.SleepStory("bible", "bible", "The Good Shepherd", "https://example.org/cover.jpg", "https://example.org/audio.mp3", "scripture", "Psalm 23", "Approved test translation")
        var opened = false
        compose.setContent { MaterialTheme { HomeSleepShelf(listOf(item)) { opened = true } } }
        compose.onNodeWithText("Bible Stories for Sleep").assertIsDisplayed()
        compose.onNodeWithText("Sleep Scripture").assertDoesNotExist()
        compose.onNodeWithText("Psalm 23").assertIsDisplayed()
        compose.onNodeWithText("Approved test translation", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Open details").assertDoesNotExist()
        compose.onNodeWithText("The Good Shepherd").performClick()
        compose.runOnIdle { assertEquals(true, opened) }
    }

    @Test fun homeBellOpensInboxAndReflectsUnreadChanges() {
        val unread = mutableStateOf(true)
        var opened = 0
        compose.setContent { MaterialTheme { HomeHeader(unread.value) { opened++ } } }
        compose.onNodeWithText("Home").assertIsDisplayed()
        compose.onNodeWithTag("home-inbox-unread").assertIsDisplayed()
        compose.onNodeWithContentDescription("Announcements").performClick()
        compose.runOnIdle { assertEquals(1, opened); unread.value = false }
        compose.onNodeWithTag("home-inbox-unread").assertDoesNotExist()
    }
}
