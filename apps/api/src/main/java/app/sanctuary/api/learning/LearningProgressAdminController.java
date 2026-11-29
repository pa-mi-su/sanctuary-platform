package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;
import static app.sanctuary.api.learning.LearningProgressService.*;

import app.sanctuary.api.admin.AdminAuthService;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/admin-api/learning/progress", headers = "X-Sanctuary-Admin=1")
public class LearningProgressAdminController {
  private final LearningProgressService reports;
  private final LearningService learning;
  private final AdminAuthService auth;

  public LearningProgressAdminController(
      LearningProgressService reports, LearningService learning, AdminAuthService auth) {
    this.reports = reports;
    this.learning = learning;
    this.auth = auth;
  }

  @GetMapping("/overview")
  public Overview overview(@RequestHeader(value = "Authorization", required = false) String token) {
    auth.authenticate(token);
    return reports.overview();
  }

  @GetMapping("/learners")
  public Page<Learner> learners(
      @RequestHeader(value = "Authorization", required = false) String token,
      @RequestParam(defaultValue = "") String query,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "30") int limit) {
    auth.authenticate(token);
    return reports.learners(query, after, limit);
  }

  @GetMapping("/learners/{id}")
  public Learner learner(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id) {
    String actor = auth.authenticate(token);
    var result = reports.learner(id);
    reports.auditView(actor, id);
    return result;
  }

  @GetMapping("/learners/{id}/attempts")
  public Page<Attempt> attempts(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "20") int limit) {
    auth.authenticate(token);
    return reports.attempts(id, after, limit);
  }

  @GetMapping("/learners/{id}/reading")
  public Page<Reading> reading(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "20") int limit) {
    auth.authenticate(token);
    return reports.reading(id, after, limit);
  }

  @GetMapping("/learners/{id}/reviews")
  public Page<ReviewCard> reviews(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "20") int limit) {
    auth.authenticate(token);
    return reports.reviews(id, after, limit);
  }

  @GetMapping("/learners/{id}/attempts/{run}")
  public Run run(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @PathVariable UUID run) {
    auth.authenticate(token);
    return learning.run(id, run);
  }
}
