package app.sanctuary.api.content.service;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.junit.jupiter.api.Assertions.*;
import app.sanctuary.api.calendar.service.TransferredFeastResolver;
import app.sanctuary.api.content.dto.SaintSummaryDto;
import app.sanctuary.api.content.support.SupportedLanguage;

class DatedSaintCalendarTest {
    private final DatedSaintCalendar calendar = new DatedSaintCalendar(new TransferredFeastResolver());
    private SaintSummaryDto saint(String slug, String name) {
        return new SaintSummaryDto(slug, slug, name, 3, 25, "original label", "bio", "photo", List.of(), List.of());
    }
    @ParameterizedTest @EnumSource(SupportedLanguage.class)
    void transferKeepsTheLocalizedRecordAndDoesNotRewriteTheCatalogue(SupportedLanguage language) {
        var english = saint("03-25_the_annunciation_of_the_lord", "The Annunciation of the Lord");
        String name = switch(language) {
            case EN -> english.name(); case ES -> "La Anunciación del Señor"; case PL -> "Zwiastowanie Pańskie";
        };
        var localized = saint(english.slug(), name);
        var fallback = saint("vincent", "Vincent");
        Function<MonthDay,List<SaintSummaryDto>> lookup = key -> List.of(key.equals(MonthDay.of(3,25)) ? localized : fallback);
        var observed = calendar.entries(LocalDate.of(2027,4,5), language, lookup, k -> List.of(english)).getFirst();
        assertEquals(localized.slug(), observed.slug());
        assertEquals(localized.name(), observed.name());
        assertEquals(localized.imageUrl(), observed.imageUrl());
        assertTrue(observed.feastLabel().contains("2027"));
        assertNull(observed.observanceNote(), "The actual observance date is already in the header");
        var customary = calendar.entries(LocalDate.of(2027,3,25), language, lookup, k -> List.of(english)).getFirst();
        assertNotEquals(observed.feastLabel(), customary.feastLabel());
        assertTrue(customary.feastLabel().contains(observed.feastLabel()));
        assertEquals(customary.feastLabel(), customary.observanceNote());
        assertNull(fallback.observanceNote());
        assertSame(fallback, calendar.entries(LocalDate.of(2026,4,5), language, lookup, k -> List.of(english)).getFirst());
    }
    @ParameterizedTest @EnumSource(SupportedLanguage.class)
    void customaryEpiphanyGetsAnExplanationButSaintAndrewDoesNot(SupportedLanguage lang) {
        var epiphany = saint("01-06_saint_gertrude_of_delft", "The Epiphany of the Lord");
        var andrew = new SaintSummaryDto("andrew", "andrew", "Saint Andrew the Apostle", 11, 30,
            "The Thirtieth Day of November", "", null, List.of(), List.of());
        Function<MonthDay,List<SaintSummaryDto>> lookup = key -> List.of(key.equals(MonthDay.of(1,6)) ? epiphany : andrew);
        assertNull(calendar.entries(LocalDate.of(2026,11,30), lang, lookup, lookup).getFirst().observanceNote());
        var actual = calendar.entries(LocalDate.of(2027,1,3), lang, lookup, lookup).getFirst();
        assertNull(actual.observanceNote());
        String prefix = switch (lang) {
            case EN -> "Observed this year: "; case ES -> "Este año se celebra el "; case PL -> "W tym roku obchodzimy: ";
        };
        assertEquals(prefix + actual.feastLabel(),
            calendar.entries(LocalDate.of(2027,1,6), lang, lookup, lookup).getFirst().observanceNote());
    }
    @ParameterizedTest @EnumSource(SupportedLanguage.class)
    void anOldSlugAloneMustNeverMoveAnUnrelatedSaint(SupportedLanguage language) {
        var gertrude = saint("01-06_saint_gertrude_of_delft", "Saint Gertrude of Delft");
        var fallback = saint("fallback", "Other saint");
        assertSame(fallback, calendar.entries(LocalDate.of(2027,1,3), language,
            key -> List.of(key.equals(MonthDay.of(1,6)) ? gertrude : fallback), k -> List.of(gertrude)).getFirst());
    }
}
