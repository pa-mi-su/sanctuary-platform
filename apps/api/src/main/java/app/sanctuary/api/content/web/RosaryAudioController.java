package app.sanctuary.api.content.web;

import app.sanctuary.api.content.dto.RosaryNarration;
import app.sanctuary.api.content.sleep.SleepMedia;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class RosaryAudioController {
    private final JdbcTemplate db;
    private final SleepMedia media;
    @org.springframework.beans.factory.annotation.Autowired
    private app.sanctuary.api.content.shared.SharedRosaryLibrary rosaries;
    public RosaryAudioController(JdbcTemplate db, SleepMedia media) { this.db=db; this.media=media; }

    @GetMapping("/content/prayers/{slug}/narration/{lang}/{asset}")
    public ResponseEntity<StreamingResponseBody> audio(@PathVariable String slug, @PathVariable String lang,
            @PathVariable UUID asset, @RequestHeader(value="Range",required=false) String range) {
        if (!RosaryNarration.guided(slug) || !Set.of("en","es","pl").contains(lang))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(rosaries!=null && rosaries.active()) {
            var live=rosaries.live(slug,lang);
            if(live!=null) {
                if(!asset.equals(live.asset()) || live.playback()==null ||
                    !(live.playback().equals(asset.toString()) || live.playback().startsWith(asset+"|")))
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT).cacheControl(CacheControl.noStore())
                    .location(java.net.URI.create(rosaries.audioUrl(asset))).build();
            }
        }
        String sql = "SELECT EXISTS(SELECT 1 FROM prayers WHERE category='rosary' AND slug=? AND audio_media_id_%1$s=? AND split_part(playback_%1$s,'|',1)=? AND btrim(body_%1$s)<>'')".formatted(lang);
        if (!Boolean.TRUE.equals(db.queryForObject(sql,Boolean.class,slug,asset,asset.toString())))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return media.publishedRosaryAudio(asset,range);
    }
}
