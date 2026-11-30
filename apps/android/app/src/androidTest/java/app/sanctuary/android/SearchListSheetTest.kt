package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Isolated search UI: no MainActivity, accounts, API calls or live content. */
class SearchListSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactSearchSupportsTypingKeyboardSubmitClearAndBack() {
        var query by mutableStateOf("")
        var submits = 0
        var backs = 0
        compose.setContent {
            MaterialTheme {
                SearchListSheet(
                    title = "Search Prayers",
                    onBack = { backs++ },
                    placeholder = "Search prayers…",
                    query = query,
                    onQueryChanged = { query = it },
                    onSubmit = { submits++ },
                    isLoading = false,
                    error = null,
                    emptyLabel = "No prayers",
                    items = listOf("Apostles' Creed")
                ) { Text(it) }
            }
        }
        compose.onAllNodesWithText("Search Prayers").assertCountEquals(1)
        compose.onNodeWithText("Search", substring = false).assertDoesNotExist()
        compose.onNodeWithText("1 results").assertIsDisplayed()
        val field = compose.onNode(hasSetTextAction())
        field.performTextInput("Mary")
        compose.runOnIdle { assertEquals("Mary", query) }
        compose.mainClock.autoAdvance = false
        var beforeIme = 0
        compose.runOnIdle { beforeIme = submits }
        field.performImeAction()
        compose.runOnIdle { assertEquals(beforeIme + 1, submits) }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.runOnIdle { assertEquals("", query) }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }
}
