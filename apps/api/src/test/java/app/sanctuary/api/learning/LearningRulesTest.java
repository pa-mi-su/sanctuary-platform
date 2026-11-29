package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;
import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class LearningRulesTest {
  static Source source() {
    return new Source("Catechism", "https://www.vatican.va/archive/ENG0015/_INDEX.HTM");
  }

  static Question question(String key) {
    return new Question(
        key, "Which answer?", List.of("First", "Second"), 0, "An explanation.", List.of(source()));
  }

  static LessonDraft draft(String slug) {
    return new LessonDraft(
        slug,
        "Test lesson",
        "Summary",
        "family",
        "foundations",
        "Foundations",
        1,
        1,
        "Reading.",
        List.of(source()),
        List.of(question("one"), question("two"), question("three")));
  }

  @Test
  void gradesOnlyAvailableOptionsAndReturnsExplanation() {
    var q = question("one");
    assertTrue(LearningRules.grade(UUID.randomUUID(), q, 0).correct());
    assertFalse(LearningRules.grade(UUID.randomUUID(), q, 1).correct());
    assertThrows(
        IllegalArgumentException.class, () -> LearningRules.grade(UUID.randomUUID(), q, 2));
  }

  @Test
  void rejectsDuplicateQuestionKeysAndOptions() {
    var d = draft("example");
    var duplicate =
        new LessonDraft(
            d.slug(),
            d.title(),
            d.summary(),
            d.audience(),
            d.unitKey(),
            d.unitTitle(),
            d.position(),
            d.level(),
            d.reading(),
            d.sources(),
            List.of(question("one"), question("one"), question("two")));
    assertThrows(IllegalArgumentException.class, () -> LearningRules.validate(duplicate));
    var q =
        new Question(
            "one", "Prompt", List.of("Same", " same "), 0, "Explanation", List.of(source()));
    var options =
        new LessonDraft(
            d.slug(),
            d.title(),
            d.summary(),
            d.audience(),
            d.unitKey(),
            d.unitTitle(),
            d.position(),
            d.level(),
            d.reading(),
            d.sources(),
            List.of(q));
    assertThrows(IllegalArgumentException.class, () -> LearningRules.validate(options));
  }

  @Test
  void reviewIntervalsAreBoundedAndAgainResets() {
    assertEquals(4, LearningRules.nextStage(4, true));
    assertEquals(0, LearningRules.nextStage(4, false));
    var now = OffsetDateTime.parse("2026-11-29T23:59:00Z");
    assertEquals(now.plusDays(30), LearningRules.nextDue(now, 4));
    assertEquals(now.plusDays(1), LearningRules.nextDue(now, 0));
  }

  @Test
  void validatesNestedSourcesAndLimits() {
    try (var factory = Validation.buildDefaultValidatorFactory()) {
      var validator = factory.getValidator();
      assertTrue(validator.validate(new SaveDraft(draft("example"), 0, "Create draft")).isEmpty());
      assertFalse(validator.validate(new Publish(1, false, "Publish draft")).isEmpty());
      assertFalse(validator.validate(new Source("Reference", "javascript:alert(1)")).isEmpty());
      assertFalse(validator.validate(new Profile("unknown", 0)).isEmpty());
    }
  }
}
