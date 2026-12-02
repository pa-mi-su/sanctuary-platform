package app.sanctuary.android

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.sanctuary.android.ui.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AccountUnlockDialogTest {
    @get:Rule val compose = createComposeRule()
    @Test fun savingAndReminderPromptRoutesToSignInAndRegister() {
        var selected: AuthStep? = null
        compose.setContent {
            AccountUnlockDialog({ selected = it }, {}, bodyKey = "accountRequired.body", promptTag = "account-required-prompt")
        }
        compose.onNodeWithTag("account-required-prompt").assertIsDisplayed()
        compose.onNodeWithText("Unlock with a free account").assertIsDisplayed()
        compose.onNodeWithText("Sign in").performClick()
        compose.runOnIdle { assertEquals(AuthStep.Login, selected) }
        compose.onNodeWithText("Register").performClick()
        compose.runOnIdle { assertEquals(AuthStep.Register, selected) }
    }
    @Test fun dismissalDoesNotSelectAnAccountAction() {
        var visible by mutableStateOf(true)
        var selections = 0
        compose.setContent {
            if (visible) AccountUnlockDialog({ selections++ }, { visible = false }, bodyKey = "accountRequired.body")
        }
        compose.onNodeWithText("Dismiss").performClick()
        compose.onNodeWithTag("sleep-unlock-prompt").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, selections) }
    }
    @Test fun localizedLargeTextKeepsDismissReachable() {
        var dismissed = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f),
                LocalSanctuaryStrings provides SanctuaryStrings(AppLanguage.Spanish)) {
                AccountUnlockDialog({}, { dismissed = true }, bodyKey = "accountRequired.body")
            }
        }
        compose.onNodeWithText("Ahora no").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(dismissed) }
    }

}
