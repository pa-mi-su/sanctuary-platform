package app.sanctuary.android

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test

class DetailFavoriteHeartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reminderStaysCenteredOnNarrowScreensAtDoubleTextSize() {
        var opened = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Box(Modifier.width(320.dp)) {
                    DetailActionRow(false, {}, {}) {
                        DetailAction(Icons.Filled.NotificationsNone, "Remind me", onClick = { opened = true })
                    }
                }
            }
        }
        val save = compose.onNodeWithContentDescription("Add to Favorites").getUnclippedBoundsInRoot()
        val share = compose.onNodeWithContentDescription("Share").getUnclippedBoundsInRoot()
        val bell = compose.onNodeWithContentDescription("Remind me")
        val middle = bell.getUnclippedBoundsInRoot()
        org.junit.Assert.assertEquals((save.left.value + share.right.value) / 2,
            (middle.left.value + middle.right.value) / 2, 1f)
        bell.assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { org.junit.Assert.assertTrue(opened) }
    }

    @Test fun labeledActionsReflectChangesAndRetainTouchTargets() {
        val strings = app.sanctuary.android.ui.SanctuaryStrings(app.sanctuary.android.ui.AppLanguage.English)
        val add = strings.t("detail.favorite.add")
        val saved = strings.t("detail.favorite.saved")
        var shares = 0
        compose.setContent {
            val favorite = remember { mutableStateOf(false) }
            DetailActionRow(favorite.value, { favorite.value = !favorite.value }, { shares++ })
        }
        compose.onNodeWithText(add).assertDoesNotExist()
        compose.onNodeWithContentDescription(add).assertIsNotSelected()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(saved).assertDoesNotExist()
        compose.onNodeWithContentDescription(saved).assertIsSelected().performClick()
        compose.onNodeWithContentDescription(add).assertIsNotSelected()
        compose.onNodeWithContentDescription("Share").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, shares) }
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
    }
}
