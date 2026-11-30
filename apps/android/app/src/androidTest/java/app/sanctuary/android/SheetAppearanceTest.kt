package app.sanctuary.android

import android.view.Window
import android.graphics.Bitmap
import java.io.File
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import java.time.LocalDate
import androidx.activity.ComponentActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.sanctuary.android.ui.theme.SanctuaryBlue
import app.sanctuary.android.ui.theme.SanctuaryTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SheetAppearanceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun largeTextSearchAndAccountActionsStayBoundedAndRespectBusyState() {
        val busy = mutableStateOf(true)
        val label = "Wyszukaj świętych i rozpocznij kolejną modlitwę"
        var searches = 0
        var submissions = 0
        compose.setContent {
            SanctuaryTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1.6f)) {
                    Column(Modifier.width(320.dp).statusBarsPadding().padding(12.dp).testTag("actions")) {
                        CalendarSearchButton(label) { searches++ }
                        PrimaryButton("Sign in", busy.value) { submissions++ }
                        SecondaryButton("Go back", busy.value) { submissions++ }
                    }
                }
            }
        }
        compose.onNodeWithText("Sign in").assertIsNotEnabled()
        compose.onNodeWithText("Go back").assertIsNotEnabled()
        compose.onNodeWithText(label).performClick()
        compose.runOnIdle { assertEquals(1, searches); assertEquals(0, submissions); busy.value = false }
        compose.onNodeWithText("Sign in").assertIsEnabled().performClick()
        compose.onNodeWithText("Go back").assertIsEnabled().performClick()
        val parent = compose.onNodeWithTag("actions", useUnmergedTree = true).getUnclippedBoundsInRoot()
        for (text in listOf(label, "Sign in", "Go back")) {
            val bounds = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("Action exceeds container", bounds.left >= parent.left && bounds.right <= parent.right && bounds.bottom <= parent.bottom)
        }
        compose.runOnIdle { assertEquals(2, submissions) }
    }

    @Test fun longCalendarNamesStayInsideTilesAndDayCardsAtLargeFontSizes() {
        val width = mutableStateOf(320)
        val fontScale = mutableStateOf(1f)
        val names = listOf("The Commemoration of All the Faithful Departed", "Święty Józef Oblubieniec Najświętszej Maryi Panny", "Nuestra Señora de la Medalla Milagrosa", "VeryLongUnbrokenSaintNameWithoutSpaces", "Saint Catherine Labouré", "Saint Gregory the Wonderworker", "Our Lady of Perpetual Help Novena")
        compose.setContent {
            SanctuaryTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, fontScale.value)) {
                    Column(Modifier.width(width.value.dp).statusBarsPadding().navigationBarsPadding().padding(8.dp)) {
                        Text("Calendar layout QA")
                        Row(Modifier.fillMaxWidth()) {
                            names.forEachIndexed { index, name ->
                                CalendarEntryCell(index + 1, name, SanctuaryBlue, false, false, 60.dp,
                                    Modifier.weight(1f).testTag("cell:$index")) {}
                            }
                        }
                        Box(Modifier.testTag("day-card")) {
                            DayPreviewCard(LocalDate.of(2026, 11, 28), "Day name " + names[0], "", null, null,
                                showImage = false, onClick = {})
                        }
                    }
                }
            }
        }
        for (targetWidth in listOf(320, 360, 400)) for (scale in listOf(1f, 1.6f)) {
            compose.runOnIdle { width.value = targetWidth; fontScale.value = scale }
            compose.waitForIdle()
            names.forEachIndexed { index, name ->
                val tile = compose.onNodeWithTag("cell:$index", useUnmergedTree = true).getUnclippedBoundsInRoot()
                val text = compose.onNodeWithText(name, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue("Left padding at $targetWidth/$scale", text.left >= tile.left + 4.dp)
                assertTrue("Right padding at $targetWidth/$scale", text.right <= tile.right - 4.dp)
                assertTrue("Bottom padding at $targetWidth/$scale", text.bottom <= tile.bottom - 4.dp)
            }
            val card = compose.onNodeWithTag("day-card", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val name = compose.onNodeWithText("Day name " + names[0], useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(name.left >= card.left && name.right <= card.right && name.bottom <= card.bottom)
        }
        saveScreenshot("calendar-names-qa.png")
    }

    @Test fun modalUsesTransparentSystemBarsAndButtonsHaveOneBoundedSurface() {
        var dialogWindow: Window? = null
        val visible = mutableStateOf(true)
        var previousStatus = false
        compose.activityRule.scenario.onActivity { previousStatus = WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars }
        var primaryClicks = 0
        var secondaryClicks = 0
        compose.setContent {
            SanctuaryTheme {
                if (visible.value) SanctuaryModalSheet(onDismissRequest = {}) {
                    val view = LocalView.current
                    SideEffect { dialogWindow = (view.parent as? DialogWindowProvider)?.window }
                    PrimarySheetButton("Appearance primary") { primaryClicks++ }
                    SecondarySheetButton("Appearance secondary") { secondaryClicks++ }
                }
            }
        }
        compose.waitUntil(10_000) { dialogWindow != null }
        compose.runOnIdle {
            val window = dialogWindow!!
            assertEquals(0, window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            assertEquals(android.graphics.Color.TRANSPARENT, window.statusBarColor)
            assertEquals(android.graphics.Color.TRANSPARENT, window.navigationBarColor)
            assertTrue(WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
            assertTrue(WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView).isAppearanceLightStatusBars)
            if (android.os.Build.VERSION.SDK_INT >= 29) assertFalse(window.isStatusBarContrastEnforced)
        }
        val primary = compose.onNodeWithText("Appearance primary")
        val image = primary.captureToImage().toPixelMap()
        // Sample the button surface above the label; large text can cover
        // the old quarter-width, midline pixel.
        val interior = image[image.width / 2, image.height / 8]
        assertEquals(SanctuaryBlue.red, interior.red, 0.03f)
        assertEquals(SanctuaryBlue.green, interior.green, 0.03f)
        assertEquals(SanctuaryBlue.blue, interior.blue, 0.03f)
        val corner = image[0, 0]
        assertTrue("Oval corner must reveal the surrounding surface", kotlin.math.abs(corner.green - interior.green) > 0.1f)
        saveScreenshot("sheet-appearance-qa.png")
        primary.performClick()
        compose.onNodeWithText("Appearance secondary").performClick()
        compose.runOnIdle {
            assertEquals(1, primaryClicks)
            assertEquals(1, secondaryClicks)
            visible.value = false
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(previousStatus, WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView).isAppearanceLightStatusBars)
        }
    }
    private fun saveScreenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // System UI icon tint animations run outside Compose's test clock.
        android.os.SystemClock.sleep(500)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.cacheDir, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

}
