package app.sanctuary.android

import android.view.View
import android.widget.DatePicker
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import app.sanctuary.android.data.*
import app.sanctuary.android.ui.AppLanguage
import app.sanctuary.android.ui.LocalSanctuaryStrings
import app.sanctuary.android.ui.SanctuaryStrings
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CalendarDatePickerTest {
    @get:Rule val compose = createComposeRule()

    private fun select(year: Int, month: Int, day: Int) {
        onView(isAssignableFrom(DatePicker::class.java)).perform(object : ViewAction {
            override fun getConstraints() = isAssignableFrom(DatePicker::class.java)
            override fun getDescription() = "pick a civil date"
            override fun perform(ui: UiController, view: View) {
                (view as DatePicker).updateDate(year, month - 1, day)
                ui.loopMainThreadUntilIdle()
            }
        })
    }

    @Test fun saintsMonthJumpShowsPickedLeapDayAndItsCard() {
        val response = CompletableDeferred<List<SaintDateGroup>>()
        compose.setContent {
            var mode by rememberSaveable { mutableStateOf(CalendarMode.Month) }
            MaterialTheme {
                SaintsCalendarScreen(mode, { mode = it }, {}, {}) { start, _ ->
                    if (start == "2028-02-01") response.await() else emptyList()
                }
            }
        }
        compose.onNodeWithText("Saints • Tap to jump").performClick()
        select(2028, 2, 29)
        onView(withId(android.R.id.button1)).perform(click())
        compose.onNodeWithText("February 29, 2028").assertIsDisplayed()
        compose.onNodeWithText("Preparing Sanctuary...").assertIsDisplayed()
        response.complete(listOf(SaintDateGroup("2028-02-29", listOf(
            SaintSummary("leap", "leap", "Leap-day saint", "The Twenty-Ninth Day of February", null, null)
        ))))
        compose.waitUntil {
            compose.onAllNodesWithText("Leap-day saint").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Leap-day saint").assertIsDisplayed()
        compose.onNodeWithText("The Twenty-Ninth Day of February").assertDoesNotExist()
    }

    @Test fun saintsDayJumpInSpanishOpensTheSelectedSaintAndBackDiscardsChanges() {
        val strings = SanctuaryStrings(AppLanguage.Spanish)
        val note = "Este año se celebra el 7 de enero de 2029"
        val picked = LocalDate.of(2029, 1, 6)
        var opened: String? = null
        compose.setContent {
            var mode by rememberSaveable { mutableStateOf(CalendarMode.Day) }
            CompositionLocalProvider(LocalSanctuaryStrings provides strings) {
                MaterialTheme {
                    SaintsCalendarScreen(mode, { mode = it }, {}, { opened = it }) { start, _ ->
                        if (start == "2029-01-01") listOf(SaintDateGroup(picked.toString(), listOf(
                            SaintSummary("fixture", "fixture-es", "Santo de prueba", note, null, null, observanceNote = note)
                        ))) else emptyList()
                    }
                }
            }
        }
        val jump = strings.t("calendar.subtitle.saints")
        compose.onNodeWithText(jump).performClick()
        onView(isAssignableFrom(DatePicker::class.java)).check { view, _ ->
            assertEquals("es", view.resources.configuration.locales[0].language)
        }
        select(2029, 1, 6)
        onView(withId(android.R.id.button1)).perform(click())
        compose.onNodeWithText(jump).performClick()
        select(2029, 1, 7)
        pressBack()
        compose.onNodeWithText(strings.formatMonthDayYear(picked)).assertIsDisplayed()
        compose.onNodeWithText(note).assertIsDisplayed()
        compose.onNodeWithText("Santo de prueba").assertHasNoClickAction().performTouchInput { click() }
        compose.onNodeWithText("Santo de prueba").performTouchInput {
            swipe(center, center - Offset(20.dp.toPx(), 0f), 250)
        }
        compose.onNodeWithText(strings.formatMonthDayYear(picked)).assertIsDisplayed()
        compose.onNodeWithText("Santo de prueba").performTouchInput {
            swipe(center, center - Offset(110.dp.toPx(), 0f), 250)
        }
        compose.onNodeWithText(strings.formatMonthDayYear(picked.plusDays(1))).assertIsDisplayed()
        compose.runOnIdle { assertEquals(null, opened) }
        compose.onNodeWithContentDescription("Previous date").performClick()
        compose.onNodeWithText(strings.t("common.openDetails"), substring = true).performClick()
        compose.runOnIdle { assertEquals("fixture-es", opened) }
    }

    @Test fun novenaWeekJumpRestoresDraftAndCancelKeepsConfirmedCard() {
        val restore = StateRestorationTester(compose)
        restore.setContent {
            var mode by rememberSaveable { mutableStateOf(CalendarMode.Week) }
            MaterialTheme {
                NovenasCalendarScreen(mode, { mode = it }, {}, {}) { start, _ ->
                    val prayer = NovenaSummary("fixture", "fixture", "April test novena", "", 9, emptyList(), null)
                    if (start == "2027-04-01") listOf(NovenaCalendarDate("2027-04-05", listOf(prayer), prayer)) else emptyList()
                }
            }
        }
        compose.onNodeWithText("Novenas • Tap to jump").performClick()
        select(2027, 4, 5)
        restore.emulateSavedInstanceStateRestore()
        onView(withId(android.R.id.button1)).perform(click())
        compose.onNodeWithText("April 5, 2027").assertIsDisplayed()
        compose.onNodeWithText("April test novena").assertIsDisplayed()
        compose.onNodeWithText("Novenas • Tap to jump").performClick()
        select(2027, 5, 7)
        onView(withId(android.R.id.button2)).perform(click())
        compose.onNodeWithText("April 5, 2027").assertIsDisplayed()
        compose.onNodeWithText("April test novena").assertIsDisplayed()
    }
}
