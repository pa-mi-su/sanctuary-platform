package app.sanctuary.api.calendar.service;

import java.net.URI;
import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import app.sanctuary.api.calendar.model.LiturgicalDayResult;
import app.sanctuary.api.calendar.model.LiturgicalSeason;
import app.sanctuary.api.calendar.model.RankType;
import app.sanctuary.api.calendar.model.TransferredFeastKey;
import app.sanctuary.api.calendar.rules.CalendarMath;
import app.sanctuary.api.calendar.rules.GregorianComputus;

@Service
public class LiturgicalCalendarService {

    private static final Map<RankType, Integer> RANK_PRIORITY = new EnumMap<>(RankType.class);

    static {
        RANK_PRIORITY.put(RankType.WEEKDAY, 0);
        RANK_PRIORITY.put(RankType.OPTIONAL_MEMORIAL, 1);
        RANK_PRIORITY.put(RankType.MEMORIAL, 2);
        RANK_PRIORITY.put(RankType.FEAST, 3);
        RANK_PRIORITY.put(RankType.SUNDAY, 4);
        RANK_PRIORITY.put(RankType.SOLEMNITY, 5);
        RANK_PRIORITY.put(RankType.TRIDUUM, 6);
    }

    private final SeasonResolver seasonResolver;
    private final TransferredFeastResolver transferredFeastResolver;

    public LiturgicalCalendarService(SeasonResolver seasonResolver, TransferredFeastResolver transferredFeastResolver) {
        this.seasonResolver = seasonResolver;
        this.transferredFeastResolver = transferredFeastResolver;
    }

    public LiturgicalDayResult getLiturgicalDay(LocalDate date) {
        return getLiturgicalDay(date, false);
    }

    public LiturgicalDayResult getLiturgicalDay(LocalDate date, boolean ascensionThursday) {
        Entry entry = resolveEntry(date, ascensionThursday);
        return new LiturgicalDayResult(
            date,
            entry.season(),
            entry.rank(),
            List.of(entry.rank()),
            URI.create(readingsUrl(date)),
            entry.rankType()
        );
    }

    public LiturgicalSeason getSeason(LocalDate date) {
        return seasonResolver.getSeason(date);
    }

    public String getPrimaryObservance(LocalDate date) {
        return resolveEntry(date, false).rank();
    }

    private Entry resolveEntry(LocalDate date, boolean ascensionThursday) {
        int year = date.getYear();
        Entry entry = fallbackEntry(date);

        entry = higherPriority(entry, maybe(date, LocalDate.of(year, 1, 1), "Mary, the Holy Mother of God", LiturgicalSeason.CHRISTMAS, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, CalendarMath.epiphany(year), "Epiphany of the Lord", LiturgicalSeason.CHRISTMAS, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, CalendarMath.baptismOfTheLord(year), "Baptism of the Lord", LiturgicalSeason.CHRISTMAS, RankType.FEAST));
        entry = higherPriority(entry, maybe(date, transferredFeastResolver.resolve(TransferredFeastKey.ST_JOSEPH, year), "Saint Joseph, Spouse of the Blessed Virgin Mary", LiturgicalSeason.LENT, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, transferredFeastResolver.resolve(TransferredFeastKey.ANNUNCIATION, year), "Annunciation of the Lord", seasonResolver.getSeason(date), RankType.SOLEMNITY));

        LocalDate easter = GregorianComputus.easterSunday(year);
        LocalDate ashWednesday = easter.minusDays(46);
        LocalDate lent1 = ashWednesday.plusDays(4);
        LocalDate palmSunday = easter.minusDays(7);
        LocalDate holyThursday = easter.minusDays(3);
        LocalDate goodFriday = easter.minusDays(2);
        LocalDate holySaturday = easter.minusDays(1);
        LocalDate pentecost = easter.plusDays(49);
        LocalDate advent1 = CalendarMath.firstSundayOfAdvent(year);
        LocalDate christTheKing = advent1.minusDays(7);

        entry = higherPriority(entry, maybe(date, ashWednesday, "Ash Wednesday", LiturgicalSeason.LENT, RankType.WEEKDAY));
        entry = higherPriority(entry, maybe(date, lent1, "First Sunday of Lent", LiturgicalSeason.LENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, lent1.plusDays(7), "Second Sunday of Lent", LiturgicalSeason.LENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, lent1.plusDays(14), "Third Sunday of Lent", LiturgicalSeason.LENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, lent1.plusDays(21), "Fourth Sunday of Lent (Laetare Sunday)", LiturgicalSeason.LENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, lent1.plusDays(28), "Fifth Sunday of Lent", LiturgicalSeason.LENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, palmSunday, "Palm Sunday of the Passion of the Lord", LiturgicalSeason.LENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, holyThursday, "Holy Thursday (Evening Mass of the Lord’s Supper)", LiturgicalSeason.LENT, RankType.TRIDUUM));
        entry = higherPriority(entry, maybe(date, goodFriday, "Good Friday of the Passion of the Lord", LiturgicalSeason.LENT, RankType.TRIDUUM));
        entry = higherPriority(entry, maybe(date, holySaturday, "Holy Saturday", LiturgicalSeason.LENT, RankType.TRIDUUM));
        entry = higherPriority(entry, maybe(date, easter, "Easter Sunday of the Resurrection of the Lord", LiturgicalSeason.EASTER, RankType.SOLEMNITY));
        for (int offset = 1; offset <= 6; offset++) {
            entry = higherPriority(entry, maybe(date, easter.plusDays(offset), "Easter Octave (Day " + (offset + 1) + ")", LiturgicalSeason.EASTER, RankType.SOLEMNITY));
        }
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY && date.isAfter(easter.plusDays(7)) && date.isBefore(pentecost)) {
            entry = higherPriority(entry, new Entry(ordinal(1 + (int) ChronoUnit.WEEKS.between(easter, date))
                + " Sunday of Easter", LiturgicalSeason.EASTER, RankType.SUNDAY));
        }
        entry = higherPriority(entry, maybe(date, easter.plusDays(7), "Second Sunday of Easter (Divine Mercy Sunday)", LiturgicalSeason.EASTER, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, easter.plusDays(ascensionThursday ? 39 : 42),
            ascensionThursday ? "Ascension of the Lord (Thursday)" : "Ascension of the Lord (Transferred to Sunday)",
            LiturgicalSeason.EASTER, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, pentecost, "Pentecost Sunday", LiturgicalSeason.EASTER, RankType.SOLEMNITY));

        if (date.getDayOfWeek() == DayOfWeek.SUNDAY && entry.season() == LiturgicalSeason.ORDINARY) {
            int number = date.isAfter(pentecost)
                ? 34 - (int) ChronoUnit.WEEKS.between(date, christTheKing)
                : 2 + (int) ChronoUnit.WEEKS.between(CalendarMath.sundayOnOrAfter(
                    CalendarMath.baptismOfTheLord(year).plusDays(1)), date);
            entry = higherPriority(entry, new Entry(ordinal(number) + " Sunday in Ordinary Time",
                LiturgicalSeason.ORDINARY, RankType.SUNDAY));
        }
        entry = higherPriority(entry, maybe(date, easter.plusDays(56), "Trinity Sunday", LiturgicalSeason.ORDINARY, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, easter.plusDays(63), "The Most Holy Body and Blood of Christ (Corpus Christi) — Sunday", LiturgicalSeason.ORDINARY, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, easter.plusDays(68), "Most Sacred Heart of Jesus", LiturgicalSeason.ORDINARY, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, easter.plusDays(69), "Immaculate Heart of Mary", LiturgicalSeason.ORDINARY, RankType.MEMORIAL));
        entry = higherPriority(entry, maybe(date, advent1, "First Sunday of Advent", LiturgicalSeason.ADVENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, advent1.plusDays(7), "Second Sunday of Advent", LiturgicalSeason.ADVENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, advent1.plusDays(14), "Third Sunday of Advent (Gaudete Sunday)", LiturgicalSeason.ADVENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, advent1.plusDays(21), "Fourth Sunday of Advent", LiturgicalSeason.ADVENT, RankType.SUNDAY));
        entry = higherPriority(entry, maybe(date, christTheKing, "Our Lord Jesus Christ, King of the Universe (Christ the King)", LiturgicalSeason.ORDINARY, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, LocalDate.of(year, 12, 25), "The Nativity of the Lord (Christmas)", LiturgicalSeason.CHRISTMAS, RankType.SOLEMNITY));

        entry = higherPriority(entry, maybe(date, CalendarMath.holyFamilyDate(year), "Holy Family of Jesus, Mary and Joseph", LiturgicalSeason.CHRISTMAS, RankType.FEAST));
        entry = higherPriority(entry, maybe(date, transferredFeastResolver.resolve(TransferredFeastKey.NATIVITY_OF_JOHN, year), "Nativity of Saint John the Baptist", LiturgicalSeason.ORDINARY, RankType.SOLEMNITY));
        entry = higherPriority(entry, maybe(date, transferredFeastResolver.resolve(TransferredFeastKey.IMMACULATE_CONCEPTION, year), "Immaculate Conception of the Blessed Virgin Mary", LiturgicalSeason.ADVENT, RankType.SOLEMNITY));
        if (year >= 2018 && date.equals(pentecost.plusDays(1))) {
            entry = higherPriority(entry, new Entry("Mary, Mother of the Church", LiturgicalSeason.ORDINARY, RankType.MEMORIAL));
        }
        var md = MonthDay.from(date);
        var fixed = UsFixedObservances.DAYS.get(md);
        // This edition is verified from 2026. Do not retroactively insert modern memorials.
        if (year >= 2026 && fixed != null) {
            boolean sunday = date.getDayOfWeek() == DayOfWeek.SUNDAY;
            boolean feastOfLord = md.equals(MonthDay.of(2, 2)) || md.equals(MonthDay.of(8, 6))
                || md.equals(MonthDay.of(9, 14)) || md.equals(MonthDay.of(11, 9));
            boolean privileged = date.equals(ashWednesday) || (!date.isBefore(palmSunday) && !date.isAfter(easter.plusDays(7)));
            boolean reducedMemorial = fixed.rank() == RankType.MEMORIAL && (entry.season() == LiturgicalSeason.LENT
                || (date.getMonthValue() == 12 && date.getDayOfMonth() >= 17));
            if (date.equals(easter.plusDays(69)) && fixed.rank() == RankType.MEMORIAL) {
                return fallbackEntry(date); // both memorials are optional in a coincidence
            }
            if (!privileged && !reducedMemorial && (!sunday || fixed.rank() == RankType.SOLEMNITY || feastOfLord)) {
                var candidate = new Entry(fixed.title(), entry.season(), fixed.rank());
                if (feastOfLord && entry.rankType() == RankType.SUNDAY && entry.season() == LiturgicalSeason.ORDINARY) return candidate;
                if (entry.rankType() != RankType.SOLEMNITY) entry = higherPriority(entry, candidate);
            }
        }
        return entry;
    }

    private Entry fallbackEntry(LocalDate date) {
        LiturgicalSeason season = seasonResolver.getSeason(date);
        String weekday = switch (date.getDayOfWeek()) {
            case MONDAY -> "Monday";
            case TUESDAY -> "Tuesday";
            case WEDNESDAY -> "Wednesday";
            case THURSDAY -> "Thursday";
            case FRIDAY -> "Friday";
            case SATURDAY -> "Saturday";
            case SUNDAY -> "Sunday";
        };
        return new Entry(weekday + " of " + seasonResolver.displayName(season), season, RankType.WEEKDAY);
    }

    private Entry maybe(LocalDate requested, LocalDate match, String rank, LiturgicalSeason season, RankType rankType) {
        return requested.equals(match) ? new Entry(rank, season, rankType) : null;
    }

    private Entry higherPriority(Entry current, Entry candidate) {
        if (candidate == null) {
            return current;
        }
        int currentPriority = RANK_PRIORITY.getOrDefault(current.rankType(), 0);
        int candidatePriority = RANK_PRIORITY.getOrDefault(candidate.rankType(), 0);
        return candidatePriority >= currentPriority ? candidate : current;
    }

    private String readingsUrl(LocalDate date) {
        return String.format(
            "https://bible.usccb.org/bible/readings/%02d%02d%02d.cfm",
            date.getMonthValue(),
            date.getDayOfMonth(),
            date.getYear() % 100
        );
    }

    private String ordinal(int n) {
        String[] words = {
            "", "First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh", "Eighth", "Ninth",
            "Tenth", "Eleventh", "Twelfth", "Thirteenth", "Fourteenth", "Fifteenth", "Sixteenth",
            "Seventeenth", "Eighteenth", "Nineteenth", "Twentieth", "Twenty-First", "Twenty-Second",
            "Twenty-Third", "Twenty-Fourth", "Twenty-Fifth", "Twenty-Sixth", "Twenty-Seventh",
            "Twenty-Eighth", "Twenty-Ninth", "Thirtieth", "Thirty-First", "Thirty-Second",
            "Thirty-Third", "Thirty-Fourth"
        };
        if (n >= 1 && n < words.length) {
            return words[n];
        }
        return n + "th";
    }

    private record Entry(String rank, LiturgicalSeason season, RankType rankType) {
    }
}
