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

    @Test fun termSearchKeepsCompactHeaderAndReturnsFromMultipleResults() {
        var selected by mutableStateOf(true)
        var backs = 0
        val term = app.sanctuary.android.data.SearchTerm("teachers", "Teachers", 2,
            resultLabels = listOf("Saint One", "Saint Two"))
        val saints = listOf("One", "Two").map {
            app.sanctuary.android.data.SaintSummary(it, it, "Saint $it", "", "Summary", null)
        }
        compose.setContent {
            MaterialTheme {
                TermSearchSheet(
                    title = "Search Patronage", onBack = { backs++ },
                    query = "", prompt = "Search patronages or causes",
                    state = TermSearchUiState(
                        terms = listOf(term), selectedTerm = if (selected) term else null,
                        saints = if (selected) saints else emptyList()),
                    mode = TermSearchMode.Patronage, onQueryChanged = {}, onSubmit = {},
                    onClearSelectedTerm = { selected = false }, onSelectTerm = {},
                    onOpenSaint = {}, onOpenNovena = {})
            }
        }
        compose.onNodeWithText("2 results").assertIsDisplayed()
        compose.onNodeWithText("Saint One", substring = false).assertIsDisplayed()
        compose.onNodeWithText("Search", substring = false).assertDoesNotExist()
        compose.onNodeWithText("Teachers").performClick()
        compose.onNodeWithText("1 results").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(1)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun intentionResultsOpenTheSelectedNovena() {
        var opened = ""
        val term = app.sanctuary.android.data.SearchTerm("peace", "Peace", 2, resultLabels = listOf("First", "Second"))
        val novenas = listOf("First", "Second").map {
            app.sanctuary.android.data.NovenaSummary(it, it, it, "Summary", 9, listOf("Peace"), null)
        }
        compose.setContent {
            MaterialTheme {
                TermSearchSheet(
                    title = "Search Intentions", onBack = {},
                    query = "", prompt = "Search intentions",
                    state = TermSearchUiState(selectedTerm = term, novenas = novenas),
                    mode = TermSearchMode.Intentions, onQueryChanged = {}, onSubmit = {},
                    onClearSelectedTerm = {}, onSelectTerm = {}, onOpenSaint = {},
                    onOpenNovena = { opened = it })
            }
        }
        compose.onNodeWithText("2 results").assertIsDisplayed()
        compose.onNodeWithText("Second").performClick()
        compose.runOnIdle { assertEquals("Second", opened) }
    }

    @Test fun mountingAndReopeningWithAnExistingQueryNeverSubmit() {
        var visible by mutableStateOf(true)
        var submits = 0
        compose.setContent {
            MaterialTheme {
                if (visible) SearchListSheet(
                    title = "Search", onBack = {}, placeholder = "Search", query = "peace",
                    onQueryChanged = {}, onSubmit = { submits++ }, isLoading = false,
                    error = null, emptyLabel = "Empty", items = listOf("Cached result")
                ) { Text(it) }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(0, submits); visible = false }
        compose.waitForIdle()
        compose.runOnIdle { visible = true }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Cached result").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, submits) }
    }

    @Test fun refreshingKeepsPopulatedResultsVisible() {
        var loading by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                SearchListSheet(title = "Search", onBack = {}, placeholder = "Search", query = "",
                    onQueryChanged = {}, onSubmit = {}, isLoading = loading, error = null,
                    emptyLabel = "Empty", items = listOf("Cached result")) { Text(it) }
            }
        }
        compose.onNodeWithText("Cached result").assertIsDisplayed()
        compose.runOnIdle { loading = true }
        compose.onNodeWithText("Cached result").assertIsDisplayed()
        compose.runOnIdle { loading = false }
        compose.onNodeWithText("Cached result").assertIsDisplayed()
    }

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
