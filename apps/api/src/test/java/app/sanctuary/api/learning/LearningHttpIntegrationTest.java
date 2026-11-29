package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "sanctuary.auth.enabled=false",
      "sanctuary.admin.enabled=false",
      "sanctuary.push.enabled=false"
    })
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(
    named = "ADMIN_TEST_DB_URL",
    matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*_test")
class LearningHttpIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired LearningService service;
  @Autowired JdbcTemplate db;

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", () -> System.getenv("ADMIN_TEST_DB_URL"));
    r.add("spring.datasource.username", () -> "sanctuary_test");
    r.add("spring.datasource.password", () -> "sanctuary_test");
  }

  @Test
  void publicPromptsNeverIncludeAnswersAndGuestWritesFailClosed() throws Exception {
    var draft =
        service.save(
            "test-editor",
            null,
            new SaveDraft(
                LearningRulesTest.draft("test-http-" + UUID.randomUUID()),
                0,
                "Create HTTP fixture"));
    try {
      mvc.perform(get("/content/learn/lessons/" + draft.id())).andExpect(status().isNotFound());
      var published =
          service.publish(
              "test-reviewer",
              draft.id(),
              new Publish(draft.editVersion(), true, "Review HTTP fixture"));
      mvc.perform(get("/content/learn/lessons/" + published.id()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.questions[0].prompt").exists())
          .andExpect(jsonPath("$.questions[0].correctOption").doesNotExist())
          .andExpect(jsonPath("$.questions[0].explanation").doesNotExist());
      mvc.perform(get("/me/learn/profile")).andExpect(status().isUnauthorized());
      mvc.perform(
              post("/me/learn/runs")
                  .contentType("application/json")
                  .content(
                      "{\"requestId\":\""
                          + UUID.randomUUID()
                          + "\",\"lessonId\":\""
                          + published.id()
                          + "\",\"daily\":false,\"audience\":\"family\"}"))
          .andExpect(status().isUnauthorized());
      mvc.perform(get("/content/learn/library").param("audience", "unknown"))
          .andExpect(status().isBadRequest());
      mvc.perform(
              get("/content/learn/library")
                  .param("audience", "family")
                  .param("after", "not-a-uuid"))
          .andExpect(status().isBadRequest());
      mvc.perform(get("/admin-api/learning/lessons")).andExpect(status().isForbidden());
      mvc.perform(get("/admin-api/learning/lessons").header("X-Sanctuary-Admin", "1"))
          .andExpect(status().isServiceUnavailable());
    } finally {
      db.update("DELETE FROM learning_questions WHERE lesson_id=?", draft.id());
      db.update("DELETE FROM learning_lessons WHERE id=?", draft.id());
    }
  }
}
