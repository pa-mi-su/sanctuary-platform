package app.sanctuary.android

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test

class DetailFavoriteHeartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun iconOnlyHeartReflectsChangesAndRetainsTouchTarget() {
        val strings = app.sanctuary.android.ui.SanctuaryStrings(app.sanctuary.android.ui.AppLanguage.English)
        val add = strings.t("detail.favorite.add")
        val saved = strings.t("detail.favorite.saved")
        compose.setContent {
            val favorite = remember { mutableStateOf(false) }
            DetailFavoriteHeart(favorite.value) { favorite.value = !favorite.value }
        }
        compose.onNodeWithText(add).assertDoesNotExist()
        compose.onNodeWithContentDescription(add).assertIsNotSelected()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(saved).assertDoesNotExist()
        compose.onNodeWithContentDescription(saved).assertIsSelected().performClick()
        compose.onNodeWithContentDescription(add).assertIsNotSelected()
    }
}
