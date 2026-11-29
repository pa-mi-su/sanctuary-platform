package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;

import app.sanctuary.api.admin.AdminAuthService;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/admin-api/learning", headers = "X-Sanctuary-Admin=1")
public class LearningAdminController {
  private final LearningService service;
  private final AdminAuthService auth;

  public LearningAdminController(LearningService service, AdminAuthService auth) {
    this.service = service;
    this.auth = auth;
  }

  @GetMapping("/lessons")
  public List<AdminLesson> list(
      @RequestHeader(value = "Authorization", required = false) String token,
      @RequestParam(defaultValue = "0") int page) {
    auth.authenticate(token);
    return service.drafts(page);
  }

  @PostMapping("/lessons")
  public AdminLesson create(
      @RequestHeader(value = "Authorization", required = false) String token,
      @Valid @RequestBody SaveDraft body) {
    return service.save(auth.authenticate(token), null, body);
  }

  @PutMapping("/lessons/{id}")
  public AdminLesson save(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @Valid @RequestBody SaveDraft body) {
    return service.save(auth.authenticate(token), id, body);
  }

  @PostMapping("/lessons/{id}/publish")
  public AdminLesson publish(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @Valid @RequestBody Publish body) {
    return service.publish(auth.authenticate(token), id, body);
  }

  @PostMapping("/lessons/{id}/retire")
  public void retire(
      @RequestHeader(value = "Authorization", required = false) String token,
      @PathVariable UUID id,
      @Valid @RequestBody Publish body) {
    service.retire(auth.authenticate(token), id, body);
  }

  @GetMapping("/daily")
  public List<ScheduledDaily> scheduleOverview(
      @RequestHeader(value = "Authorization", required = false) String token) {
    auth.authenticate(token);
    return service.scheduleOverview();
  }

  @PostMapping("/daily/withdraw")
  public void withdraw(
      @RequestHeader(value = "Authorization", required = false) String token,
      @Valid @RequestBody Withdrawal body) {
    service.cancelSchedule(auth.authenticate(token), body.day(), body.audience(), body.reason());
  }

  @PostMapping("/daily")
  public void schedule(
      @RequestHeader(value = "Authorization", required = false) String token,
      @Valid @RequestBody Schedule body) {
    service.schedule(auth.authenticate(token), body);
  }
}
