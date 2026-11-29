package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;

import java.time.*;
import java.util.*;

final class LearningRules {
  private LearningRules() {}

  static final List<Integer> REVIEW_DAYS = List.of(1, 3, 7, 14, 30);

  static int nextStage(int current, boolean remembered) {
    return remembered ? Math.min(4, current + 1) : 0;
  }

  static OffsetDateTime nextDue(OffsetDateTime now, int stage) {
    return now.plusDays(REVIEW_DAYS.get(stage));
  }

  static void validate(LessonDraft lesson) {
    lesson.sources().forEach(LearningRules::validateSource);
    lesson.questions().forEach(q -> q.sources().forEach(LearningRules::validateSource));
    if (lesson.questions().stream().map(Question::key).distinct().count()
        != lesson.questions().size())
      throw new IllegalArgumentException("Question keys must be unique within a lesson.");
    for (var q : lesson.questions()) {
      if (q.correctOption() >= q.options().size())
        throw new IllegalArgumentException("Every answer must refer to an existing option.");
      if (q.options().stream().map(s -> s.trim().toLowerCase(Locale.ROOT)).distinct().count()
          != q.options().size())
        throw new IllegalArgumentException("Answer options must be different.");
    }
  }

  private static void validateSource(Source source) {
    try {
      var uri = java.net.URI.create(source.url());
      if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null)
        throw new IllegalArgumentException(
            "Source references must be absolute HTTPS URLs without credentials.");
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException(
          "Source references must be absolute HTTPS URLs without credentials.");
    }
  }

  static Feedback grade(UUID id, Question q, int selected) {
    if (selected < 0 || selected >= q.options().size())
      throw new IllegalArgumentException("Choose an available answer.");
    return new Feedback(
        id,
        selected,
        q.correctOption(),
        selected == q.correctOption(),
        q.explanation(),
        q.sources());
  }
}
