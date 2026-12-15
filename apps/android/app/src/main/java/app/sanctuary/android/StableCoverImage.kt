package app.sanctuary.android

import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.SuccessResult
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.Image
import coil3.compose.asPainter

/** Public decoded covers survive Home disposal independently of Coil's general image cache.
 * Store images, not painters/contexts, and bound their total decoded size.
 * Full URLs identify immutable media revisions; a changed cover must not reuse old artwork.
 */
internal object CoverArtworkMemory {
    private val images = object : LruCache<String, Image>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Image): Int =
            value.size.coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
    }
    fun get(url: String): Image? = images.get(url)
    fun put(url: String, image: Image) {
        // Bundled artwork doesn't need a second cache; animated images aren't shareable.
        if ((url.startsWith("https://") || url.startsWith("http://")) && image.shareable && image.size <= images.maxSize()) {
            images.put(url, image)
        }
    }
}

/** Preserve decoded artwork during ticket renewal; never used for audio. */
@Composable
internal fun StableCoverImage(url: String, contentScale: ContentScale, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var previousKey by remember { mutableStateOf(url) }
    var previousPainter by remember { mutableStateOf<Painter?>(CoverArtworkMemory.get(url)?.asPainter(context)) }
    val request = remember(context, url, previousKey) {
        ImageRequest.Builder(context).data(url).memoryCacheKey(url)
            .placeholderMemoryCacheKey(previousKey).crossfade(false)
            .apply { if (url.startsWith("https://") || url.startsWith("http://")) size(1024) }
            .build()
    }
    Box(modifier) {
        // AsyncImage starts in Empty before its request's placeholder is installed.
        // Draw retained artwork underneath from the very first returning frame.
        previousPainter?.let {
            Image(painter = it, contentDescription = null, contentScale = contentScale,
                modifier = Modifier.matchParentSize())
        }
        AsyncImage(model = request, contentDescription = null, contentScale = contentScale,
            modifier = Modifier.fillMaxSize(), placeholder = previousPainter, error = previousPainter,
            onSuccess = {
                CoverArtworkMemory.put(url, it.result.image)
                previousKey = url
                previousPainter = it.painter
            })
    }
}

/** Warm the same shared Coil disk/memory caches before lazy shelf cards appear. */
@Composable
internal fun PrefetchSleepCovers(urls: List<String>) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(urls) {
        val loader = SingletonImageLoader.get(context)
        urls.distinct().chunked(3).forEach { batch ->
            coroutineScope {
                batch.forEach { url ->
                    launch {
                        val result = loader.execute(ImageRequest.Builder(context).data(url)
                            .memoryCacheKey(url).size(1024).build())
                        if (result is SuccessResult) CoverArtworkMemory.put(url, result.image)
                    }
                }
            }
        }
    }
}
