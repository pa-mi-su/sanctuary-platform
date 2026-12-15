package app.sanctuary.api.content.service;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import app.sanctuary.api.calendar.rules.CalendarMath;
import app.sanctuary.api.calendar.model.TransferredFeastKey;
import app.sanctuary.api.calendar.service.TransferredFeastResolver;
import app.sanctuary.api.content.dto.SaintSummaryDto;
import app.sanctuary.api.content.support.SupportedLanguage;

/** U.S. devotional calendar, not a reconstruction of historical diocesan calendars. */
@Component
public class DatedSaintCalendar {
    private record Transfer(MonthDay customary, String slug, String englishName, LocalDate observed) {}
    private final TransferredFeastResolver transfers;
    public DatedSaintCalendar(TransferredFeastResolver transfers) { this.transfers = transfers; }

    public List<SaintSummaryDto> entries(LocalDate date, SupportedLanguage language,
                                         Function<MonthDay, List<SaintSummaryDto>> lookup,
                                         Function<MonthDay, List<SaintSummaryDto>> englishLookup) {
        int y = date.getYear();
        MonthDay day = MonthDay.from(date);
        var rules = List.of(
            new Transfer(MonthDay.of(1, 6), "01-06_saint_gertrude_of_delft", "The Epiphany of the Lord", CalendarMath.epiphany(y)),
            new Transfer(MonthDay.of(3, 19), "03-19_saint_joseph", "Saint Joseph, Spouse of the Blessed Virgin Mary", transfers.resolve(TransferredFeastKey.ST_JOSEPH, y)),
            new Transfer(MonthDay.of(3, 25), "03-25_the_annunciation_of_the_lord", "The Annunciation of the Lord", transfers.resolve(TransferredFeastKey.ANNUNCIATION, y)),
            new Transfer(MonthDay.of(6, 24), "06-24_saint_john_the_baptist", "The Nativity of Saint John the Baptist", transfers.resolve(TransferredFeastKey.NATIVITY_OF_JOHN, y)),
            new Transfer(MonthDay.of(12, 8), "12-08_the_immaculate_conception_of_the_blessed_virgin_mary", "The Immaculate Conception of the Blessed Virgin Mary", transfers.resolve(TransferredFeastKey.IMMACULATE_CONCEPTION, y))
        );
        for (var rule : rules) {
            if (rule.customary().equals(MonthDay.from(rule.observed()))) continue;
            if (!date.equals(rule.observed()) && !day.equals(rule.customary())) continue;
            var candidates = lookup.apply(rule.customary());
            var identities = language == SupportedLanguage.EN ? candidates : englishLookup.apply(rule.customary());
            if (identities.stream().noneMatch(s -> s.slug().equals(rule.slug()) && s.name().equalsIgnoreCase(rule.englishName()))) break;
            var feast = candidates.stream().filter(s -> s.slug().equals(rule.slug())).findFirst();
            if (feast.isEmpty()) break; // Other installations may curate a different row on this date.
            String formatted = rule.observed().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                    .withLocale(Locale.forLanguageTag(language.code())));
            if (date.equals(rule.observed())) return List.of(withLabel(feast.get(), formatted, null));
            // Do not assign the displaced saint a fictitious feast day. On the customary
            // day retain the devotional card and explicitly identify the actual observance.
            String note = switch (language) {
                case EN -> "Observed this year: ";
                case ES -> "Este año se celebra el ";
                case PL -> "W tym roku obchodzimy: ";
            };
            String observanceNote = note + formatted;
            // Preserve feastLabel for older clients; new cards render only the explicit note.
            return candidates.stream().map(s -> s.slug().equals(rule.slug())
                ? withLabel(s, observanceNote, observanceNote) : s).toList();
        }
        return lookup.apply(day);
    }

    private SaintSummaryDto withLabel(SaintSummaryDto s, String label, String observanceNote) {
        return new SaintSummaryDto(s.id(), s.slug(), s.name(), s.feastMonth(), s.feastDay(), label,
            s.summary(), s.imageUrl(), s.patronages(), s.intentions(), observanceNote);
    }
}
