package app.sanctuary.android

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StableCoverImageTest {
    @get:Rule val compose = createComposeRule()

    @Test fun coverRemainsVisibleWhenRenewalFailsAndAfterReturningHome() {
        val asset = "file:///android_asset/home_editorial/scripture.png"
        var url by mutableStateOf(asset)
        var visible by mutableStateOf(true)
        compose.setContent {
            if (visible) StableCoverImage(url, ContentScale.Crop, Modifier.size(120.dp).background(Color.Magenta).testTag("cover"))
        }
        fun center(): Color {
            val pixels = compose.onNodeWithTag("cover").captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 2]
        }
        // A bright sentinel makes an empty painter distinguishable from the real image.
        compose.waitUntil(10_000) { center() != Color.Magenta }
        val before = center()
        compose.runOnIdle { url = "file:///does-not-exist.png" }
        compose.waitForIdle()
        assertEquals(before, center())
        compose.runOnIdle { visible = false; url = asset }
        compose.waitForIdle()
        compose.runOnIdle { visible = true }
        compose.waitForIdle()
        assertEquals(before, center())
    }
}
