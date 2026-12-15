package app.sanctuary.android

import app.sanctuary.android.data.*
import org.junit.Assert.*
import org.junit.Test

class MeLibraryTest {
    @Test fun sameIdAcrossTypesKeepsItsOwnArtworkAndCanonicalDestination() {
        val state = NovenaProgressUiState(
            favorites = listOf(
                UserFavorite(FavoriteItemType.Novena, "same", "2026-12-01T10:00:00Z"),
                UserFavorite(FavoriteItemType.Saint, "same", "2026-12-01T11:00:00Z"),
                UserFavorite(FavoriteItemType.Prayer, "same", "2026-12-01T12:00:00Z")),
            novenaTitles = mapOf("same" to "Novena"),
            saintNames = mapOf("same" to "Saint"), saintSlugs = mapOf("same" to "saint-slug"),
            prayerTitles = mapOf("same" to "Prayer"), prayerSlugs = mapOf("same" to "prayer-slug"),
            novenaImages = mapOf("same" to "/novena.png"),
            saintImages = mapOf("same" to "/saint.png"), prayerImages = mapOf("same" to "/prayer.png"))
        val entries = state.libraryEntries()
        assertEquals(listOf("Prayer", "Saint", "Novena"), entries.map { it.title })
        assertEquals(listOf("prayer-slug", "saint-slug", "same"), entries.map { it.destination })
        assertEquals(listOf("/prayer.png", "/saint.png", "/novena.png"), entries.map { it.imageUrl })
    }

    @Test fun progressCountsOnlyDistinctCompletedDaysInsideTheNovena() {
        assertEquals(0, completedLibraryDays(emptyList(), 9))
        assertEquals(1, completedLibraryDays(listOf(1), 9)) // Day 2 is 1 completed day.
        assertEquals(2, completedLibraryDays(listOf(0, 1, 1, 2, 10), 9))
        assertEquals(9, completedLibraryDays((1..9).toList(), 9))
    }
}
