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
            if (visible) StableCoverImage(url, ContentScale.Crop, Modifier.size(120.dp).testTag("cover"))
        }
        // The local artwork is asynchronous on the first load.
        compose.waitUntil(10_000) {
            val pixels = compose.onNodeWithTag("cover").captureToImage().toPixelMap()
            val color = pixels[40,40]
            color.alpha > 0f && color.red > 0.02f && color.red < 0.98f
                && kotlin.math.abs(color.red - color.blue) > 0.01f
        }
        val before = compose.onNodeWithTag("cover").captureToImage().toPixelMap()[40,40]
        compose.runOnIdle { url = "file:///does-not-exist.png" }
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithTag("cover").captureToImage().toPixelMap()[40,40])
        compose.runOnIdle { visible = false; url = asset }
        compose.waitForIdle()
        compose.runOnIdle { visible = true }
        compose.waitForIdle()
        assertTrue(compose.onNodeWithTag("cover").captureToImage().toPixelMap()[40,40].alpha > 0f)
    }
}
