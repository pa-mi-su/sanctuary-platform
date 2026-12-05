package app.sanctuary.api.calendar.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import app.sanctuary.api.calendar.repository.NovenaServingRuleRepository;
import app.sanctuary.api.content.repository.NovenaCalendarContentRepository;
import app.sanctuary.api.content.support.SupportedLanguage;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class DevotionalScheduleUpgradeTest {
    @Test void existingCatalogueSurvivesUpgradeAndDatesReachTheCalendarConsumer() {
        String schema = "dates_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("ADMIN_TEST_DB_URL");
        var ds = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema + ",public", "sanctuary_test", "sanctuary_test");
        var db = new JdbcTemplate(ds);
        try {
            Flyway.configure().schemas(schema).dataSource(ds).target("38").load().migrate();
            for (String id : List.of("divine_mercy", "virgin_of_revelation", "election", "novena_for_popes_repose_and_new_pope",
                    "st_andrew_christmas", "corpus_christi", "christ_the_king", "st_cyril_of_jerusalem", "holy_family", "epiphany_magi")) {
                db.update("insert into novenas(id,slug,title_en,title_es,title_pl,description_en,description_es,description_pl,duration_days) values(?,?,?,?,?,'','','',?)",
                    id,id,id,id,id,id.equals("st_andrew_christmas") ? 25 : 9);
                db.update("insert into novena_serving_rules(novena_id,start_rule_type,start_rule_month,start_rule_day,feast_rule_type,feast_rule_month,feast_rule_day) values(?,'fixed',4,3,'fixed',4,12)",id);
            }
            db.update("update novena_serving_rules set start_rule_month=11,start_rule_day=30,feast_rule_month=12,feast_rule_day=24 where novena_id='st_andrew_christmas'");
            Flyway.configure().schemas(schema).dataSource(ds).load().migrate();
            var rules = new NovenaServingRuleRepository(db);
            var resolver = new NovenaServingWindowResolver(new LiturgicalAnchorService(new TransferredFeastResolver()));
            var calendar = new NovenaCalendarContentRepository(db, rules, resolver);
            for (var language : SupportedLanguage.values()) {
                var goodFriday = LocalDate.of(2026,4,3);
                var day = calendar.calendarRange(goodFriday, goodFriday, language).getFirst();
                assertEquals("divine_mercy", day.startingNovena().id());
                assertTrue(day.novenas().stream().anyMatch(n -> n.id().equals("virgin_of_revelation")));
                assertFalse(day.novenas().stream().anyMatch(n -> n.id().equals("election")));
                assertTrue(calendar.findBySlug("election", language).isPresent());
                var eve = LocalDate.of(2026,12,24);
                var christmas = calendar.calendarRange(eve, eve.plusDays(1), language);
                assertTrue(christmas.getFirst().novenas().stream().anyMatch(n -> n.id().equals("st_andrew_christmas")));
                assertFalse(christmas.getLast().novenas().stream().anyMatch(n -> n.id().equals("st_andrew_christmas")));
            }
            assertTrue(rules.findByNovenaId("novena_for_popes_repose_and_new_pope").isEmpty());
            assertEquals(LocalDate.of(2027,5,30), resolver.resolve(rules.findByNovenaId("corpus_christi").orElseThrow(),2027).feastDate());
            assertEquals(LocalDate.of(2027,11,21), resolver.resolve(rules.findByNovenaId("christ_the_king").orElseThrow(),2027).feastDate());
            assertEquals(LocalDate.of(2027,3,18), resolver.resolve(rules.findByNovenaId("st_cyril_of_jerusalem").orElseThrow(),2027).feastDate());
            assertEquals(LocalDate.of(2026,12,25), resolver.resolve(rules.findByNovenaId("epiphany_magi").orElseThrow(),2027).startDate());
            assertEquals(LocalDate.of(2027,12,17), resolver.resolve(rules.findByNovenaId("holy_family").orElseThrow(),2027).startDate());
        } finally { db.execute("drop schema if exists " + schema + " cascade"); }
    }
}
