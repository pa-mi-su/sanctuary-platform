package app.sanctuary.android

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GuestAccountWelcomeTest {
    @get:Rule val compose = createComposeRule()
    @Test fun accountActionsWorkAtLargeFontAndAreDisabledWhileLoading() {
        var busy by mutableStateOf(false)
        var logins = 0
        var registrations = 0
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                Box(Modifier.width(320.dp)) {
                    GuestAccountWelcome(busy, null, false, { logins++ }, { registrations++ })
                }
            }
        }
        compose.onNodeWithTag("guest-login").assertIsDisplayed().performClick()
        compose.onNodeWithTag("guest-register").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, logins); assertEquals(1, registrations); busy = true }
        compose.onNodeWithTag("guest-login").assertIsNotEnabled()
        compose.onNodeWithTag("guest-register").assertIsNotEnabled()
    }
}
