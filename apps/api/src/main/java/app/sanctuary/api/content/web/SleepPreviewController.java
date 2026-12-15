package app.sanctuary.api.content.web;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

/** Public discovery metadata only. Full narration and transcripts stay member-only. */
@RestController
@RequestMapping("/content/sleep-previews")
public class SleepPreviewController {
    private final SleepStoryController library;
    public SleepPreviewController(SleepStoryController library) { this.library=library; }
    @GetMapping
    public List<SleepStoryController.Story> list(@RequestParam(defaultValue="en") String lang,@RequestParam(defaultValue="story") String kind) { return library.previews(lang,kind); }
    @GetMapping("/{slug}")
    public SleepStoryController.Story detail(@PathVariable String slug,@RequestParam(defaultValue="en") String lang) { return library.preview(slug,lang); }

    // Write the public endpoint's response directly. A servlet error redispatch
    // to the protected /error path can otherwise replace the 404 with a 401.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> previewError(ResponseStatusException error) {
        String message = error.getStatusCode().equals(HttpStatus.NOT_FOUND)
            ? "This sleep story was not found." : "The sleep preview request could not be completed.";
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
    }
}
