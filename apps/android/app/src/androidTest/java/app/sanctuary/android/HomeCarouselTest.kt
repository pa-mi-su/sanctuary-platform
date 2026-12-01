package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Carousel controls in isolation, without accounts, API requests, or activity bootstrap. */
class HomeCarouselTest {
    @get:Rule val compose = createComposeRule()

    @Test fun everyFeatureOpensItsExistingDestination() {
        var opened: HomeAction? = null
        compose.setContent {
            MaterialTheme { HomeFeaturedCarousel(isObscured = true, onOpen = { opened = it }) }
        }
        val features = listOf(
            "Daily" to HomeAction.Daily, "Prayers" to HomeAction.Prayers,
            "Patronage" to HomeAction.Patronage, "Intentions" to HomeAction.Intentions,
            "Rosary" to HomeAction.Rosary
        )
        features.forEach { (label, destination) ->
            compose.onNodeWithContentDescription(label).performClick().assertIsSelected()
            compose.onNodeWithText("Open details").performClick()
            compose.runOnIdle { assertEquals(destination, opened) }
        }
        compose.onNodeWithContentDescription("Pause carousel").performClick()
        compose.onNodeWithContentDescription("Resume carousel").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Pause carousel").assertIsDisplayed()
    }

    @Test fun swipingLoopsInBothDirectionsFromWelcome() {
        compose.setContent {
            MaterialTheme { HomeFeaturedCarousel(isObscured = true, onOpen = {}) }
        }
        compose.onNodeWithTag("home-featured-pager").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Rosary").assertIsSelected()
        compose.onNodeWithTag("home-featured-pager").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Welcome to your sanctuary").assertIsSelected()
        compose.onNodeWithTag("home-featured-pager").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Daily").assertIsSelected()
    }
}
