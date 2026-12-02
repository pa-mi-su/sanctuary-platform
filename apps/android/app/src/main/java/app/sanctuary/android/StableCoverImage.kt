package app.sanctuary.android

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/** Preserve decoded artwork during ticket renewal; never used for audio. */
@Composable
internal fun StableCoverImage(url: String, contentScale: ContentScale, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var previousKey by remember { mutableStateOf(url) }
    var previousPainter by remember { mutableStateOf<Painter?>(null) }
    val request = remember(context, url, previousKey) {
        ImageRequest.Builder(context).data(url).memoryCacheKey(url)
            .placeholderMemoryCacheKey(previousKey).crossfade(false).build()
    }
    AsyncImage(model = request, contentDescription = null, contentScale = contentScale,
        modifier = modifier, placeholder = previousPainter, error = previousPainter,
        onSuccess = { previousKey = url; previousPainter = it.painter })
}
