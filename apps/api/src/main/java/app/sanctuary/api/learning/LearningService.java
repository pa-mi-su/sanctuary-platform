package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LearningService {
  private final JdbcTemplate db;
  private final ObjectMapper json;
  private final Clock clock;

  @org.springframework.beans.factory.annotation.Autowired
  public LearningService(JdbcTemplate db, ObjectMapper json) {
    this(db, json, Clock.systemUTC());
  }

  LearningService(JdbcTemplate db, ObjectMapper json, Clock clock) {
    this.db = db;
    this.json = json;
    this.clock = clock;
  }

  private OffsetDateTime now() {
    return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
  }

  private LocalDate today() {
    return now().toLocalDate();
  }

  private static ResponseStatusException error(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }

  private String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException("Learning content encoding failed", e);
    }
  }

  private <T> T decode(String value, Class<T> type) {
    try {
      return json.readValue(value, type);
    } catch (Exception e) {
      throw new IllegalStateException("Learning content decoding failed", e);
    }
  }

  private record Row(
      UUID id, int revision, int editVersion, String state, String reviewer, LessonDraft lesson) {}

  private Row row(ResultSet rs, int index) throws SQLException {
    return new Row(
        rs.getObject("id", UUID.class),
        rs.getInt("revision"),
        rs.getInt("edit_version"),
        rs.getString("state"),
        rs.getString("reviewed_by"),
        decode(rs.getString("body"), LessonDraft.class));
  }

  private Row lesson(UUID id) {
    return db.query("SELECT * FROM learning_lessons WHERE id=?", this::row, id).stream()
        .findFirst()
        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Lesson not found."));
  }

  private record Q(UUID id, UUID lessonId, Question body) {}

  private Q question(UUID id) {
    return db
        .query(
            "SELECT * FROM learning_questions WHERE id=?",
            (rs, n) ->
                new Q(
                    rs.getObject("id", UUID.class),
                    rs.getObject("lesson_id", UUID.class),
                    decode(rs.getString("body"), Question.class)),
            id)
        .stream()
        .findFirst()
        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Question not found."));
  }

  private List<UUID> questionIds(UUID lesson) {
    return db.query(
        "SELECT id FROM learning_questions WHERE lesson_id=? ORDER BY ordinal",
        (rs, n) -> rs.getObject(1, UUID.class),
        lesson);
  }

  private Q questionRow(ResultSet rs, int n) throws SQLException {
    return new Q(
        rs.getObject("id", UUID.class),
        rs.getObject("lesson_id", UUID.class),
        decode(rs.getString("body"), Question.class));
  }

  private List<Q> questions(UUID lessonId) {
    return db.query(
        "SELECT * FROM learning_questions WHERE lesson_id=? ORDER BY ordinal",
        this::questionRow,
        lessonId);
  }

  private Map<UUID, Q> questions(List<UUID> ids) {
    String array = "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}";
    var result = new HashMap<UUID, Q>();
    db.query("SELECT * FROM learning_questions WHERE id=ANY(?::uuid[])", this::questionRow, array)
        .forEach(q -> result.put(q.id(), q));
    return result;
  }

  private Prompt prompt(Q row) {
    var q = row.body();
    return new Prompt(row.id(), q.prompt(), q.options());
  }

  private Card card(Q row) {
    var q = row.body();
    return new Card(
        row.id(), q.prompt(), q.options().get(q.correctOption()), q.explanation(), q.sources());
  }

  private void lockUser(UUID user) {
    db.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE", UUID.class, user);
  }

  private static UUID[] ids(Array array) throws SQLException {
    return (UUID[]) array.getArray();
  }

  private void audience(String audience) {
    if (!Set.of("family", "explore", "deepen").contains(audience))
      throw error(HttpStatus.BAD_REQUEST, "Choose a learning path.");
  }

  public Page<Summary> library(String audience, UUID after, int limit, UUID user) {
    audience(audience);
    limit = Math.max(1, Math.min(50, limit));
    int position = 0;
    if (after != null) {
      var cursor =
          db.query(
              "SELECT position FROM learning_lessons WHERE id=? AND audience=? AND state<>'draft'",
              (rs, n) -> rs.getInt(1),
              after,
              audience);
      if (cursor.isEmpty()) throw error(HttpStatus.BAD_REQUEST, "Invalid learning path cursor.");
      position = cursor.getFirst();
    }
    // Published positions are immutable; the composite key preserves curriculum order.
    var rows =
        db.query(
            "SELECT * FROM learning_lessons WHERE state='published' AND audience=? AND"
                + " (position,id)>(?,?) ORDER BY position,id LIMIT ?",
            this::row,
            audience,
            position,
            after == null ? new UUID(0, 0) : after,
            limit + 1);
    var completed =
        user == null
            ? Set.<String>of()
            : new HashSet<>(
                db.query(
                    "SELECT DISTINCT l.slug FROM learning_runs r JOIN learning_lessons l ON"
                        + " l.id=r.lesson_id WHERE r.user_id=? AND r.completed_at IS NOT NULL",
                    (rs, n) -> rs.getString(1),
                    user));
    var items =
        rows.stream()
            .limit(limit)
            .map(
                r -> {
                  var l = r.lesson();
                  return new Summary(
                      r.id(),
                      l.slug(),
                      r.revision(),
                      l.title(),
                      l.summary(),
                      l.audience(),
                      l.unitKey(),
                      l.unitTitle(),
                      l.position(),
                      l.level(),
                      completed.contains(l.slug()));
                })
            .toList();
    return new Page<>(items, rows.size() > limit ? items.getLast().id() : null);
  }

  public Lesson read(UUID id) {
    var row = lesson(id);
    if (!row.state().equals("published"))
      throw error(HttpStatus.NOT_FOUND, "Lesson not available.");
    return new Lesson(
        id,
        row.lesson().title(),
        row.lesson().reading(),
        row.lesson().sources(),
        questions(id).stream().map(this::prompt).toList());
  }

  @Transactional
  public ReadingProgress recordReading(UUID user, ReadingUpdate body) {
    lockUser(user);
    var row = lesson(body.lessonId());
    if (!row.state().equals("published"))
      throw error(HttpStatus.NOT_FOUND, "Lesson not available.");
    int total = Math.max(1, row.lesson().reading().strip().split("\n\\s*\n").length);
    if (body.step() >= total) throw error(HttpStatus.BAD_REQUEST, "Reading page does not exist.");
    db.update(
        "INSERT INTO"
            + " learning_reading_progress(user_id,lesson_id,highest_step,total_steps,first_viewed_at,last_viewed_at)"
            + " VALUES (?,?,?,?,?,?) ON CONFLICT(user_id,lesson_id) DO UPDATE SET"
            + " highest_step=GREATEST(learning_reading_progress.highest_step,excluded.highest_step),last_viewed_at=excluded.last_viewed_at",
        user,
        body.lessonId(),
        body.step(),
        total,
        now(),
        now());
    return db.queryForObject(
        "SELECT * FROM learning_reading_progress WHERE user_id=? AND lesson_id=?",
        (rs, n) ->
            new ReadingProgress(
                body.lessonId(),
                rs.getInt("highest_step"),
                rs.getInt("total_steps"),
                rs.getObject("last_viewed_at", OffsetDateTime.class)),
        user,
        body.lessonId());
  }

  public Daily daily(String audience) {
    audience(audience);
    var ids =
        db
            .query(
                "SELECT question_ids FROM learning_daily_sets WHERE day=? AND audience=?",
                (rs, n) -> List.of(ids(rs.getArray(1))),
                today(),
                audience)
            .stream()
            .findFirst()
            .orElse(List.of());
    if (ids.isEmpty())
      return new Daily(
          today(),
          audience,
          today().plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC),
          List.of());
    var rows = questions(ids);
    var available =
        db.queryForObject(
            "SELECT count(*) FROM learning_questions q JOIN learning_lessons l ON l.id=q.lesson_id"
                + " WHERE q.id=ANY(?::uuid[]) AND l.state IN ('published','superseded')",
            Integer.class,
            "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}");
    return new Daily(
        today(),
        audience,
        today().plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC),
        available != null && available == 5
            ? ids.stream().map(rows::get).map(this::prompt).toList()
            : List.of());
  }

  public Page<Card> cards(String audience, UUID after, int limit) {
    audience(audience);
    limit = Math.max(1, Math.min(50, limit));
    var rows =
        db.query(
            "SELECT q.* FROM learning_questions q JOIN learning_lessons l ON l.id=q.lesson_id WHERE"
                + " l.state='published' AND l.audience=? AND q.id>? ORDER BY q.id LIMIT ?",
            this::questionRow,
            audience,
            after == null ? new UUID(0, 0) : after,
            limit + 1);
    var items = rows.stream().limit(limit).map(this::card).toList();
    return new Page<>(items, rows.size() > limit ? items.getLast().id() : null);
  }

  public Profile profile(UUID user) {
    return db
        .query(
            "SELECT audience,level FROM learning_profiles WHERE user_id=?",
            (rs, n) -> new Profile(rs.getString(1), rs.getInt(2)),
            user)
        .stream()
        .findFirst()
        .orElse(null);
  }

  @Transactional
  public Profile saveProfile(UUID user, Profile body) {
    lockUser(user);
    db.update(
        "INSERT INTO learning_profiles(user_id,audience,level) VALUES (?,?,?) ON CONFLICT(user_id)"
            + " DO UPDATE SET audience=excluded.audience,level=excluded.level,updated_at=now()",
        user,
        body.audience(),
        body.level());
    return body;
  }

  private record RunRow(
      UUID id,
      UUID user,
      String mode,
      UUID lesson,
      LocalDate day,
      String audience,
      List<UUID> questions,
      OffsetDateTime completed) {}

  private Optional<RunRow> findRun(UUID id) {
    return db
        .query(
            "SELECT * FROM learning_runs WHERE id=?",
            (rs, n) ->
                new RunRow(
                    rs.getObject("id", UUID.class),
                    rs.getObject("user_id", UUID.class),
                    rs.getString("mode"),
                    rs.getObject("lesson_id", UUID.class),
                    rs.getObject("day", LocalDate.class),
                    rs.getString("audience"),
                    List.of(ids(rs.getArray("question_ids"))),
                    rs.getObject("completed_at", OffsetDateTime.class)),
            id)
        .stream()
        .findFirst();
  }

  public Run run(UUID user, UUID id) {
    var row =
        findRun(id)
            .filter(r -> r.user().equals(user))
            .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Learning session not found."));
    var questions = questions(row.questions());
    var answers =
        db.query(
            "SELECT question_id,selected FROM learning_answers WHERE run_id=? ORDER BY"
                + " answered_at,question_id",
            (rs, n) ->
                LearningRules.grade(
                    rs.getObject(1, UUID.class),
                    questions.get(rs.getObject(1, UUID.class)).body(),
                    rs.getInt(2)),
            id);
    return new Run(
        id,
        row.mode(),
        row.lesson(),
        row.day(),
        row.questions().stream().map(questions::get).map(this::prompt).toList(),
        answers,
        (int) answers.stream().filter(Feedback::correct).count(),
        row.completed() != null);
  }

  @Transactional
  public Run start(UUID user, Start body) {
    lockUser(user);
    var resolved = db.query(
        "SELECT run_id FROM learning_start_requests WHERE user_id=? AND request_id=?",
        (rs, n) -> rs.getObject(1, UUID.class), user, body.requestId());
    var existing = findRun(resolved.isEmpty() ? body.requestId() : resolved.getFirst());
    if (existing.isPresent()) {
      var r = existing.get();
      if (!r.user().equals(user)
          || !r.audience().equals(body.audience())
          || !Objects.equals(r.lesson(), body.lessonId())
          || !r.mode().equals(body.daily() ? "daily" : "lesson"))
        throw error(HttpStatus.CONFLICT, "This request ID belongs to another learning session.");
      return run(user, r.id());
    }
    List<UUID> questions;
    if (body.daily()) {
      if (body.lessonId() != null)
        throw error(HttpStatus.BAD_REQUEST, "A daily challenge cannot specify a lesson.");
      var dailyRun =
          db.query(
              "SELECT id FROM learning_runs WHERE user_id=? AND day=? AND audience=? AND"
                  + " mode='daily'",
              (rs, n) -> rs.getObject(1, UUID.class),
              user,
              today(),
              body.audience());
      if (!dailyRun.isEmpty()) return bindStart(user, body.requestId(), dailyRun.getFirst());
      questions = daily(body.audience()).questions().stream().map(Prompt::id).toList();
      if (questions.size() != 5)
        throw error(HttpStatus.NOT_FOUND, "Today's challenge has not been published yet.");
    } else {
      if (body.lessonId() == null) throw error(HttpStatus.BAD_REQUEST, "Choose a lesson.");
      var l = lesson(body.lessonId());
      if (!l.state().equals("published") || !l.lesson().audience().equals(body.audience()))
        throw error(HttpStatus.NOT_FOUND, "Lesson not available for this path.");
      // Reopen an unfinished run; explicit completed-lesson starts create a fresh run.
      var active =
          db.query(
              "SELECT id FROM learning_runs WHERE user_id=? AND lesson_id=? AND completed_at IS"
                  + " NULL ORDER BY created_at DESC LIMIT 1",
              (rs, n) -> rs.getObject(1, UUID.class),
              user,
              body.lessonId());
      if (!active.isEmpty()) return bindStart(user, body.requestId(), active.getFirst());
      questions = questionIds(body.lessonId());
    }
    var chosen = questions;
    db.update(
        c -> {
          var s =
              c.prepareStatement(
                  "INSERT INTO learning_runs(id,user_id,mode,lesson_id,day,audience,question_ids)"
                      + " VALUES (?,?,?,?,?,?,?)");
          s.setObject(1, body.requestId());
          s.setObject(2, user);
          s.setString(3, body.daily() ? "daily" : "lesson");
          s.setObject(4, body.lessonId());
          s.setObject(5, body.daily() ? today() : null);
          s.setString(6, body.audience());
          s.setArray(7, c.createArrayOf("uuid", chosen.toArray()));
          return s;
        });
    return run(user, body.requestId());
  }

  private Run bindStart(UUID user, UUID requestId, UUID runId) {
    db.update(
        "INSERT INTO learning_start_requests(user_id,request_id,run_id) VALUES (?,?,?)",
        user, requestId, runId);
    return run(user, runId);
  }

  @Transactional
  public Run answer(UUID user, UUID runId, UUID questionId, Answer body) {
    lockUser(user);
    var r =
        findRun(runId)
            .filter(row -> row.user().equals(user))
            .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Learning session not found."));
    if (!r.questions().contains(questionId))
      throw error(HttpStatus.BAD_REQUEST, "Question does not belong to this session.");
    var saved =
        db.queryForObject(
            "SELECT count(*) FROM learning_answers WHERE run_id=? AND question_id=?",
            Integer.class,
            runId,
            questionId);
    if (saved != null && saved > 0) return run(user, runId);
    if (r.mode().equals("daily") && !r.day().equals(today()))
      throw error(HttpStatus.CONFLICT, "This daily challenge has ended. Start today's challenge.");
    Feedback feedback;
    try {
      feedback = LearningRules.grade(questionId, question(questionId).body(), body.selected());
    } catch (IllegalArgumentException e) {
      throw error(HttpStatus.BAD_REQUEST, e.getMessage());
    }
    db.update(
        "INSERT INTO learning_answers(run_id,question_id,selected,correct) VALUES (?,?,?,?)",
        runId,
        questionId,
        body.selected(),
        feedback.correct());
    db.update(
        "INSERT INTO learning_review_cards(user_id,question_id,due_at) VALUES (?,?,?) ON CONFLICT"
            + " DO NOTHING",
        user,
        questionId,
        now().plusDays(1));
    int total =
        db.queryForObject(
            "SELECT count(*) FROM learning_answers WHERE run_id=?", Integer.class, runId);
    if (total == r.questions().size())
      db.update(
          "UPDATE learning_runs SET completed_at=? WHERE id=? AND completed_at IS NULL",
          now(),
          runId);
    return run(user, runId);
  }

  public List<Card> due(UUID user, String audience) {
    audience(audience);
    return db
        .query(
            "SELECT q.* FROM learning_review_cards c JOIN learning_questions q ON"
                + " q.id=c.question_id JOIN learning_lessons l ON l.id=q.lesson_id WHERE"
                + " c.user_id=? AND c.due_at<=? AND l.state='published' AND l.audience=? ORDER BY"
                + " c.due_at,c.question_id LIMIT 20",
            this::questionRow,
            user,
            now(),
            audience)
        .stream()
        .map(this::card)
        .toList();
  }

  @Transactional
  public ReviewState review(UUID user, Review body) {
    lockUser(user);
    var prior =
        db.query(
            "SELECT question_id,resulting_stage,resulting_due_at,remembered FROM"
                + " learning_review_events WHERE user_id=? AND event_id=?",
            (rs, n) -> {
              if (!rs.getObject(1, UUID.class).equals(body.questionId())
                  || rs.getBoolean(4) != body.remembered())
                throw error(HttpStatus.CONFLICT, "Review request ID has already been used.");
              return new ReviewState(
                  rs.getObject(1, UUID.class), rs.getInt(2), rs.getObject(3, OffsetDateTime.class));
            },
            user,
            body.eventId());
    if (!prior.isEmpty()) return prior.getFirst();
    var q = question(body.questionId());
    if (!lesson(q.lessonId()).state().equals("published"))
      throw error(HttpStatus.NOT_FOUND, "Card no longer available.");
    var states =
        db.query(
            "SELECT stage,due_at FROM learning_review_cards WHERE user_id=? AND question_id=?",
            (rs, n) ->
                new ReviewState(
                    body.questionId(), rs.getInt(1), rs.getObject(2, OffsetDateTime.class)),
            user,
            body.questionId());
    // Reviewing early is allowed, but must not advance an already-future schedule.
    var old = states.isEmpty() ? null : states.getFirst();
    int stage = old == null ? 0 : old.stage();
    if (old == null || !old.dueAt().isAfter(now()) || !body.remembered())
      stage = old == null ? 0 : LearningRules.nextStage(stage, body.remembered());
    var due =
        old != null && old.dueAt().isAfter(now()) && body.remembered()
            ? old.dueAt()
            : LearningRules.nextDue(now(), stage);
    db.update(
        "INSERT INTO learning_review_cards(user_id,question_id,stage,due_at) VALUES (?,?,?,?) ON"
            + " CONFLICT(user_id,question_id) DO UPDATE SET"
            + " stage=excluded.stage,due_at=excluded.due_at",
        user,
        body.questionId(),
        stage,
        due);
    db.update(
        "INSERT INTO"
            + " learning_review_events(user_id,event_id,question_id,remembered,resulting_stage,resulting_due_at)"
            + " VALUES (?,?,?,?,?,?)",
        user,
        body.eventId(),
        body.questionId(),
        body.remembered(),
        stage,
        due);
    return new ReviewState(body.questionId(), stage, due);
  }

  public List<AdminLesson> drafts(int page) {
    if (page < 0 || page > 10000) throw error(HttpStatus.BAD_REQUEST, "Invalid page.");
    return db
        .query(
            "SELECT * FROM learning_lessons ORDER BY created_at DESC,id LIMIT 30 OFFSET ?",
            this::row,
            page * 30)
        .stream()
        .map(this::admin)
        .toList();
  }

  private AdminLesson admin(Row r) {
    return new AdminLesson(
        r.id(),
        r.revision(),
        r.editVersion(),
        r.state(),
        r.reviewer(),
        r.lesson(),
        questionIds(r.id()));
  }

  private void audit(String actor, UUID id, String reason, Object before, Object after) {
    db.update(
        "INSERT INTO"
            + " admin_content_audit(actor_sub,entity,record_id,reason,before_value,after_value)"
            + " VALUES (?,'learning',?,?,?::jsonb,?::jsonb)",
        actor,
        id.toString(),
        reason,
        before == null ? null : encode(before),
        encode(after));
  }

  @Transactional
  public AdminLesson save(String actor, UUID id, SaveDraft body) {
    try {
      LearningRules.validate(body.lesson());
    } catch (IllegalArgumentException e) {
      throw error(HttpStatus.BAD_REQUEST, e.getMessage());
    }
    var l = body.lesson();
    // One advisory lock per stable lesson slug serializes revisions across API instances.
    db.queryForObject(
        "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, l.slug());
    Row before = null;
    if (id == null) {
      id = UUID.randomUUID();
      int revision =
          db.queryForObject(
              "SELECT coalesce(max(revision),0)+1 FROM learning_lessons WHERE slug=?",
              Integer.class,
              l.slug());
      db.update(
          "INSERT INTO learning_lessons(id,slug,revision,audience,unit_key,position,level,body)"
              + " VALUES (?,?,?,?,?,?,?,?::jsonb)",
          id,
          l.slug(),
          revision,
          l.audience(),
          l.unitKey(),
          l.position(),
          l.level(),
          encode(l));
    } else {
      before = lesson(id);
      if (!before.state().equals("draft") || !before.lesson().slug().equals(l.slug()))
        throw error(
            HttpStatus.CONFLICT,
            "Published lessons are immutable. Create a new revision using the same slug.");
      int changed =
          db.update(
              "UPDATE learning_lessons SET"
                  + " audience=?,unit_key=?,position=?,level=?,body=?::jsonb,edit_version=edit_version+1"
                  + " WHERE id=? AND state='draft' AND edit_version=?",
              l.audience(),
              l.unitKey(),
              l.position(),
              l.level(),
              encode(l),
              id,
              body.expectedVersion());
      if (changed != 1)
        throw error(HttpStatus.CONFLICT, "This draft changed. Reload before saving.");
    }
    var result = admin(lesson(id));
    audit(actor, id, body.reason(), before, result);
    return result;
  }

  @Transactional
  public AdminLesson publish(String actor, UUID id, Publish body) {
    var r = lesson(id);
    db.queryForObject(
        "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, r.lesson().slug());
    r = lesson(id);
    if (!r.state().equals("draft") || r.editVersion() != body.expectedVersion())
      throw error(HttpStatus.CONFLICT, "Reload the current draft before publishing.");
    if (!body.reviewed())
      throw error(
          HttpStatus.BAD_REQUEST,
          "Review and confirm accuracy, sources and age suitability before publishing.");
    LearningRules.validate(r.lesson());
    db.update(
        "UPDATE learning_lessons SET state='superseded',edit_version=edit_version+1 WHERE slug=?"
            + " AND state='published'",
        r.lesson().slug());
    int ordinal = 0;
    for (var q : r.lesson().questions())
      db.update(
          "INSERT INTO learning_questions(lesson_id,question_key,ordinal,body) VALUES"
              + " (?,?,?,?::jsonb)",
          id,
          q.key(),
          ordinal++,
          encode(q));
    db.update(
        "UPDATE learning_lessons SET"
            + " state='published',reviewed_by=?,published_at=?,edit_version=edit_version+1 WHERE"
            + " id=?",
        actor,
        now(),
        id);
    var result = admin(lesson(id));
    audit(actor, id, body.reason(), r, result);
    return result;
  }

  @Transactional
  public void retire(String actor, UUID id, Publish body) {
    var r = lesson(id);
    if (db.update(
            "UPDATE learning_lessons SET state='retired',edit_version=edit_version+1 WHERE id=? AND"
                + " edit_version=? AND state IN ('published','superseded')",
            id,
            body.expectedVersion())
        != 1) throw error(HttpStatus.CONFLICT, "Reload the published lesson before retiring it.");
    audit(actor, id, body.reason(), r, admin(lesson(id)));
  }

  public List<ScheduledDaily> scheduleOverview() {
    return db.query(
        "SELECT day,audience,question_ids FROM learning_daily_sets WHERE day>=? AND day<=? ORDER BY"
            + " day,audience",
        (rs, n) ->
            new ScheduledDaily(
                rs.getObject(1, LocalDate.class), rs.getString(2), List.of(ids(rs.getArray(3)))),
        today(),
        today().plusDays(60));
  }

  @Transactional
  public void cancelSchedule(String actor, LocalDate day, String audience, String reason) {
    audience(audience);
    if (!day.isAfter(today()))
      throw error(
          HttpStatus.CONFLICT,
          "Only future challenges can be withdrawn. Today's challenge is fixed.");
    var before =
        db.query(
            "SELECT day,audience,question_ids FROM learning_daily_sets WHERE day=? AND audience=?"
                + " FOR UPDATE",
            (rs, n) ->
                new ScheduledDaily(
                    rs.getObject(1, LocalDate.class),
                    rs.getString(2),
                    List.of(ids(rs.getArray(3)))),
            day,
            audience);
    if (before.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Scheduled challenge not found.");
    db.update("DELETE FROM learning_daily_sets WHERE day=? AND audience=?", day, audience);
    audit(
        actor,
        UUID.randomUUID(),
        reason,
        before.getFirst(),
        Map.of("withdrawn", true, "day", day, "audience", audience));
  }

  @Transactional
  public void schedule(String actor, Schedule body) {
    if (body.day().isBefore(today()) || body.day().isAfter(today().plusDays(730)))
      throw error(
          HttpStatus.BAD_REQUEST, "Schedule a challenge between today and two years from now.");
    if (new HashSet<>(body.questionIds()).size() != 5)
      throw error(HttpStatus.BAD_REQUEST, "Choose five different questions.");
    // Share locks prevent publication/retirement changing the selection mid-validation.
    for (var id : body.questionIds()) {
      var q = question(id);
      var rows =
          db.query("SELECT * FROM learning_lessons WHERE id=? FOR SHARE", this::row, q.lessonId());
      if (rows.isEmpty()
          || !rows.getFirst().state().equals("published")
          || !rows.getFirst().lesson().audience().equals(body.audience()))
        throw error(
            HttpStatus.BAD_REQUEST, "All questions must be published for the selected path.");
    }
    int changed =
        db.update(
            c -> {
              var s =
                  c.prepareStatement(
                      "INSERT INTO learning_daily_sets(day,audience,question_ids,published_by)"
                          + " VALUES (?,?,?,?) ON CONFLICT DO NOTHING");
              s.setObject(1, body.day());
              s.setString(2, body.audience());
              s.setArray(3, c.createArrayOf("uuid", body.questionIds().toArray()));
              s.setString(4, actor);
              return s;
            });
    if (changed != 1)
      throw error(
          HttpStatus.CONFLICT, "This daily challenge is already published and cannot be replaced.");
    audit(actor, UUID.randomUUID(), body.reason(), null, body);
  }
}
