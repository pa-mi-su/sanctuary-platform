package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun miniCarouselsOpenAllFiveDestinations() {
        var opened: HomeAction? = null
        compose.setContent { MaterialTheme { Column {
            HomeFeatureShelf("home.discover", listOf(HomeAction.Daily, HomeAction.Patronage, HomeAction.Intentions)) { opened = it }
            HomeFeatureShelf("home.routines", listOf(HomeAction.Rosary, HomeAction.Prayers)) { opened = it }
        } } }
        listOf("Daily Readings" to HomeAction.Daily, "Patronage" to HomeAction.Patronage, "Prayers" to HomeAction.Prayers,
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
        compose.onNodeWithText("Sleep Stories").assertIsDisplayed()
        compose.onNodeWithText("The Garden After Evening Prayer").assertIsDisplayed().performClick()
        compose.onAllNodesWithText("Coming soon").onFirst().assertIsDisplayed()
        compose.runOnIdle { assertEquals(true, opened) }
    }
    @Test fun guestPreviewOffersSignInRegisterAndDismiss() {
        var action = ""
        compose.setContent { MaterialTheme { SleepUnlockActions({ action = "login" }, { action = "register" }, { action = "dismiss" }) } }
        compose.onNodeWithText("Unlock with a free account").assertIsDisplayed()
        compose.onNodeWithText("Sign in").performClick()
        compose.runOnIdle { assertEquals("login", action) }
        compose.onNodeWithText("Register").performClick()
        compose.runOnIdle { assertEquals("register", action) }
        compose.onNodeWithText("Dismiss").performClick()
        compose.runOnIdle { assertEquals("dismiss", action) }
    }

    @Test fun scriptureHasItsOwnShelfAndSourceAttribution() {
        val item = app.sanctuary.android.data.SleepStory("bible", "bible", "The Good Shepherd", "https://example.org/cover.jpg", "https://example.org/audio.mp3", "scripture", "Psalm 23", "Approved test translation")
        var opened = false
        compose.setContent { MaterialTheme { HomeSleepShelf(listOf(item), scripture = true) { opened = true } } }
        compose.onNodeWithText("Sleep Scripture").assertIsDisplayed()
        compose.onNodeWithText("Psalm 23 · Approved test translation").assertIsDisplayed()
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
