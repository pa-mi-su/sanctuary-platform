package app.sanctuary.api.content.web;

import app.sanctuary.api.content.support.SupportedLanguage;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/content/sleep-stories")
public class SleepStoryController {
    private final JdbcTemplate db;
    public SleepStoryController(JdbcTemplate db) { this.db = db; }
    public record Story(String id, String slug, String title, String imageUrl, String audioUrl) {}

    @GetMapping
    public List<Story> list(@RequestParam(defaultValue = "en") String lang) {
        // The identifier is a server-owned enum value, never raw request text.
        String title = "title_" + SupportedLanguage.from(lang).code();
        return db.query("SELECT id, slug, coalesce(nullif(btrim(" + title + "), ''), title_en) AS title, image_url, audio_url "
            + "FROM sleep_stories WHERE status = 'published' ORDER BY sort_order, id LIMIT 100",
            (rs, row) -> new Story(rs.getString("id"), rs.getString("slug"), rs.getString("title"),
                rs.getString("image_url"), rs.getString("audio_url")));
    }
}
