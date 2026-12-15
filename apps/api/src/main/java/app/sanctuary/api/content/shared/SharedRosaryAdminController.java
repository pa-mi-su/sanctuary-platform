package app.sanctuary.api.content.shared;

import app.sanctuary.api.admin.AdminAuthService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.dto.RosaryNarration;
import app.sanctuary.api.content.sleep.SleepMedia;
import java.util.*;

@RestController
public class SharedRosaryAdminController {
    private final SharedRosaryLibrary library;
    private final AdminAuthService auth;
    private final SharedContentObjects objects;
    private final SleepMedia media;
    private final JdbcTemplate db;
    @org.springframework.beans.factory.annotation.Autowired
    private app.sanctuary.api.admin.AdminContentService content;
    public SharedRosaryAdminController(SharedRosaryLibrary library,AdminAuthService auth, SharedContentObjects objects, SleepMedia media, JdbcTemplate db) {
        this.library=library; this.auth=auth; this.objects=objects; this.media=media; this.db=db;
    }
    @PostMapping(value="/admin-api/rosary-media/audio",headers="X-Sanctuary-Admin=1",consumes="multipart/form-data")
    public Object upload(@RequestHeader(value="Authorization",required=false) String token,@RequestParam("file") MultipartFile file) {
        return media.uploadRosary(auth.authenticate(token),file);
    }
    private boolean legacy(String slug,String lang,UUID id) {
        return library.active() && RosaryNarration.guided(slug) && Set.of("en","es","pl").contains(lang)
            && Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM prayers WHERE category='rosary' AND slug=? AND audio_media_id_"+lang+"=?)",Boolean.class,slug,id));
    }
    public record Preview(UUID audioId) {}
    public record Review(SharedRosaryLibrary.Edit edit,app.sanctuary.api.admin.AdminContentService.CardEdit card) {}
    @PutMapping(value="/admin-api/rosary-editions/{slug}/{lang}/review",headers="X-Sanctuary-Admin=1")
    @org.springframework.transaction.annotation.Transactional
    public Object review(@PathVariable String slug,@PathVariable String lang,
        @RequestHeader(value="Authorization",required=false) String token,@RequestBody Review review) {
        String actor=auth.authenticate(token);
        var edit=review.edit();
        if(edit==null || edit.action()==null || !Set.of("draft","coming_soon","archived","published").contains(edit.action()))
            throw new AuthFlowException(HttpStatus.BAD_REQUEST,"Choose an availability.");
        var card=content.prepareRosaryCard(actor,slug,review.card(),edit.action(),edit.reason());
        if(edit.edition()!=null && edit.edition().asset()!=null) adopt(slug,lang,edit.edition().asset());
        // Last operation: a stale revision or a storage failure rolls back the local transaction.
        return Map.of("card",card,"editor",library.save(slug,lang,edit,actor));
    }
    @PostMapping(value="/admin-api/rosary-editions/{slug}/{lang}/preview",headers="X-Sanctuary-Admin=1")
    public Object preview(@PathVariable String slug,@PathVariable String lang,@RequestHeader(value="Authorization",required=false) String token,@RequestBody Preview request) {
        String actor=auth.authenticate(token);
        UUID id=request.audioId();
        if(id!=null && library.active() && objects.mediaExists(id,"rosary-audio")) return Map.of("audioUrl",library.audioUrl(id));
        if(id!=null && legacy(slug,lang,id)) return Map.of("audioUrl",media.url("audio:"+id,"admin:"+actor));
        throw new AuthFlowException(HttpStatus.NOT_FOUND,"Recording unavailable.");
    }

    /** Adopt a pre-existing attachment on explicit save only. Never copy an unrelated sleep recording. */
    private void adopt(String slug,String lang,UUID id) {
        if(objects.mediaExists(id,"rosary-audio") || !legacy(slug,lang,id)) return;
        byte[] bytes; String type;
        if(objects.active()) {
            var source=objects.get(SharedContentObjects.mediaKey(id,"audio"));
            if(source==null) throw new AuthFlowException(HttpStatus.CONFLICT,"Original audio unavailable.");
            bytes=source.bytes(); type=source.type();
        } else {
            var rows=db.queryForList("SELECT data,content_type FROM sleep_media_assets WHERE id=? AND kind='audio'",id);
            if(rows.isEmpty()) throw new AuthFlowException(HttpStatus.CONFLICT,"Original audio unavailable.");
            bytes=(byte[])rows.getFirst().get("data"); type=(String)rows.getFirst().get("content_type");
        }
        String key=SharedContentObjects.mediaKey(id,"rosary-audio");
        try { objects.put(key,bytes,type,null); } catch(SharedContentObjects.Conflict concurrent) {
            var current=objects.get(key);
            if(current==null || !Arrays.equals(bytes,current.bytes())) throw new AuthFlowException(HttpStatus.CONFLICT,"Shared media differs; no edition was published.");
        }
    }
    @PutMapping(value="/admin-api/rosary-editions/{slug}/{lang}",headers="X-Sanctuary-Admin=1")
    public SharedRosaryLibrary.Editor save(@PathVariable String slug,@PathVariable String lang,
        @RequestHeader(value="Authorization",required=false) String token,@RequestBody SharedRosaryLibrary.Edit edit) {
        String actor=auth.authenticate(token);
        if(library.active() && edit!=null && edit.edition()!=null && edit.edition().asset()!=null) adopt(slug,lang,edit.edition().asset());
        return library.save(slug,lang,edit,actor);
    }
}
