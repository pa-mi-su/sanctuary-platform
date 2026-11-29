package app.sanctuary.android

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.sanctuary.android.ui.theme.SanctuaryTheme
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CalendarGestureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun sharedSaintsAndNovenasSurfaceSwipesInEveryModeWithoutBreakingTapsOrScrolling() {
        val mode = mutableStateOf(CalendarMode.Day)
        val date = mutableStateOf(LocalDate.of(2026, 12, 31))
        var taps = 0
        var advances = 0
        fun shift(direction: Long) {
            date.value = when (mode.value) {
                CalendarMode.Day -> date.value.plusDays(direction)
                CalendarMode.Week -> date.value.plusWeeks(direction)
                CalendarMode.Month -> date.value.plusMonths(direction)
            }
            advances++
        }
        compose.setContent {
            SanctuaryTheme {
                Box(Modifier.fillMaxSize().statusBarsPadding().testTag("calendar-host")) {
                    CalendarSurface(date.value.toString(), "Calendar", mode.value, { mode.value = it },
                        {}, { shift(-1) }, { shift(1) }, date.value, { date.value = it }) {
                        Card(onClick = { taps++ }, modifier = Modifier.fillMaxWidth().height(120.dp)) {
                            Text("Open day")
                        }
                        repeat(40) { Text("Scroll row $it", Modifier.fillMaxWidth().height(40.dp)) }
                    }
                }
            }
        }
        for (target in CalendarMode.entries) {
            compose.runOnIdle { mode.value = target; date.value = LocalDate.of(2026, 12, 31) }
            val expected = when (target) {
                CalendarMode.Day -> LocalDate.of(2027, 1, 1)
                CalendarMode.Week -> LocalDate.of(2027, 1, 7)
                CalendarMode.Month -> LocalDate.of(2027, 1, 31)
            }
            compose.onNodeWithTag("calendar-host").performTouchInput { swipeLeft() }
            compose.runOnIdle { assertEquals(expected, date.value); assertEquals(0, taps) }
            compose.onNodeWithTag("calendar-host").performTouchInput { swipeRight() }
            compose.runOnIdle { assertEquals(LocalDate.of(2026, 12, 31), date.value) }
        }
        compose.onNodeWithText("Open day").performClick()
        compose.runOnIdle { assertEquals(1, taps) }
        val before = advances
        val scroll = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        scroll.performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals("Vertical scroll must not advance dates", before, advances) }
        assertTrue(scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
    }
}
