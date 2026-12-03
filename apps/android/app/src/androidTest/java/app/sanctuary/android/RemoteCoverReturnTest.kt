package app.sanctuary.android

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import kotlinx.coroutines.delay
import java.util.UUID
import coil3.memory.MemoryCache
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** Self-contained remote-image fixture; reads displayed pixels without changing image drawing. */
@OptIn(coil3.annotation.DelicateCoilApi::class)
class RemoteCoverReturnTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun loadedRemoteCoverIsPresentOnFirstFrameAfterTabReturn() = verifyReturn(false)
    @Test fun loadedRemoteCoverSurvivesSharedCacheEvictionWhileAway() = verifyReturn(true)

    @Test fun retainedArtworkIsBoundedAndDoesNotConfuseCoverRevisions() {
        val base = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImage()
        // Account for a larger decoded image without allocating megabytes in this test.
        val image = object : coil3.Image by base { override val size = 9 * 1024 * 1024L }
        val prefix = "https://covers.example.invalid/${UUID.randomUUID()}"
        CoverArtworkMemory.put("$prefix/v1", image)
        org.junit.Assert.assertNull(CoverArtworkMemory.get("$prefix/v2"))
        CoverArtworkMemory.put("$prefix/v2", image)
        CoverArtworkMemory.put("$prefix/v3", image)
        org.junit.Assert.assertNull(CoverArtworkMemory.get("$prefix/v1"))
        org.junit.Assert.assertNotNull(CoverArtworkMemory.get("$prefix/v3"))
    }

    private fun verifyReturn(evictSharedCache: Boolean) {
        val url = "https://covers.example.invalid/${UUID.randomUUID()}.jpg"
        val originalLoader = SingletonImageLoader.get(compose.activity)
        val fetches = AtomicInteger(0)
        val loader = ImageLoader.Builder(compose.activity).components {
            add(Fetcher.Factory<Uri> { data, _, _ ->
                if (!data.toString().startsWith("https://covers.example.invalid/")) null else Fetcher {
                    fetches.incrementAndGet()
                    // Re-reading/decoding a remote cover is asynchronous, including from disk.
                    delay(120)
                    val image = Bitmap.createBitmap(640, 416, Bitmap.Config.ARGB_8888)
                    image.eraseColor(android.graphics.Color.GREEN)
                    ImageFetchResult(image.asImage(), isSampled = false, dataSource = DataSource.NETWORK)
                }
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        try {
            var home by mutableStateOf(true)
            var returning = false
            var bounds = Rect()
            val frames = CopyOnWriteArrayList<Int>()
            val draws = AtomicInteger(0)
            val window = compose.activity.window
            compose.setContent {
                if (home) StableCoverImage(url, ContentScale.Crop,
                    Modifier.size(240.dp, 156.dp).background(Color.Magenta).testTag("remote-cover")
                        .onGloballyPositioned {
                            val b = it.boundsInWindow()
                            bounds = Rect(b.center.x.toInt(), b.center.y.toInt(), b.center.x.toInt()+1, b.center.y.toInt()+1)
                        }.drawWithContent {
                            drawContent()
                            if (returning && draws.getAndIncrement() < 8) {
                                window.decorView.postOnAnimation {
                                    val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                                    PixelCopy.request(window, bounds, bitmap, { result ->
                                        if (result == PixelCopy.SUCCESS) frames.add(bitmap.getPixel(0, 0))
                                        bitmap.recycle()
                                    }, Handler(Looper.getMainLooper()))
                                    window.decorView.invalidate()
                                }
                            }
                        })
            }
            fun center(): Color {
                val p = compose.onNodeWithTag("remote-cover").captureToImage().toPixelMap()
                return p[p.width / 2, p.height / 2]
            }
            compose.waitUntil(30_000) { loader.memoryCache?.get(MemoryCache.Key(url)) != null }
            compose.waitForIdle()
            val loaded = center()
            repeat(10) { cycle ->
                compose.runOnIdle { home = false }
                compose.waitForIdle()
                if (evictSharedCache) { loader.memoryCache?.clear(); System.gc() }
                val previousFrames = frames.size
                compose.runOnIdle { draws.set(0); returning = true; home = true }
                compose.waitUntil(10_000) { frames.size > previousFrames }
                assertEquals("Remote cover absent after tab-return cycle $cycle", loaded, center())
                compose.waitUntil(10_000) { loader.memoryCache?.get(MemoryCache.Key(url)) != null }
            }
            assertFalse("Blank displayed frames: $frames", frames.contains(android.graphics.Color.MAGENTA))
            if (evictSharedCache) org.junit.Assert.assertTrue("Exercise actual reloads after eviction", fetches.get() > 1)
        } finally {
            SingletonImageLoader.setUnsafe(originalLoader)
            loader.shutdown()
        }
    }
}
