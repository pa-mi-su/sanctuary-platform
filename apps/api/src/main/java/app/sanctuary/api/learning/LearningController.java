package app.sanctuary.api.learning;

import static app.sanctuary.api.learning.LearningModels.*;

import app.sanctuary.api.user.service.UserAccountService;
import app.sanctuary.api.user.web.CurrentUser;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class LearningController {
  private final LearningService service;
  private final UserAccountService accounts;

  public LearningController(LearningService service, UserAccountService accounts) {
    this.service = service;
    this.accounts = accounts;
  }

  private UUID user(Authentication authentication) {
    if (authentication == null
        || !(authentication.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt))
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.UNAUTHORIZED, "Sign in to Learn Your Faith.");
    return accounts.ensureAccount(CurrentUser.from(authentication)).id();
  }

  @GetMapping("/content/learn/library")
  public Page<Summary> library(
      Authentication auth,
      @RequestParam String audience,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "20") int limit) {
    return service.library(audience, after, limit, user(auth));
  }

  @GetMapping("/content/learn/lessons/{id}")
  public Lesson lesson(Authentication auth, @PathVariable UUID id) {
    user(auth);
    return service.read(id);
  }

  @GetMapping("/content/learn/daily")
  public Daily daily(Authentication auth, @RequestParam String audience) {
    user(auth);
    return service.daily(audience);
  }

  @GetMapping("/content/learn/cards")
  public Page<Card> cards(
      Authentication auth,
      @RequestParam String audience,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "20") int limit) {
    user(auth);
    return service.cards(audience, after, limit);
  }

  @GetMapping("/me/learn/library")
  public Page<Summary> mine(
      Authentication auth,
      @RequestParam String audience,
      @RequestParam(required = false) UUID after,
      @RequestParam(defaultValue = "20") int limit) {
    return service.library(audience, after, limit, user(auth));
  }

  @PostMapping("/me/learn/reading")
  public ReadingProgress reading(Authentication auth, @Valid @RequestBody ReadingUpdate body) {
    return service.recordReading(user(auth), body);
  }

  @GetMapping("/me/learn/profile")
  public Map<String, Object> profile(Authentication auth) {
    var p = service.profile(user(auth));
    return p == null ? Map.of() : Map.of("audience", p.audience(), "level", p.level());
  }

  @PutMapping("/me/learn/profile")
  public Profile profile(Authentication auth, @Valid @RequestBody Profile body) {
    return service.saveProfile(user(auth), body);
  }

  @PostMapping("/me/learn/runs")
  public Run start(Authentication auth, @Valid @RequestBody Start body) {
    return service.start(user(auth), body);
  }

  @GetMapping("/me/learn/runs/{id}")
  public Run run(Authentication auth, @PathVariable UUID id) {
    return service.run(user(auth), id);
  }

  @PostMapping("/me/learn/runs/{id}/answers/{questionId}")
  public Run answer(
      Authentication auth,
      @PathVariable UUID id,
      @PathVariable UUID questionId,
      @Valid @RequestBody Answer body) {
    return service.answer(user(auth), id, questionId, body);
  }

  @GetMapping("/me/learn/review")
  public List<Card> due(Authentication auth, @RequestParam String audience) {
    return service.due(user(auth), audience);
  }

  @PostMapping("/me/learn/review")
  public ReviewState review(Authentication auth, @Valid @RequestBody Review body) {
    return service.review(user(auth), body);
  }
}
