package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;

import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Read-only reporting over durable learning records; no client analytics claims are trusted. */
@Service
public class LearningProgressService {
  private final JdbcTemplate db;
  private final Clock clock;

  @org.springframework.beans.factory.annotation.Autowired
  public LearningProgressService(JdbcTemplate db) {
    this(db, Clock.systemUTC());
  }

  LearningProgressService(JdbcTemplate db, Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  private OffsetDateTime now() {
    return OffsetDateTime.now(clock);
  }

  private int limit(int value) {
    return Math.max(1, Math.min(50, value));
  }

  public record Learner(
      UUID userId,
      String name,
      String email,
      String audience,
      Integer level,
      int lessonAttempts,
      int completedLessons,
      int dailyAttempts,
      int completedDailies,
      int answers,
      int correctAnswers,
      double accuracy,
      int reviewCards,
      int dueCards,
      int reviewEvents,
      int readingLessons,
      OffsetDateTime lastActivity) {}

  public record Attempt(
      UUID id,
      String title,
      String mode,
      String audience,
      OffsetDateTime startedAt,
      OffsetDateTime completedAt,
      int questionCount,
      int answered,
      int correct,
      OffsetDateTime lastAnswerAt) {}

  public record Reading(
      UUID id,
      String title,
      String audience,
      int highestStep,
      int totalSteps,
      OffsetDateTime firstViewedAt,
      OffsetDateTime lastViewedAt) {}

  public record ReviewCard(
      UUID id,
      String prompt,
      String lesson,
      int stage,
      OffsetDateTime dueAt,
      int reviews,
      OffsetDateTime lastReviewedAt) {}

  public record ActivityDay(
      LocalDate day, int activeLearners, int answers, int completions, int reviews) {}

  public record QuestionInsight(
      UUID id, String prompt, String lesson, int answers, int correct, double accuracy) {}

  public record Overview(
      int accounts,
      int activeLearners,
      int lessonAttempts,
      int lessonCompletions,
      int dailyCompletions,
      int answers,
      int correctAnswers,
      double accuracy,
      int reviewEvents,
      int publishedLessons,
      List<ActivityDay> activity,
      List<QuestionInsight> questions) {}

  private static final String LEARNER_SQL =
      """
      SELECT u.id,coalesce(nullif(u.display_name,''),nullif(u.email,''),'Sanctuary learner') AS name,
        u.email,p.audience,p.level,r.lesson_attempts,r.completed_lessons,r.daily_attempts,r.completed_dailies,
        a.answers,a.correct_answers,c.cards,c.due,e.events,b.readings,
        GREATEST(p.updated_at,r.last_activity,a.last_activity,e.last_activity,b.last_activity) AS last_activity
      FROM selected u LEFT JOIN learning_profiles p ON p.user_id=u.id
      LEFT JOIN LATERAL (SELECT count(*) FILTER(WHERE r.mode='lesson') AS lesson_attempts,
        count(DISTINCT l.slug) FILTER(WHERE r.mode='lesson' AND r.completed_at IS NOT NULL) AS completed_lessons,
        count(*) FILTER(WHERE r.mode='daily') AS daily_attempts,
        count(*) FILTER(WHERE r.mode='daily' AND r.completed_at IS NOT NULL) AS completed_dailies,
        max(GREATEST(r.created_at,r.completed_at)) AS last_activity
        FROM learning_runs r LEFT JOIN learning_lessons l ON l.id=r.lesson_id WHERE r.user_id=u.id) r ON true
      LEFT JOIN LATERAL (SELECT count(*) AS answers,count(*) FILTER(WHERE a.correct) AS correct_answers,
        max(a.answered_at) AS last_activity FROM learning_answers a JOIN learning_runs r ON r.id=a.run_id
        WHERE r.user_id=u.id) a ON true
      LEFT JOIN LATERAL (SELECT count(*) AS cards,count(*) FILTER(WHERE due_at<=?) AS due
        FROM learning_review_cards WHERE user_id=u.id) c ON true
      LEFT JOIN LATERAL (SELECT count(*) AS events,max(created_at) AS last_activity
        FROM learning_review_events WHERE user_id=u.id) e ON true
      LEFT JOIN LATERAL (SELECT count(*) AS readings,max(last_viewed_at) AS last_activity
        FROM learning_reading_progress WHERE user_id=u.id) b ON true
      ORDER BY u.id
      """;

  private Learner learnerRow(ResultSet r, int n) throws SQLException {
    int answers = r.getInt("answers"), correct = r.getInt("correct_answers");
    return new Learner(
        r.getObject("id", UUID.class),
        r.getString("name"),
        r.getString("email"),
        r.getString("audience"),
        r.getObject("level", Integer.class),
        r.getInt("lesson_attempts"),
        r.getInt("completed_lessons"),
        r.getInt("daily_attempts"),
        r.getInt("completed_dailies"),
        answers,
        correct,
        answers == 0 ? 0 : 100.0 * correct / answers,
        r.getInt("cards"),
        r.getInt("due"),
        r.getInt("events"),
        r.getInt("readings"),
        r.getObject("last_activity", OffsetDateTime.class));
  }

  public Page<Learner> learners(String query, UUID after, int requested) {
    int size = limit(requested);
    String q = Objects.toString(query, "").strip().toLowerCase(Locale.ROOT);
    if (q.length() > 100)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search is too long.");
    String pattern = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    var rows =
        db.query(
            "WITH selected AS (SELECT * FROM users WHERE id>? AND (?='' OR"
                + " (lower(coalesce(email,'')) LIKE ? OR lower(coalesce(display_name,'')) LIKE ?))"
                + " ORDER BY id LIMIT ?) "
                + LEARNER_SQL,
            this::learnerRow,
            after == null ? new UUID(0, 0) : after,
            q,
            pattern,
            pattern,
            size + 1,
            now());
    var items = rows.stream().limit(size).toList();
    return new Page<>(items, rows.size() > size ? items.getLast().userId() : null);
  }

  public Learner learner(UUID user) {
    return db
        .query(
            "WITH selected AS (SELECT * FROM users WHERE id=?) " + LEARNER_SQL,
            this::learnerRow,
            user,
            now())
        .stream()
        .findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Learner not found."));
  }

  public void auditView(String actor, UUID user) {
    db.update(
        "INSERT INTO admin_content_audit(actor_sub,entity,record_id,reason,after_value) VALUES"
            + " (?,'learning-progress',?,'Viewed learning progress','{}'::jsonb)",
        actor,
        user.toString());
  }

  public Page<Attempt> attempts(UUID user, UUID after, int requested) {
    int size = limit(requested);
    OffsetDateTime cursor = OffsetDateTime.parse("9999-12-31T23:59:59Z");
    if (after != null)
      cursor =
          db
              .query(
                  "SELECT created_at FROM learning_runs WHERE id=? AND user_id=?",
                  (r, n) -> r.getObject(1, OffsetDateTime.class),
                  after,
                  user)
              .stream()
              .findFirst()
              .orElseThrow(
                  () ->
                      new ResponseStatusException(
                          HttpStatus.BAD_REQUEST, "Invalid attempt cursor."));
    var rows =
        db.query(
            """
            SELECT r.*,coalesce(l.body->>'title','Daily challenge') AS title,
              cardinality(r.question_ids) AS question_count,a.answered,a.correct,a.last_answer
            FROM learning_runs r LEFT JOIN learning_lessons l ON l.id=r.lesson_id
            LEFT JOIN LATERAL (SELECT count(*) AS answered,count(*) FILTER(WHERE correct) AS correct,max(answered_at) AS last_answer
              FROM learning_answers WHERE run_id=r.id) a ON true
            WHERE r.user_id=? AND (r.created_at,r.id)<(?,?) ORDER BY r.created_at DESC,r.id DESC LIMIT ?
            """,
            (r, n) ->
                new Attempt(
                    r.getObject("id", UUID.class),
                    r.getString("title"),
                    r.getString("mode"),
                    r.getString("audience"),
                    r.getObject("created_at", OffsetDateTime.class),
                    r.getObject("completed_at", OffsetDateTime.class),
                    r.getInt("question_count"),
                    r.getInt("answered"),
                    r.getInt("correct"),
                    r.getObject("last_answer", OffsetDateTime.class)),
            user,
            cursor,
            after == null ? new UUID(-1, -1) : after,
            size + 1);
    var items = rows.stream().limit(size).toList();
    return new Page<>(items, rows.size() > size ? items.getLast().id() : null);
  }

  public Page<Reading> reading(UUID user, UUID after, int requested) {
    int size = limit(requested);
    var rows =
        db.query(
            """
            SELECT p.*,l.body->>'title' AS title,l.audience FROM learning_reading_progress p JOIN learning_lessons l ON l.id=p.lesson_id
            WHERE p.user_id=? AND p.lesson_id>? ORDER BY p.lesson_id LIMIT ?
            """,
            (r, n) ->
                new Reading(
                    r.getObject("lesson_id", UUID.class),
                    r.getString("title"),
                    r.getString("audience"),
                    r.getInt("highest_step"),
                    r.getInt("total_steps"),
                    r.getObject("first_viewed_at", OffsetDateTime.class),
                    r.getObject("last_viewed_at", OffsetDateTime.class)),
            user,
            after == null ? new UUID(0, 0) : after,
            size + 1);
    var items = rows.stream().limit(size).toList();
    return new Page<>(items, rows.size() > size ? items.getLast().id() : null);
  }

  public Page<ReviewCard> reviews(UUID user, UUID after, int requested) {
    int size = limit(requested);
    var rows =
        db.query(
            """
            SELECT c.*,q.body->>'prompt' AS prompt,l.body->>'title' AS lesson,e.reviews,e.last_reviewed
            FROM learning_review_cards c JOIN learning_questions q ON q.id=c.question_id JOIN learning_lessons l ON l.id=q.lesson_id
            LEFT JOIN LATERAL (SELECT count(*) AS reviews,max(created_at) AS last_reviewed FROM learning_review_events WHERE user_id=c.user_id AND question_id=c.question_id) e ON true
            WHERE c.user_id=? AND c.question_id>? ORDER BY c.question_id LIMIT ?
            """,
            (r, n) ->
                new ReviewCard(
                    r.getObject("question_id", UUID.class),
                    r.getString("prompt"),
                    r.getString("lesson"),
                    r.getInt("stage"),
                    r.getObject("due_at", OffsetDateTime.class),
                    r.getInt("reviews"),
                    r.getObject("last_reviewed", OffsetDateTime.class)),
            user,
            after == null ? new UUID(0, 0) : after,
            size + 1);
    var items = rows.stream().limit(size).toList();
    return new Page<>(items, rows.size() > size ? items.getLast().id() : null);
  }

  public Overview overview() {
    var cutoff = now().minusDays(30);
    int accounts = db.queryForObject("SELECT count(*) FROM users", Integer.class);
    var runs =
        db.queryForMap(
            "SELECT count(*) FILTER(WHERE mode='lesson' AND created_at>=?) AS lessons,count(*)"
                + " FILTER(WHERE mode='lesson' AND completed_at>=?) AS completed,count(*)"
                + " FILTER(WHERE mode='daily' AND completed_at>=?) AS dailies FROM learning_runs"
                + " WHERE created_at>=? OR completed_at>=?",
            cutoff,
            cutoff,
            cutoff,
            cutoff,
            cutoff);
    var answers =
        db.queryForMap(
            "SELECT count(*) AS total,count(*) FILTER(WHERE correct) AS correct FROM"
                + " learning_answers WHERE answered_at>=?",
            cutoff);
    int reviews =
        db.queryForObject(
            "SELECT count(*) FROM learning_review_events WHERE created_at>=?",
            Integer.class,
            cutoff);
    int active =
        db.queryForObject(
            "SELECT count(*) FROM (SELECT user_id FROM learning_runs WHERE created_at>=? UNION"
                + " SELECT r.user_id FROM learning_answers a JOIN learning_runs r ON r.id=a.run_id"
                + " WHERE a.answered_at>=? UNION SELECT user_id FROM learning_review_events WHERE"
                + " created_at>=? UNION SELECT user_id FROM learning_reading_progress WHERE"
                + " last_viewed_at>=?) u",
            Integer.class,
            cutoff,
            cutoff,
            cutoff,
            cutoff);
    var days =
        db.query(
            """
            WITH activity AS (
              SELECT user_id,(created_at AT TIME ZONE 'UTC')::date AS day,0 AS answers,0 AS completions,0 AS reviews FROM learning_runs WHERE created_at>=?
              UNION ALL SELECT r.user_id,(a.answered_at AT TIME ZONE 'UTC')::date,1,0,0 FROM learning_answers a JOIN learning_runs r ON r.id=a.run_id WHERE a.answered_at>=?
              UNION ALL SELECT user_id,(completed_at AT TIME ZONE 'UTC')::date,0,1,0 FROM learning_runs WHERE completed_at>=?
              UNION ALL SELECT user_id,(created_at AT TIME ZONE 'UTC')::date,0,0,1 FROM learning_review_events WHERE created_at>=?
              UNION ALL SELECT user_id,(last_viewed_at AT TIME ZONE 'UTC')::date,0,0,0 FROM learning_reading_progress WHERE last_viewed_at>=?
            ) SELECT d.day::date,count(DISTINCT a.user_id) AS learners,coalesce(sum(a.answers),0) AS answers,coalesce(sum(a.completions),0) AS completions,coalesce(sum(a.reviews),0) AS reviews
            FROM generate_series(?::date,?::date,interval '1 day') AS d(day) LEFT JOIN activity a ON a.day=d.day::date GROUP BY d.day ORDER BY d.day
            """,
            (r, n) ->
                new ActivityDay(
                    r.getObject("day", LocalDate.class),
                    r.getInt("learners"),
                    r.getInt("answers"),
                    r.getInt("completions"),
                    r.getInt("reviews")),
            cutoff,
            cutoff,
            cutoff,
            cutoff,
            cutoff,
            now().toLocalDate().minusDays(27),
            now().toLocalDate());
    var hard =
        db.query(
            """
            SELECT q.id,q.body->>'prompt' AS prompt,l.body->>'title' AS lesson,count(*) AS answers,count(*) FILTER(WHERE a.correct) AS correct
            FROM learning_answers a JOIN learning_questions q ON q.id=a.question_id JOIN learning_lessons l ON l.id=q.lesson_id WHERE a.answered_at>=?
            GROUP BY q.id,q.body,l.id,l.body ORDER BY (count(*) FILTER(WHERE a.correct))::double precision/count(*),count(*) DESC,q.id LIMIT 8
            """,
            (r, n) ->
                new QuestionInsight(
                    r.getObject("id", UUID.class),
                    r.getString("prompt"),
                    r.getString("lesson"),
                    r.getInt("answers"),
                    r.getInt("correct"),
                    100.0 * r.getInt("correct") / r.getInt("answers")),
            cutoff);
    int total = ((Number) answers.get("total")).intValue(),
        correct = ((Number) answers.get("correct")).intValue();
    return new Overview(
        accounts,
        active,
        ((Number) runs.get("lessons")).intValue(),
        ((Number) runs.get("completed")).intValue(),
        ((Number) runs.get("dailies")).intValue(),
        total,
        correct,
        total == 0 ? 0 : 100.0 * correct / total,
        reviews,
        db.queryForObject(
            "SELECT count(*) FROM learning_lessons WHERE state='published'", Integer.class),
        days,
        hard);
  }
}
