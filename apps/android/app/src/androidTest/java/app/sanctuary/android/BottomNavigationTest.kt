package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Isolated navigation: no account, network, or activity bootstrap. */
class BottomNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun allFiveTabsRemainReachableAndSelectionMoves() {
        var selected by mutableStateOf(AppTab.Home)
        compose.setContent {
            MaterialTheme {
                SanctuaryBottomNavigation(selectedTab = selected, onTabSelected = { selected = it })
            }
        }
        val labels = listOf("Home", "Novenas", "Liturgical", "Saints", "Me")
        compose.onNodeWithText("Home").assertIsSelected()
        labels.zip(AppTab.entries).forEach { (label, tab) ->
            compose.onNodeWithText(label).assertIsDisplayed().performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(tab, selected) }
            labels.filter { it != label }.forEach {
                compose.onNodeWithText(it).assertIsNotSelected()
            }
        }
    }
}
