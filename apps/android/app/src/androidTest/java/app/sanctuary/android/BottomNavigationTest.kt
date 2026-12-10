package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Isolated navigation: no account, network, or activity bootstrap. */
class BottomNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun allFourTabsRemainReachableAndSelectionMoves() {
        var selected by mutableStateOf(AppTab.Home)
        compose.setContent {
            MaterialTheme {
                SanctuaryBottomNavigation(selectedTab = selected, onTabSelected = { selected = it })
            }
        }
        val labels = listOf("Home", "Novenas", "Saints", "Me")
        compose.onNodeWithText("Liturgical").assertDoesNotExist()
        compose.onNodeWithText("Home").assertIsSelected()
        labels.zip(AppTab.entries.filter { it != AppTab.Liturgical }).forEach { (label, tab) ->
            compose.onNodeWithText(label).assertIsDisplayed().assertHeightIsAtLeast(64.dp)
                .performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(tab, selected) }
            labels.filter { it != label }.forEach {
                compose.onNodeWithText(it).assertIsNotSelected()
            }
        }
    }
}
