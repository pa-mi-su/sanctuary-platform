package app.sanctuary.api.content.web;

import java.util.List;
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
}
