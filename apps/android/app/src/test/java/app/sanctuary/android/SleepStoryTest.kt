package app.sanctuary.android

import app.sanctuary.android.data.SleepStory
import org.junit.Assert.*
import org.junit.Test

class SleepStoryTest {
    private val story = SleepStory("one", "one", "One", "https://example.org/cover.jpg", "https://example.org/audio.mp3")
    @Test fun legacyJsonWithoutNewFieldsStillPlays() {
        val decoded = com.google.gson.Gson().fromJson("""{"id":"one","slug":"one","title":"One","imageUrl":"https://example.org/cover.jpg","audioUrl":"https://example.org/audio.mp3"}""", SleepStory::class.java)
        assertTrue(decoded.isPlayable)
    }
    @Test fun placeholdersAndUnsafeMediaCannotPlay() {
        assertTrue(story.isPlayable)
        assertFalse(story.copy(audioUrl = "").isPlayable)
        assertFalse(story.copy(audioUrl = "file:///audio.mp3").isPlayable)
        assertFalse(story.copy(imageUrl = "https:///no-host").isPlayable)
        assertFalse(story.copy(kind = "unknown").isPlayable)
    }
    @Test fun scriptureRequiresPassageAndTranslation() {
        val scripture = story.copy(kind = "scripture")
        assertFalse(scripture.isPlayable)
        assertFalse(scripture.copy(scriptureReference = "Psalm 23").isPlayable)
        assertTrue(scripture.copy(scriptureReference = "Psalm 23", bibleTranslation = "Approved test translation").isPlayable)
    }
}
