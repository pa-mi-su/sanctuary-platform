package app.sanctuary.api.learning;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;

public final class LearningModels {
  private LearningModels() {}

  public record Source(
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 2000) @Pattern(regexp = "https://[^\\s]+") String url) {}

  public record Question(
      @NotBlank @Pattern(regexp = "[a-z0-9-]{1,80}") String key,
      @NotBlank @Size(max = 600) String prompt,
      @NotNull @Size(min = 2, max = 4) List<@NotBlank @Size(max = 300) String> options,
      @Min(0) @Max(3) int correctOption,
      @NotBlank @Size(max = 2000) String explanation,
      @NotEmpty @Size(max = 5) List<@Valid Source> sources) {}

  public record LessonDraft(
      @NotBlank @Pattern(regexp = "[a-z0-9-]{1,100}") String slug,
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 500) String summary,
      @NotBlank @Pattern(regexp = "family|explore|deepen") String audience,
      @NotBlank @Pattern(regexp = "[a-z0-9-]{1,80}") String unitKey,
      @NotBlank @Size(max = 160) String unitTitle,
      @Min(1) @Max(10000) int position,
      @Min(1) @Max(3) int level,
      @NotBlank @Size(max = 12000) String reading,
      @NotEmpty @Size(max = 8) List<@Valid Source> sources,
      @NotNull @Size(min = 3, max = 10) List<@Valid Question> questions) {}

  public record SaveDraft(
      @NotNull @Valid LessonDraft lesson,
      @Min(0) int expectedVersion,
      @NotBlank @Size(min = 3, max = 1000) String reason) {}

  public record Publish(
      @Min(1) int expectedVersion,
      @AssertTrue boolean reviewed,
      @NotBlank @Size(min = 3, max = 1000) String reason) {}

  public record Schedule(
      @NotNull LocalDate day,
      @NotBlank @Pattern(regexp = "family|explore|deepen") String audience,
      @NotNull @Size(min = 5, max = 5) List<UUID> questionIds,
      @NotBlank @Size(min = 3, max = 1000) String reason) {}

  public record ScheduledDaily(LocalDate day, String audience, List<UUID> questionIds) {}

  public record Withdrawal(
      @NotNull LocalDate day,
      @Pattern(regexp = "family|explore|deepen") @NotBlank String audience,
      @NotBlank @Size(min = 3, max = 1000) String reason) {}

  public record Profile(
      @NotBlank @Pattern(regexp = "family|explore|deepen") String audience,
      @Min(1) @Max(3) int level) {}

  public record Start(
      @NotNull UUID requestId,
      UUID lessonId,
      boolean daily,
      @NotBlank @Pattern(regexp = "family|explore|deepen") String audience) {}

  public record ReadingUpdate(@NotNull UUID lessonId, @Min(0) int step) {}

  public record ReadingProgress(
      UUID lessonId, int highestStep, int totalSteps, OffsetDateTime lastViewedAt) {}

  public record Answer(@Min(0) @Max(3) int selected) {}

  public record Review(@NotNull UUID eventId, @NotNull UUID questionId, boolean remembered) {}

  public record Summary(
      UUID id,
      String slug,
      int revision,
      String title,
      String summary,
      String audience,
      String unitKey,
      String unitTitle,
      int position,
      int level,
      boolean completed) {}

  public record Prompt(UUID id, String prompt, List<String> options) {}

  public record Feedback(
      UUID questionId,
      int selected,
      int correctOption,
      boolean correct,
      String explanation,
      List<Source> sources) {}

  public record Lesson(
      UUID id, String title, String reading, List<Source> sources, List<Prompt> questions) {}

  public record Daily(
      LocalDate day, String audience, OffsetDateTime resetsAt, List<Prompt> questions) {}

  public record Run(
      UUID id,
      String mode,
      UUID lessonId,
      LocalDate day,
      List<Prompt> questions,
      List<Feedback> answers,
      int score,
      boolean completed) {}

  public record Card(
      UUID id, String prompt, String answer, String explanation, List<Source> sources) {}

  public record Page<T>(List<T> items, UUID nextCursor) {}

  public record ReviewState(UUID questionId, int stage, OffsetDateTime dueAt) {}

  public record AdminLesson(
      UUID id,
      int revision,
      int editVersion,
      String state,
      String reviewedBy,
      LessonDraft lesson,
      List<UUID> questionIds) {}
}
