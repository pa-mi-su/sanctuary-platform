package app.sanctuary.android

import androidx.test.platform.app.InstrumentationRegistry
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sanctuary.android.ui.theme.SanctuaryTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BackNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun nativeLeftEdgeSwipeReturnsExactlyOneLayerAtATime() {
        val settings = mutableStateOf(true)
        val section = mutableStateOf(true)
        val document = mutableStateOf(true)
        var backActions = 0
        compose.setContent {
            SanctuaryTheme {
                Box(Modifier.fillMaxSize().testTag("screen")) {
                    Text("Home fixture")
                    SanctuarySlidePage(settings.value, {
                        backActions++
                        if (section.value) section.value = false else settings.value = false
                    }) { Text(if (section.value) "Support fixture" else "Settings fixture") }
                    if (document.value) SanctuaryModalSheet(onDismissRequest = {
                        backActions++
                        document.value = false
                    }, scrollContent = false) {
                        Box(Modifier.fillMaxSize().testTag("document")) { Text("Privacy fixture") }
                    }
                }
            }
        }
        fun edgeBack() {
            // Compose touch dispatch stays inside the app window. Inject through
            // Android's input manager so the real system edge-back recognizer runs.
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val metrics = instrumentation.targetContext.resources.displayMetrics
            val y = metrics.heightPixels / 2
            val end = (metrics.widthPixels * .44f).toInt()
            val command = instrumentation.uiAutomation.executeShellCommand("input swipe 1 $y $end $y 250")
            java.io.FileInputStream(command.fileDescriptor).use { it.readBytes() }
            command.close()
        }
        edgeBack()
        compose.waitUntil(5_000) { !document.value }
        compose.runOnIdle {
            assertFalse(document.value); assertTrue(section.value); assertTrue(settings.value)
            assertEquals(1, backActions)
        }
        edgeBack()
        compose.waitUntil(5_000) { !section.value }
        compose.runOnIdle {
            assertFalse(section.value); assertTrue(settings.value); assertEquals(2, backActions)
        }
        edgeBack()
        compose.waitUntil(5_000) { !settings.value }
        compose.runOnIdle { assertFalse(settings.value); assertEquals(3, backActions) }
    }
}
