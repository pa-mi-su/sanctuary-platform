package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;
import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@EnabledIfEnvironmentVariable(
    named = "ADMIN_TEST_DB_URL",
    matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*_test")
class LearningIntegrationTest {
  static DriverManagerDataSource source;
  static JdbcTemplate db;
  LearningService service;
  TransactionTemplate tx;
  UUID user, other;
  List<UUID> created = new ArrayList<>();
  static final Instant INSTANT = Instant.parse("2026-11-29T12:00:00Z");

  @BeforeAll
  static void migrate() {
    source =
        new DriverManagerDataSource(
            System.getenv("ADMIN_TEST_DB_URL"), "sanctuary_test", "sanctuary_test");
    Flyway.configure().dataSource(source).load().migrate();
    db = new JdbcTemplate(source);
  }

  @BeforeEach
  void setup() {
    service =
        new LearningService(
            db, new ObjectMapper().findAndRegisterModules(), Clock.fixed(INSTANT, ZoneOffset.UTC));
    tx = new TransactionTemplate(new DataSourceTransactionManager(source));
    user = UUID.randomUUID();
    other = UUID.randomUUID();
    for (var id : List.of(user, other))
      db.update(
          "INSERT INTO users(id,cognito_sub,last_sign_in_at) VALUES (?,?,now())",
          id,
          id.toString());
  }

  <T> T atomic(Supplier<T> action) {
    return tx.execute(status -> action.get());
  }

  AdminLesson draft() {
    var d = LearningRulesTest.draft("test-learning-" + UUID.randomUUID());
    var result =
        atomic(() -> service.save("editor", null, new SaveDraft(d, 0, "Create test lesson")));
    created.add(result.id());
    return result;
  }

  AdminLesson published() {
    var d = draft();
    return atomic(
        () ->
            service.publish(
                "reviewer", d.id(), new Publish(d.editVersion(), true, "Reviewed test lesson")));
  }

  @AfterEach
  void cleanup() {
    db.update("DELETE FROM users WHERE id IN (?,?)", user, other);
    for (var id : created) {
      db.update(
          "DELETE FROM learning_daily_sets WHERE EXISTS(SELECT 1 FROM learning_questions q WHERE"
              + " q.lesson_id=? AND q.id=ANY(question_ids))",
          id);
      db.update("DELETE FROM learning_questions WHERE lesson_id=?", id);
      db.update("DELETE FROM learning_lessons WHERE id=?", id);
    }
  }

  @Test
  void readingProgressIsMonotonicAndReportsAreScopedAndDurable() {
    var d = LearningRulesTest.draft("test-reading-" + UUID.randomUUID());
    var twoPages =
        new LessonDraft(
            d.slug(),
            d.title(),
            d.summary(),
            d.audience(),
            d.unitKey(),
            d.unitTitle(),
            d.position(),
            d.level(),
            "First page.\n\nSecond page.",
            d.sources(),
            d.questions());
    var draft =
        atomic(
            () -> service.save("editor", null, new SaveDraft(twoPages, 0, "Create reading test")));
    created.add(draft.id());
    var p =
        atomic(
            () ->
                service.publish(
                    "reviewer",
                    draft.id(),
                    new Publish(draft.editVersion(), true, "Review reading test")));
    var reading = atomic(() -> service.recordReading(user, new ReadingUpdate(p.id(), 0)));
    assertEquals(2, reading.totalSteps());
    atomic(() -> service.recordReading(user, new ReadingUpdate(p.id(), 1)));
    assertEquals(
        1, atomic(() -> service.recordReading(user, new ReadingUpdate(p.id(), 0))).highestStep());
    assertThrows(
        ResponseStatusException.class,
        () -> atomic(() -> service.recordReading(user, new ReadingUpdate(p.id(), 2))));
    var run =
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), p.id(), false, "family")));
    var reports = new LearningProgressService(db, Clock.fixed(INSTANT, ZoneOffset.UTC));
    for (var q : run.questions())
      atomic(() -> service.answer(user, run.id(), q.id(), new Answer(0)));
    db.update("UPDATE users SET email=? WHERE id=?", "report_" + user + "@example.invalid", user);
    assertEquals(user, reports.learners("report_" + user, null, 20).items().getFirst().userId());
    assertTrue(reports.learners("report%" + user, null, 20).items().isEmpty());
    var account = reports.learner(user);
    assertEquals(1, account.completedLessons());
    assertEquals(1, account.lessonAttempts());
    assertEquals(3, account.answers());
    assertEquals(1, account.readingLessons());
    assertEquals(0, reports.learner(other).answers());
    assertEquals(1, reports.attempts(user, null, 20).items().size());
    assertTrue(reports.attempts(other, null, 20).items().isEmpty());
    assertThrows(ResponseStatusException.class, () -> reports.attempts(other, run.id(), 20));
    assertEquals(1, reports.reading(user, null, 20).items().size());
    assertEquals(3, reports.reviews(user, null, 20).items().size());
    assertTrue(reports.overview().answers() >= 3);
    assertEquals(28, reports.overview().activity().size());
    reports.auditView("test-admin", user);
    assertEquals(
        1,
        db.queryForObject(
            "SELECT count(*) FROM admin_content_audit WHERE entity='learning-progress' AND"
                + " record_id=?",
            Integer.class,
            user.toString()));
    atomic(() -> service.start(user, new Start(UUID.randomUUID(), p.id(), false, "family")));
    assertEquals(1, reports.learner(user).completedLessons());
    assertEquals(2, reports.learner(user).lessonAttempts());
  }

  @Test
  void draftsAreInvisibleAndPublishedRevisionsAreImmutable() {
    var d = draft();
    assertThrows(ResponseStatusException.class, () -> service.read(d.id()));
    assertTrue(
        service.library("family", null, 20, null).items().stream()
            .noneMatch(l -> l.id().equals(d.id())));
    assertThrows(
        ResponseStatusException.class,
        () ->
            atomic(
                () ->
                    service.publish("reviewer", d.id(), new Publish(99, true, "Stale revision"))));
    var p =
        atomic(
            () ->
                service.publish(
                    "reviewer",
                    d.id(),
                    new Publish(d.editVersion(), true, "Reviewed publication")));
    assertEquals(3, p.questionIds().size());
    assertEquals(3, service.read(p.id()).questions().size());
    assertThrows(
        ResponseStatusException.class,
        () ->
            atomic(
                () ->
                    service.save(
                        "editor",
                        p.id(),
                        new SaveDraft(p.lesson(), p.editVersion(), "Attempt edit"))));
    assertEquals(
        2,
        db.queryForObject(
            "SELECT count(*) FROM admin_content_audit WHERE entity='learning' AND record_id=?",
            Integer.class,
            p.id().toString()));
  }

  @Test
  void duplicateStartAndAnswerAreIdempotentAndRunIsPrivate() {
    var l = published();
    var request = new Start(UUID.randomUUID(), l.id(), false, "family");
    var run = atomic(() -> service.start(user, request));
    assertEquals(run.id(), atomic(() -> service.start(user, request)).id());
    assertEquals(
        run.id(),
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family")))
            .id());
    var question = run.questions().getFirst().id();
    var first = atomic(() -> service.answer(user, run.id(), question, new Answer(0)));
    var repeat = atomic(() -> service.answer(user, run.id(), question, new Answer(1)));
    assertEquals(first.answers(), repeat.answers());
    assertThrows(ResponseStatusException.class, () -> service.run(other, run.id()));
    assertThrows(
        ResponseStatusException.class,
        () -> atomic(() -> service.answer(other, run.id(), question, new Answer(0))));
  }

  @Test
  void completedLessonCanBeRepeatedWithoutLosingCompletion() {
    var l = published();
    var run =
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family")));
    for (var q : run.questions())
      atomic(() -> service.answer(user, run.id(), q.id(), new Answer(0)));
    assertTrue(service.run(user, run.id()).completed());
    var repeat =
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family")));
    assertNotEquals(run.id(), repeat.id());
    assertTrue(repeat.answers().isEmpty());
    assertTrue(
        service.library("family", null, 50, user).items().stream()
            .filter(i -> i.id().equals(l.id()))
            .findFirst()
            .orElseThrow()
            .completed());
  }

  @Test
  void simultaneousDeviceAnswersCountOnce() throws Exception {
    var l = published();
    var run =
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family")));
    var q = run.questions().getFirst().id();
    var pool = Executors.newFixedThreadPool(2);
    try {
      var barrier = new CyclicBarrier(2);
      var futures = new ArrayList<Future<Run>>();
      for (int choice = 0; choice < 2; choice++) {
        int selected = choice;
        futures.add(
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return atomic(() -> service.answer(user, run.id(), q, new Answer(selected)));
                }));
      }
      var a = futures.get(0).get(10, TimeUnit.SECONDS);
      var b = futures.get(1).get(10, TimeUnit.SECONDS);
      assertEquals(a.answers(), b.answers());
      assertEquals(1, a.answers().size());
      assertEquals(
          1,
          db.queryForObject(
              "SELECT count(*) FROM learning_answers WHERE run_id=?", Integer.class, run.id()));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void reviewRetriesAndEarlyPracticeCannotInflateSchedule() {
    var l = published();
    var q = l.questionIds().getFirst();
    var event = new Review(UUID.randomUUID(), q, true);
    var first = atomic(() -> service.review(user, event));
    assertEquals(0, first.stage());
    assertEquals(first, atomic(() -> service.review(user, event)));
    var early = atomic(() -> service.review(user, new Review(UUID.randomUUID(), q, true)));
    assertEquals(first, early);
    assertThrows(
        ResponseStatusException.class,
        () -> atomic(() -> service.review(user, new Review(event.eventId(), q, false))));
    db.update(
        "UPDATE learning_review_cards SET due_at=? WHERE user_id=? AND question_id=?",
        OffsetDateTime.ofInstant(INSTANT.minusSeconds(60), ZoneOffset.UTC),
        user,
        q);
    var next = atomic(() -> service.review(user, new Review(UUID.randomUUID(), q, true)));
    assertEquals(1, next.stage());
    assertTrue(service.due(other, "family").isEmpty());
  }

  @Test
  void dailyIsScheduledOnceScopedToAudienceAndExpiresAtUtcMidnight() {
    var first = published();
    var second = published();
    var questions = new ArrayList<>(first.questionIds());
    questions.addAll(second.questionIds().subList(0, 2));
    var schedule =
        new Schedule(LocalDate.of(2026, 11, 29), "family", questions, "Reviewed daily challenge");
    atomic(
        () -> {
          service.schedule("editor", schedule);
          return null;
        });
    assertEquals(5, service.daily("family").questions().size());
    assertTrue(service.daily("explore").questions().isEmpty());
    assertThrows(
        ResponseStatusException.class,
        () ->
            atomic(
                () -> {
                  service.schedule("editor", schedule);
                  return null;
                }));
    var run = atomic(() -> service.start(user, new Start(UUID.randomUUID(), null, true, "family")));
    assertEquals(
        run.id(),
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), null, true, "family"))).id());
    var q = run.questions().getFirst().id();
    atomic(() -> service.answer(user, run.id(), q, new Answer(0)));
    var tomorrow =
        new LearningService(
            db,
            new ObjectMapper().findAndRegisterModules(),
            Clock.fixed(Instant.parse("2026-11-30T00:00:00Z"), ZoneOffset.UTC));
    assertEquals(
        1, atomic(() -> tomorrow.answer(user, run.id(), q, new Answer(1))).answers().size());
    assertThrows(
        ResponseStatusException.class,
        () ->
            atomic(
                () -> tomorrow.answer(user, run.id(), run.questions().get(1).id(), new Answer(0))));
  }

  @Test
  void accountDeletionCascadesAndRetirementPreventsNewSessions() {
    var l = published();
    var run =
        atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family")));
    atomic(
        () ->
            service.review(user, new Review(UUID.randomUUID(), l.questionIds().getFirst(), false)));
    atomic(
        () -> {
          service.retire(
              "editor", l.id(), new Publish(l.editVersion(), true, "Retire test lesson"));
          return null;
        });
    assertThrows(
        ResponseStatusException.class,
        () ->
            atomic(
                () -> service.start(other, new Start(UUID.randomUUID(), l.id(), false, "family"))));
    assertEquals(run.id(), service.run(user, run.id()).id());
    db.update("DELETE FROM users WHERE id=?", user);
    assertEquals(
        0,
        db.queryForObject(
            "SELECT count(*) FROM learning_runs WHERE user_id=?", Integer.class, user));
    assertEquals(
        0,
        db.queryForObject(
            "SELECT count(*) FROM learning_review_events WHERE user_id=?", Integer.class, user));
  }

  @Test
  void correctedRevisionKeepsScheduledSnapshotsAndStableCompletion() {
    var first = published();
    var second = published();
    var ids = new ArrayList<>(first.questionIds());
    ids.addAll(second.questionIds().subList(0, 2));
    atomic(
        () -> {
          service.schedule(
              "editor",
              new Schedule(LocalDate.of(2026, 11, 29), "family", ids, "Schedule original version"));
          return null;
        });
    var revised =
        atomic(
            () ->
                service.save(
                    "editor", null, new SaveDraft(first.lesson(), 0, "Create corrected revision")));
    created.add(revised.id());
    var replacement =
        atomic(
            () ->
                service.publish(
                    "reviewer",
                    revised.id(),
                    new Publish(revised.editVersion(), true, "Publish corrected revision")));
    assertEquals(2, replacement.revision());
    assertEquals(ids, service.daily("family").questions().stream().map(Prompt::id).toList());
    assertThrows(ResponseStatusException.class, () -> service.read(first.id()));
    assertTrue(
        service.library("family", null, 50, null).items().stream()
            .noneMatch(l -> l.id().equals(first.id())));
    assertEquals(
        "superseded",
        db.queryForObject(
            "SELECT state FROM learning_lessons WHERE id=?", String.class, first.id()));
  }

  @Test
  void onlyFutureSchedulesCanBeWithdrawnAndReplaced() {
    var first = published();
    var second = published();
    var ids = new ArrayList<>(first.questionIds());
    ids.addAll(second.questionIds().subList(0, 2));
    var day = LocalDate.of(2026, 11, 30);
    atomic(
        () -> {
          service.schedule("editor", new Schedule(day, "family", ids, "Schedule future challenge"));
          return null;
        });
    assertTrue(service.scheduleOverview().stream().anyMatch(d -> d.day().equals(day)));
    atomic(
        () -> {
          service.cancelSchedule("editor", day, "family", "Correct future challenge");
          return null;
        });
    assertTrue(service.scheduleOverview().stream().noneMatch(d -> d.day().equals(day)));
    atomic(
        () -> {
          service.schedule(
              "editor",
              new Schedule(day, "family", ids.reversed(), "Publish corrected future challenge"));
          return null;
        });
    assertThrows(
        ResponseStatusException.class,
        () ->
            atomic(
                () -> {
                  service.cancelSchedule(
                      "editor", day.minusDays(1), "family", "Cannot withdraw today");
                  return null;
                }));
  }

  @Test
  void keysetPaginationFollowsCurriculumPositionRatherThanRandomIds() {
    var first = published();
    var l = LearningRulesTest.draft("test-learning-" + UUID.randomUUID());
    var ordered =
        new LessonDraft(
            l.slug(),
            l.title(),
            l.summary(),
            l.audience(),
            l.unitKey(),
            l.unitTitle(),
            10,
            l.level(),
            l.reading(),
            l.sources(),
            l.questions());
    var draft =
        atomic(
            () -> service.save("editor", null, new SaveDraft(ordered, 0, "Create later lesson")));
    created.add(draft.id());
    var second =
        atomic(
            () ->
                service.publish(
                    "reviewer",
                    draft.id(),
                    new Publish(draft.editVersion(), true, "Review later lesson")));
    var page = service.library("family", null, 1, null);
    assertEquals(first.id(), page.items().getFirst().id());
    assertEquals(
        second.id(), service.library("family", page.nextCursor(), 1, null).items().getFirst().id());
  }

  @Test
  void starterContentIsValidatedButNeverPublishedAutomatically() {
    var mapper = new ObjectMapper();
    var bodies =
        db.query(
            "SELECT body FROM learning_lessons WHERE slug IN"
                + " ('family-the-prayer-jesus-taught','explore-one-god-three-persons','deepen-sacraments-and-christian-life')"
                + " AND state='draft'",
            (rs, n) -> rs.getString(1));
    assertEquals(3, bodies.size());
    try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
      for (var body : bodies) {
        var draft = assertDoesNotThrow(() -> mapper.readValue(body, LessonDraft.class));
        assertTrue(factory.getValidator().validate(draft).isEmpty());
        LearningRules.validate(draft);
      }
    }
  }

  @Test
  void resumedStartKeepsItsRequestIdentityAfterAnotherDeviceCompletes() {
    var l = published();
    var first = atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family")));
    var resume = new Start(UUID.randomUUID(), l.id(), false, "family");
    assertEquals(first.id(), atomic(() -> service.start(user, resume)).id());
    for (var q : first.questions()) atomic(() -> service.answer(user, first.id(), q.id(), new Answer(0)));
    assertEquals(first.id(), atomic(() -> service.start(user, resume)).id());
    assertTrue(atomic(() -> service.start(user, resume)).completed());
    assertEquals(1, db.queryForObject("SELECT count(*) FROM learning_runs WHERE user_id=?", Integer.class, user));
    assertThrows(ResponseStatusException.class,
        () -> atomic(() -> service.start(user, new Start(resume.requestId(), l.id(), false, "explore"))));
    assertNotEquals(first.id(), atomic(() -> service.start(user, new Start(UUID.randomUUID(), l.id(), false, "family"))).id());
    db.update("DELETE FROM users WHERE id=?", user);
    assertEquals(0, db.queryForObject("SELECT count(*) FROM learning_start_requests WHERE user_id=?", Integer.class, user));
  }
  @Test
  void initialCurriculumSeedsMatchTheReviewedBundleAndRemainDrafts() throws Exception {
    var mapper = new ObjectMapper();
    var lessons = mapper.readValue(java.nio.file.Path.of("../../content/learning/initial-curriculum.en.json").toFile(), LessonDraft[].class);
    for (var lesson : lessons) {
      var row = db.queryForMap("SELECT body,state FROM learning_lessons WHERE slug=? AND revision=1", lesson.slug());
      assertEquals("draft", row.get("state"));
      assertEquals(mapper.valueToTree(lesson), mapper.readTree(row.get("body").toString()));
    }
  }
}
