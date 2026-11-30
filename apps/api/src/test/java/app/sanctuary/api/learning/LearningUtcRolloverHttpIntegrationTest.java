package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Advances only this test context's service clock; never the host, DEV or production clock. */
@SpringBootTest(properties = {
    "sanctuary.auth.enabled=true",
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.sanctuary.invalid",
    "sanctuary.admin.enabled=false",
    "sanctuary.push.enabled=false"
})
@AutoConfigureMockMvc
@Import(LearningUtcRolloverHttpIntegrationTest.RolloverConfiguration.class)
@EnabledIfEnvironmentVariable(named = "ADMIN_TEST_DB_URL",
    matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*_test")
class LearningUtcRolloverHttpIntegrationTest {
  static final class MutableClock extends Clock {
    private final AtomicReference<Instant> value;
    private final ZoneId zone;

    MutableClock() {
      this(new AtomicReference<>(Instant.EPOCH), ZoneId.of("America/Los_Angeles"));
    }

    private MutableClock(AtomicReference<Instant> value, ZoneId zone) {
      this.value = value;
      this.zone = zone;
    }

    void set(Instant instant) { value.set(instant); }
    @Override public ZoneId getZone() { return zone; }
    @Override public Clock withZone(ZoneId requested) { return new MutableClock(value, requested); }
    @Override public Instant instant() { return value.get(); }
  }

  @TestConfiguration
  static class RolloverConfiguration {
    @Bean MutableClock rolloverClock() { return new MutableClock(); }
    @Bean @Primary
    LearningService rolloverLearningService(JdbcTemplate db, ObjectMapper json, MutableClock clock) {
      return new LearningService(db, json, clock);
    }
  }

  @org.springframework.test.context.bean.override.mockito.MockitoBean JwtDecoder jwtDecoder;
  @Autowired MockMvc http;
  @Autowired LearningService learning;
  @Autowired MutableClock clock;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate db;

  private final List<UUID> lessons = new ArrayList<>();
  private final List<String> subjects = new ArrayList<>();
  private String actor;

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry properties) {
    properties.add("spring.datasource.url", () -> System.getenv("ADMIN_TEST_DB_URL"));
    properties.add("spring.datasource.username", () -> "sanctuary_test");
    properties.add("spring.datasource.password", () -> "sanctuary_test");
  }

  private void session(String token, String subject) {
    when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
        .header("alg", "RS256").subject(subject)
        .claim("email", subject + "@example.invalid").claim("email_verified", true).build());
  }

  private <T> T send(MockHttpServletRequestBuilder request, String token, Object body, Class<T> type)
      throws Exception {
    request.header("Authorization", "Bearer " + token);
    if (body != null) request.contentType("application/json").content(json.writeValueAsBytes(body));
    var response = http.perform(request).andExpect(status().isOk()).andReturn().getResponse();
    return json.readValue(response.getContentAsByteArray(), type);
  }

  private AdminLesson publish(String audience) {
    var base = LearningRulesTest.draft("rollover-" + UUID.randomUUID());
    var body = new LessonDraft(base.slug(), base.title(), base.summary(), audience,
        base.unitKey(), base.unitTitle(), base.position(), base.level(),
        "First page.\n\nSecond page.", base.sources(), base.questions());
    var draft = learning.save(actor, null, new SaveDraft(body, 0, "Create isolated rollover fixture"));
    lessons.add(draft.id());
    return learning.publish(actor, draft.id(),
        new Publish(draft.editVersion(), true, "Publish isolated rollover fixture"));
  }

  private record Prior(Run run, Start alias, Review event, ReviewState review, UUID lesson) {}

  @ParameterizedTest(name = "HTTP UTC rollover after {0}")
  @ValueSource(strings = {"2026-11-30", "2026-12-31", "2028-02-28"})
  void allPathsRollOverWithoutLosingSavedState(String date) throws Exception {
    var day = LocalDate.parse(date);
    var boundary = day.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    clock.set(boundary.minusSeconds(1));
    actor = "rollover-fixture-" + UUID.randomUUID();
    String owner = actor + "-owner", other = actor + "-other";
    subjects.addAll(List.of(owner, other));
    session("session-a", owner);
    session("session-b", owner); // A separate session for the same account.
    session("other-account", other);
    send(put("/me/learn/profile"), "session-a", new Profile("family", 1), Profile.class);
    send(put("/me/learn/profile"), "other-account", new Profile("explore", 3), Profile.class);

    Map<String, List<UUID>> nextQuestions = new HashMap<>();
    Map<String, Prior> prior = new HashMap<>();
    for (var audience : List.of("family", "explore", "deepen")) {
      var first = publish(audience);
      var second = publish(audience);
      var beforeIds = new ArrayList<>(first.questionIds());
      beforeIds.addAll(second.questionIds().subList(0, 2));
      var afterIds = new ArrayList<>(second.questionIds());
      afterIds.addAll(first.questionIds().subList(0, 2));
      nextQuestions.put(audience, afterIds);
      learning.schedule(actor, new Schedule(day, audience, beforeIds, "Before-midnight test set"));
      learning.schedule(actor, new Schedule(day.plusDays(1), audience, afterIds, "After-midnight test set"));

      var daily = send(get("/content/learn/daily").param("audience", audience),
          "session-a", null, Daily.class);
      assertEquals(day, daily.day());
      assertEquals(boundary.atOffset(ZoneOffset.UTC), daily.resetsAt());
      assertEquals(beforeIds, daily.questions().stream().map(Prompt::id).toList());
      var run = send(post("/me/learn/runs"), "session-a",
          new Start(UUID.randomUUID(), null, true, audience), Run.class);
      var alias = new Start(UUID.randomUUID(), null, true, audience);
      assertEquals(run.id(), send(post("/me/learn/runs"), "session-b", alias, Run.class).id());
      run = send(post("/me/learn/runs/" + run.id() + "/answers/" + beforeIds.getFirst()),
          "session-a", new Answer(0), Run.class);
      assertEquals(1, run.score());
      assertFalse(run.completed());
      var event = new Review(UUID.randomUUID(), beforeIds.getFirst(), true);
      var review = send(post("/me/learn/review"), "session-a", event, ReviewState.class);
      send(post("/me/learn/reading"), "session-a", new ReadingUpdate(first.id(), 1), ReadingProgress.class);
      prior.put(audience, new Prior(run, alias, event, review, first.id()));
    }

    // One clock advance drives the actual controller/service/SQL path for every audience.
    // Los Angeles is still on the previous civil date; the API must nevertheless use UTC.
    clock.set(boundary);
    for (var audience : List.of("family", "explore", "deepen")) {
      var old = prior.get(audience);
      var daily = send(get("/content/learn/daily").param("audience", audience),
          "session-b", null, Daily.class);
      assertEquals(day.plusDays(1), daily.day());
      assertEquals(boundary.plusSeconds(86400).atOffset(ZoneOffset.UTC), daily.resetsAt());
      assertEquals(nextQuestions.get(audience), daily.questions().stream().map(Prompt::id).toList());
      assertNotEquals(old.run().questions().stream().map(Prompt::id).toList(), nextQuestions.get(audience));
      String oldPath = "/me/learn/runs/" + old.run().id();
      http.perform(post(oldPath + "/answers/" + old.run().questions().get(1).id())
          .header("Authorization", "Bearer session-b").contentType("application/json")
          .content(json.writeValueAsBytes(new Answer(0)))).andExpect(status().isConflict());
      var duplicate = send(post(oldPath + "/answers/" + old.run().questions().getFirst().id()),
          "session-b", new Answer(1), Run.class);
      assertEquals(old.run().answers(), duplicate.answers());
      assertEquals(1, duplicate.score());
      assertEquals(old.run(), send(get(oldPath), "session-b", null, Run.class));
      assertEquals(old.run(), send(post("/me/learn/runs"), "session-b", old.alias(), Run.class));
      assertEquals(old.review(), send(post("/me/learn/review"), "session-b", old.event(), ReviewState.class));
      var reading = send(post("/me/learn/reading"), "session-b",
          new ReadingUpdate(old.lesson(), 0), ReadingProgress.class);
      assertEquals(1, reading.highestStep());
      assertEquals(2, reading.totalSteps());
      http.perform(get(oldPath).header("Authorization", "Bearer other-account"))
          .andExpect(status().isNotFound());

      var start = new Start(UUID.randomUUID(), null, true, audience);
      var fresh = send(post("/me/learn/runs"), "session-b", start, Run.class);
      assertNotEquals(old.run().id(), fresh.id());
      assertEquals(day.plusDays(1), fresh.day());
      assertTrue(fresh.answers().isEmpty());
      assertEquals(0, fresh.score());
      assertEquals(fresh.id(), send(post("/me/learn/runs"), "session-a",
          new Start(UUID.randomUUID(), null, true, audience), Run.class).id());
      for (var question : fresh.questions()) {
        fresh = send(post("/me/learn/runs/" + fresh.id() + "/answers/" + question.id()),
            "session-a", new Answer(0), Run.class);
      }
      assertTrue(fresh.completed());
      assertEquals(5, fresh.score());
      assertEquals(5, fresh.answers().size());
      assertEquals(fresh, send(get("/me/learn/runs/" + fresh.id()), "session-b", null, Run.class));
      assertEquals(fresh, send(post("/me/learn/runs"), "session-a", start, Run.class));
      var independent = send(post("/me/learn/runs"), "other-account",
          new Start(UUID.randomUUID(), null, true, audience), Run.class);
      assertNotEquals(fresh.id(), independent.id());
      assertTrue(independent.answers().isEmpty());
      http.perform(get("/me/learn/runs/" + fresh.id()).header("Authorization", "Bearer other-account"))
          .andExpect(status().isNotFound());
      // Completing the new day cannot retroactively complete the previous day.
      assertEquals(old.run(), send(get(oldPath), "session-a", null, Run.class));
    }
    clock.set(boundary.plusSeconds(1));
    assertEquals(new Profile("family", 1),
        send(get("/me/learn/profile"), "session-b", null, Profile.class));
    assertEquals(new Profile("explore", 3),
        send(get("/me/learn/profile"), "other-account", null, Profile.class));
  }

  @AfterEach
  void cleanup() {
    for (var subject : subjects) db.update("DELETE FROM users WHERE cognito_sub=?", subject);
    for (var id : lessons) {
      db.update("DELETE FROM learning_daily_sets WHERE EXISTS (SELECT 1 FROM learning_questions q WHERE q.lesson_id=? AND q.id=ANY(question_ids))", id);
      db.update("DELETE FROM learning_questions WHERE lesson_id=?", id);
      db.update("DELETE FROM learning_lessons WHERE id=?", id);
    }
    if (actor != null) db.update("DELETE FROM admin_content_audit WHERE actor_sub=?", actor);
  }
}
