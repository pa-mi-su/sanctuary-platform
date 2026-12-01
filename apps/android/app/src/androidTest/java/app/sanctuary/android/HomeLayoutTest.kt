package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactShortcutsOpenAllFourDestinations() {
        var opened: HomeAction? = null
        compose.setContent { MaterialTheme { HomeShortcuts { opened = it } } }
        listOf("Patronage" to HomeAction.Patronage, "Prayers" to HomeAction.Prayers,
            "Rosary" to HomeAction.Rosary, "Intentions" to HomeAction.Intentions).forEach { (label, action) ->
            compose.onNodeWithText(label).assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(action, opened) }
        }
        compose.onNodeWithText("Daily").assertDoesNotExist()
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
