package app.sanctuary.android.data

data class SleepStory(val id: String, val slug: String, val title: String, val imageUrl: String, val audioUrl: String,
    val kind: String? = "story", val scriptureReference: String? = "", val bibleTranslation: String? = "", val description: String? = null, val transcript: String? = null, val availability: String? = null, val transcriptLanguage: String? = null) {
    val isPlayable: Boolean get() = (kind == null || kind in setOf("story", "scripture")) && listOf(imageUrl, audioUrl).all { value ->
        runCatching { java.net.URI(value).let { it.scheme == "https" && !it.host.isNullOrBlank() } }.getOrDefault(false)
    } && (kind != "scripture" || (!scriptureReference.isNullOrBlank() && !bibleTranslation.isNullOrBlank()))
}
