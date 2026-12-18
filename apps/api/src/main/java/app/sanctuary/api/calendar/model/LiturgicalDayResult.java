package app.sanctuary.api.calendar.model;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

public record LiturgicalDayResult(
    LocalDate date,
    LiturgicalSeason season,
    String primaryRank,
    List<String> observances,
    URI readingsUrl,
    RankType rankType
) {
    /** Suggested devotional schedule, following the USCCB's How to Pray the Rosary. */
    public String getRosaryPrayerSlug() {
        return switch (date.getDayOfWeek()) {
            case MONDAY, SATURDAY -> "rosary_joyful_mysteries";
            case TUESDAY, FRIDAY -> "rosary_sorrowful_mysteries";
            case WEDNESDAY -> "rosary_glorious_mysteries";
            case THURSDAY -> "rosary_luminous_mysteries";
            case SUNDAY -> switch (season) {
                case ADVENT -> "rosary_joyful_mysteries";
                case LENT -> "rosary_sorrowful_mysteries";
                default -> "rosary_glorious_mysteries";
            };
        };
    }
}
