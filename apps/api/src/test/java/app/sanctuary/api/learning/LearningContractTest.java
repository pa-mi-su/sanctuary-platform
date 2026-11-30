package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;
import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import org.junit.jupiter.api.Test;

class LearningContractTest {
  @Test
  void sharedExamplesRoundTripWithServerDtos() throws Exception {
    var mapper =
        new ObjectMapper()
            .findAndRegisterModules()
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    var examples = mapper.readTree(Path.of("../../contracts/learning/v1/examples.json").toFile());
    assertEquals(16, examples.size());
    var fields = examples.fields();
    while (fields.hasNext()) {
      var entry = fields.next();
      var key = entry.getKey();
      var body = entry.getValue();
      Object decoded;
      if (key.startsWith("library-"))
        decoded =
            mapper.convertValue(
                body, mapper.getTypeFactory().constructParametricType(Page.class, Summary.class));
      else if (key.startsWith("lesson-")) decoded = mapper.treeToValue(body, Lesson.class);
      else if (key.startsWith("cards-"))
        decoded =
            mapper.convertValue(
                body, mapper.getTypeFactory().constructParametricType(Page.class, Card.class));
      else if (key.startsWith("daily-")) decoded = mapper.treeToValue(body, Daily.class);
      else if (key.startsWith("run-")) decoded = mapper.treeToValue(body, Run.class);
      else decoded = mapper.treeToValue(body, ReviewState.class);
      assertEquals(body, mapper.valueToTree(decoded), key);
    }
  }
  @Test
  void initialCurriculumHasTwoValidSourcedLessonsPerAudience() throws Exception {
    var mapper = new ObjectMapper();
    var lessons = mapper.readValue(Path.of("../../content/learning/initial-curriculum.en.json").toFile(), LessonDraft[].class);
    assertEquals(6, lessons.length);
    try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
      for (var lesson : lessons) {
        assertTrue(factory.getValidator().validate(lesson).isEmpty(), lesson.slug());
        LearningRules.validate(lesson);
        assertEquals(5, lesson.questions().size());
      }
    }
    for (var audience : java.util.List.of("family", "explore", "deepen")) {
      var path = java.util.Arrays.stream(lessons).filter(l -> l.audience().equals(audience)).toList();
      assertEquals(2, path.size());
      assertEquals(java.util.Set.of(1, 2), path.stream().map(LessonDraft::position).collect(java.util.stream.Collectors.toSet()));
    }
  }
}
