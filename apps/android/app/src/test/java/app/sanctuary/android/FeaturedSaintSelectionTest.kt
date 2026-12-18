package app.sanctuary.android

import app.sanctuary.android.data.SaintSummary
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class FeaturedSaintSelectionTest {
    private fun saint(id: String, image: String? = "https://example.com/$id.jpg") =
        SaintSummary(id, id, "Saint $id", "", null, image)

    @Test fun noEligibleSaintDoesNotCreateASlide() {
        assertNull(selectFeaturedSaint(emptyList()))
        assertNull(selectFeaturedSaint(listOf(saint("missing", null), saint("local", "file:///missing"))))
    }

    @Test fun selectionComesFromSaintsWithPhotos() {
        val selected = selectFeaturedSaint(listOf(saint("missing", null), saint("available")), random = Random(7))
        assertEquals("available", selected?.id)
    }

    @Test fun currentSaintRemainsStableAndGetsLocalizedUpdates() {
        val updated = saint("chosen").copy(name = "Święty")
        assertEquals(updated, selectFeaturedSaint(listOf(saint("other"), updated), currentId = "chosen"))
    }

    @Test fun randomSelectionCanReachDifferentSaints() {
        val saints = listOf(saint("one"), saint("two"), saint("three"))
        val selected = (0..30).mapNotNull { selectFeaturedSaint(saints, random = Random(it))?.id }.toSet()
        assertEquals(setOf("one", "two", "three"), selected)
    }

    @Test fun savedChoiceSurvivesRelaunchForTheSameLocalDay() {
        val saints = listOf(saint("one"), saint("two"))
        assertEquals("one", selectDailyFeaturedSaint(saints, "2026-11-30", "2026-11-30", "one")?.id)
    }

    @Test fun localDateRolloverChoosesAnotherSaintWhenPossible() {
        assertEquals("two", selectDailyFeaturedSaint(listOf(saint("one"), saint("two")),
            "2026-12-01", "2026-11-30", "one")?.id)
        assertEquals("one", selectDailyFeaturedSaint(listOf(saint("one")),
            "2026-12-01", "2026-11-30", "one")?.id)
    }

    @Test fun nextMidnightFollowsLocalZoneAndDaylightSaving() {
        val zone = java.time.ZoneId.of("America/New_York")
        val spring = java.time.ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, zone)
        val fall = java.time.ZonedDateTime.of(2026, 11, 1, 0, 0, 0, 0, zone)
        assertEquals(23 * 60 * 60 * 1000L, millisUntilFeaturedSaintMidnight(spring))
        assertEquals(25 * 60 * 60 * 1000L, millisUntilFeaturedSaintMidnight(fall))
        assertEquals(1000L, millisUntilFeaturedSaintMidnight(fall.withHour(23).withMinute(59).withSecond(59)))
    }
}
