package app.sanctuary.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sanctuary.android.data.SaintSummary
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            "Daily Mass Readings" to HomeAction.Daily, "Prayers" to HomeAction.Prayers,
            "Patronage" to HomeAction.Patronage, "Intentions" to HomeAction.Intentions,
            "Rosary" to HomeAction.Rosary
        )
        features.forEach { (label, destination) ->
            compose.onNodeWithContentDescription(label).performClick().assertIsSelected()
            compose.onNodeWithText(if (destination == HomeAction.Daily) "Read the readings" else "Browse").performClick()
            compose.runOnIdle { assertEquals(destination, opened) }
        }
        compose.onNodeWithContentDescription("Pause carousel").performClick()
        compose.onNodeWithContentDescription("Resume carousel").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Pause carousel").assertIsDisplayed()
    }

    @Test fun recommendedMysteriesUseTheExistingRosarySlide() {
        var opened: HomeAction? = null
        compose.setContent {
            MaterialTheme {
                HomeFeaturedCarousel(isObscured = true, onOpen = { opened = it },
                    rosarySlug = "rosary_sorrowful_mysteries")
            }
        }
        compose.onNodeWithContentDescription("Today’s Rosary").performClick().assertIsSelected()
        compose.onNodeWithText("Sorrowful Mysteries").assertIsDisplayed()
        compose.onNodeWithText("Pray the Rosary").performClick()
        compose.runOnIdle { assertEquals(HomeAction.Rosary, opened) }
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
        compose.onNodeWithContentDescription("Daily Mass Readings").assertIsSelected()
    }

    @Test fun sevenDotsStayCenteredAndSeparateFromPlaybackAt320dp() {
        val saint = SaintSummary("one", "one", "Saint One", "", null,
            "file:///android_asset/home_editorial/welcome.png")
        var opened: String? = null
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    HomeFeaturedCarousel(isObscured = true, onOpen = {}, featuredSaint = saint,
                        onOpenSaint = { opened = it })
                }
            }
        }
        val controls = compose.onNodeWithTag("home-carousel-controls").fetchSemanticsNode().boundsInRoot
        val dots = compose.onNodeWithTag("home-carousel-dots").fetchSemanticsNode().boundsInRoot
        val playback = compose.onNodeWithTag("home-carousel-playback").fetchSemanticsNode().boundsInRoot
        assertEquals(controls.center.x, dots.center.x, 1f)
        assertTrue(dots.left >= controls.left && dots.right <= playback.left)
        assertTrue(playback.right <= controls.right)
        compose.onNodeWithContentDescription("Saint One").performClick().assertIsSelected()
        compose.onNodeWithText("From the Saints Calendar").assertIsDisplayed()
        compose.onNodeWithText("Saint One").performClick()
        compose.runOnIdle { assertEquals("one", opened) }
    }
}
