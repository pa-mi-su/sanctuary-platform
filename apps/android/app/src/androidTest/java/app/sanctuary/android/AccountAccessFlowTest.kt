package app.sanctuary.android

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Rule
import org.junit.Test

class AccountAccessFlowTest {
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    @After fun clear() { compose.runOnIdle { store.clear() } }

    private fun mount() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(application))[MainViewModel::class.java]
        compose.setContent {
            var landing by remember { mutableStateOf(true) }
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (landing) item(key = "identity") { androidx.compose.material3.Text("Welcome avatar") }
                    item(key = "account") {
                        AccountAccessScreen(SessionUiState(status = SessionStatus.SignedOut), model,
                            embedded = true, onLandingChange = { landing = it })
                    }
                }
            }
        }
    }

    @Test fun loginAndRecoveryStayOnTheirStepWhenAvatarDisappears() {
        mount()
        compose.onNodeWithTag("guest-login").performClick()
        compose.onNodeWithText("Welcome back").assertIsDisplayed()
        compose.onNodeWithText("Welcome avatar").assertDoesNotExist()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("demo@example.test")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("synthetic-only")
        compose.onNodeWithText("Forgot password?").performScrollTo().performClick()
        compose.onNodeWithText("Reset your password").assertIsDisplayed()
        compose.onNodeWithText("demo@example.test").assertExists()
        compose.onNodeWithText("Send reset code").assertIsEnabled()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Welcome back").assertIsDisplayed()
        check(compose.onAllNodes(hasSetTextAction())[1].fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text.isEmpty())
    }

    @Test fun registrationPreservesRequiredFieldsAndBackReturnsToWelcome() {
        mount()
        compose.onNodeWithTag("guest-register").performClick()
        compose.onNodeWithText("First name").assertIsDisplayed()
        compose.onNodeWithText("Create account").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Back").performScrollTo().performClick()
        compose.onNodeWithTag("guest-login").assertIsDisplayed()
        compose.onNodeWithText("Welcome avatar").assertIsDisplayed()
    }
}
