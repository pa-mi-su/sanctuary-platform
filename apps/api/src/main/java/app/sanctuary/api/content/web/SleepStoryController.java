package app.sanctuary.api.content.web;

import app.sanctuary.api.content.support.SupportedLanguage;
import app.sanctuary.api.content.sleep.SleepMedia;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/content/sleep-stories")
public class SleepStoryController {
    private final JdbcTemplate db; private final SleepMedia media;
    @Autowired public SleepStoryController(JdbcTemplate db,SleepMedia media) { this.db=db;this.media=media; }
    public SleepStoryController(JdbcTemplate db) { this(db,new SleepMedia(db,"https://api.mydailysanctuary.com")); }
    public record Story(String id,String slug,String title,String imageUrl,String audioUrl,String kind,String scriptureReference,String bibleTranslation,String description,String transcript,String availability) {}
    public List<Story> list(String lang) { return list(lang,"story"); }
    @GetMapping
    public List<Story> list(@RequestParam(defaultValue="en") String lang,@RequestParam(defaultValue="story") String kind) {
        if(!Set.of("story","scripture").contains(kind)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported sleep catalog kind");
        return query(lang,false,false,"kind = ?",kind);
    }
    @GetMapping("/{slug}")
    public Story detail(@PathVariable String slug,@RequestParam(defaultValue="en") String lang) {
        return query(lang,true,false,"slug = ?",slug).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    public List<Story> previews(String lang,String kind) {
        if(!Set.of("story","scripture").contains(kind)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported sleep catalog kind");
        return query(lang,false,true,"kind = ?",kind);
    }
    public Story preview(String slug,String lang) {
        return query(lang,false,true,"slug = ?",slug).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private List<Story> query(String lang,boolean detail,boolean preview,String condition,String value) {
        String locale=SupportedLanguage.from(lang).code();
        String sql="SELECT *,coalesce(nullif(btrim(title_"+locale+"),''),title_en) AS localized_title,coalesce(nullif(btrim(description_"+locale+"),''),description_en) AS localized_description,"+
            (detail?"coalesce(nullif(btrim(transcript_"+locale+"),''),transcript_en)":"''")+" AS localized_transcript FROM sleep_stories WHERE status IN ('coming_soon','published') AND "+condition+" ORDER BY sort_order,id LIMIT 100";
        var auth=SecurityContextHolder.getContext().getAuthentication();String subject=auth==null?"internal":auth.getName();
        return db.query(sql,(rs,row)-> {
            String cover=rs.getString("cover_key"),audio=rs.getString("audio_media_id");
            // Covers are public discovery artwork; audio credentials are issued only to members.
            return new Story(rs.getString("id"),rs.getString("slug"),rs.getString("localized_title"),
                cover.isEmpty()?"":media.url("cover:"+cover,subject),
                preview || !rs.getString("status").equals("published") || audio==null?"":media.url("audio:"+audio,subject),
                rs.getString("kind"),rs.getString("scripture_reference"),rs.getString("bible_translation"),
                rs.getString("localized_description"),rs.getString("localized_transcript"),rs.getString("status"));
        },value);
    }
}
