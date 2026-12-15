package app.sanctuary.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.sanctuary.android.data.FavoriteItemType
import org.junit.Assert.assertEquals
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import app.sanctuary.android.data.*
import android.content.ContentValues
import android.provider.MediaStore
import org.junit.Rule
import org.junit.Test

class MeLibraryLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val entries = listOf(
        MeLibraryEntry("one", FavoriteItemType.Novena, "Our Lady of Guadalupe Novena", null, "guadalupe"),
        MeLibraryEntry("two", FavoriteItemType.Saint, "Saint Catherine of Alexandria", null, "catherine"),
        MeLibraryEntry("three", FavoriteItemType.Prayer, "The Chaplet of Divine Mercy", null, "chaplet"))

    private fun capture(name: String) {
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SanctuaryMeQA")
        }
        val uri = checkNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        checkNotNull(context.contentResolver.openOutputStream(uri)).use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun activeNovenaShowsCompletedProgressAndResumesTheCorrectItem() {
        var opened = ""
        val progress = NovenaProgressUiState(
            commitments = listOf(UserNovenaCommitment("guadalupe", "2026-11-30", 2, listOf(1),
                ReminderConfig(false, null, null, "America/New_York"), CommitmentStatus.Active, "2026-12-01")),
            favorites = listOf(UserFavorite(FavoriteItemType.Novena, "guadalupe", "2026-12-01"),
                UserFavorite(FavoriteItemType.Saint, "catherine", "2026-11-30")),
            novenaTitles = mapOf("guadalupe" to "Our Lady of Guadalupe Novena"),
            novenaDurations = mapOf("guadalupe" to 9), saintNames = mapOf("catherine" to "Saint Catherine of Alexandria"))
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().background(Color(0xFF081F2D)).padding(16.dp).verticalScroll(rememberScrollState())) {
                    MeLibrary(progress, onOpenNovena = { opened = it }, onOpenSaint = {}, onOpenPrayer = {})
                }
            }
        }
        compose.onNodeWithText("Day 2 / 9").assertIsDisplayed()
        compose.onNodeWithContentDescription("Days completed").assert(
            SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "1 / 9"))
        capture("me-library-overview.png")
        compose.onNodeWithText("Day 2 / 9").performClick()
        compose.runOnIdle { assertEquals("guadalupe", opened) }
    }

    @Test fun filtersAndFullListKeepEveryFavoriteReachable() {
        var opened = ""
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().background(Color(0xFF081F2D)).padding(16.dp).verticalScroll(rememberScrollState())) {
                    MeFavoritesLibrary(entries) { opened = it.destination }
                }
            }
        }
        compose.onNodeWithTag("library-shelf").assertExists()
        capture("me-library-shelf.png")
        compose.onNodeWithTag("library-filter-Saint").performClick()
        compose.onNodeWithText("Saint Catherine of Alexandria").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("catherine", opened) }
        compose.onNodeWithText("See all").performClick()
        compose.onNodeWithTag("library-list").assertExists()
        compose.onNodeWithTag("library-filter-All").performClick()
        capture("me-library-list.png")
        compose.onNodeWithText("The Chaplet of Divine Mercy").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("chaplet", opened) }
        compose.onNodeWithText("Show carousel").performScrollTo().performClick()
        compose.onNodeWithTag("library-shelf").assertExists()
    }

    @Test fun largerTextUsesAReadableListAutomatically() {
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                    Column(Modifier.fillMaxSize().background(Color(0xFF081F2D)).padding(16.dp).verticalScroll(rememberScrollState())) {
                        MeFavoritesLibrary(entries) {}
                    }
                }
            }
        }
        compose.onNodeWithTag("library-list").assertExists()
        capture("me-library-large-text.png")
        compose.onNodeWithTag("library-shelf").assertDoesNotExist()
        compose.onNodeWithText("The Chaplet of Divine Mercy").performScrollTo().assertIsDisplayed()
    }
}
