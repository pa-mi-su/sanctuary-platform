package app.sanctuary.api.calendar.service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.MonthDay;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import app.sanctuary.api.calendar.model.RankType;

final class UsFixedObservances {
    record Celebration(RankType rank, String title) {}
    static final Map<MonthDay, Celebration> DAYS = load();
    private static Map<MonthDay, Celebration> load() {
        var stream = Objects.requireNonNull(UsFixedObservances.class.getResourceAsStream("/calendar/us-fixed-observances.txt"));
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return reader.lines().filter(s -> !s.isBlank() && !s.startsWith("#"))
                .map(s -> s.split("\\|", 3)).collect(Collectors.toUnmodifiableMap(
                    a -> MonthDay.parse("--" + a[0]), a -> new Celebration(RankType.valueOf(a[1]), a[2])));
        } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
    }
    private UsFixedObservances() {}
}
