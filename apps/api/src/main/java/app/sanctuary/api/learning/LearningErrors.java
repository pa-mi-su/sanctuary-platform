package app.sanctuary.api.learning;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = {LearningController.class, LearningAdminController.class})
public class LearningErrors {
  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<?> request(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(
            Map.of(
                "message",
                e.getReason() == null
                    ? "Learning request could not be completed."
                    : e.getReason()));
  }

  @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
  ResponseEntity<?> invalid() {
    return ResponseEntity.badRequest()
        .body(
            Map.of(
                "message",
                "Check all required fields, answer options and HTTPS source references."));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<?> conflict() {
    return ResponseEntity.status(409)
        .body(
            Map.of(
                "message",
                "This content changed or already has a draft. Reload the learning library before"
                    + " trying again."));
  }
}
