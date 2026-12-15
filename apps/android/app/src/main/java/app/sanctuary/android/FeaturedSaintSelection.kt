package app.sanctuary.android

import app.sanctuary.android.data.SaintSummary
import kotlin.random.Random

internal fun selectFeaturedSaint(saints: List<SaintSummary>, currentId: String? = null, random: Random = Random.Default, excludingId: String? = null): SaintSummary? {
    val eligible = saints.filter {
        it.id.isNotBlank() && it.slug.isNotBlank() && it.name.isNotBlank() &&
            (it.imageUrl?.startsWith("https://") == true || it.imageUrl?.startsWith("http://") == true)
    }.distinctBy { it.id }
    return eligible.firstOrNull { it.id == currentId }
        ?: eligible.filter { it.id != excludingId }.ifEmpty { eligible }.randomOrNull(random)
}

internal fun selectDailyFeaturedSaint(saints: List<SaintSummary>, today: String, savedDay: String?, savedId: String?): SaintSummary? =
    selectFeaturedSaint(saints, currentId = savedId.takeIf { savedDay == today },
        excludingId = savedId.takeIf { savedDay != today })

internal fun millisUntilFeaturedSaintMidnight(now: java.time.ZonedDateTime): Long =
    java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis().coerceAtLeast(1)
