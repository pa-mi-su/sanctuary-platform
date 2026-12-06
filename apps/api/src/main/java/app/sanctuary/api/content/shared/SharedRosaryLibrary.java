package app.sanctuary.api.content.shared;

import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.dto.RosaryNarration;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** One independent draft/live pointer per mystery set and language, in the existing private content bucket. */
@Service
public class SharedRosaryLibrary {
    public record Edition(String body, UUID asset, String playback) {}
    public record Edit(String version, String action, String reason, Edition edition) {}
    public record Editor(String version, Edition draft, boolean hasLive, boolean pending) {}
    private record Head(UUID draft, UUID live) {}
    private record Revision(Edition edition, UUID previous, String action, String reason, String actor, String at) {}
    private record Snapshot(Head head, String etag) {}
    private final SharedContentObjects objects;
    private final ObjectMapper json;
    public SharedRosaryLibrary(SharedContentObjects objects, ObjectMapper json) { this.objects=objects; this.json=json; }
    public boolean active() { return objects.rosaryActive(); }
    public String audioUrl(UUID asset) { return objects.signedAudio(asset,"rosary-audio"); }

    private String prefix(String slug,String lang) {
        if (!active()) throw new AuthFlowException(HttpStatus.CONFLICT,"The shared content library is not active here.");
        if (!RosaryNarration.guided(slug) || !Set.of("en","es","pl").contains(lang))
            throw new AuthFlowException(HttpStatus.NOT_FOUND,"Unknown guided Rosary or language.");
        return "sleep/rosary/"+slug+"/"+lang+"/";
    }
    private <T> T decode(SharedContentObjects.ObjectData obj,Class<T> type) {
        if (obj==null) throw SharedContentObjects.unavailable();
        try { return json.readValue(obj.bytes(),type); }
        catch(IOException ex) { throw SharedContentObjects.unavailable(); }
    }
    private byte[] encode(Object v) {
        try { return json.writeValueAsBytes(v); } catch(IOException ex) { throw new IllegalStateException(ex); }
    }
    private Snapshot snapshot(String prefix) {
        var obj=objects.get(prefix+"head.json");
        if(obj==null) return new Snapshot(new Head(null,null),null);
        var head=decode(obj,Head.class);
        if(head.draft()==null) throw SharedContentObjects.unavailable();
        return new Snapshot(head,obj.etag());
    }
    private Edition read(String prefix,UUID revision) {
        if(revision==null) return null;
        var edition=decode(objects.get(prefix+"revisions/"+revision+".json"),Revision.class).edition();
        if(edition==null || edition.body()==null) throw SharedContentObjects.unavailable();
        return edition;
    }
    public Editor editor(String slug,String lang) {
        String prefix=prefix(slug,lang);
        var head=snapshot(prefix).head();
        return new Editor(Objects.toString(head.draft(),""), read(prefix,head.draft()), head.live()!=null,
            head.draft()!=null && !head.draft().equals(head.live()));
    }
    public Edition live(String slug,String lang) {
        String prefix=prefix(slug,lang);
        return read(prefix,snapshot(prefix).head().live());
    }
    public Editor save(String slug,String lang,Edit edit,String actor) {
        String prefix=prefix(slug,lang);
        if(edit==null || edit.version()==null || !("draft".equals(edit.action()) || "publish".equals(edit.action())) ||
            edit.reason()==null || edit.reason().strip().length()<3 || edit.reason().length()>1000)
            throw bad("Choose draft or publish and enter a change reason.");
        var before=snapshot(prefix);
        if(!edit.version().equals(Objects.toString(before.head().draft(),""))) throw conflict();
        Edition v=edit.edition();
        if(v==null || v.body()==null || v.body().isBlank() || v.body().length()>100000)
            throw bad("Add the transcript in the selected language (up to 100,000 characters).");
        if(v.asset()!=null && !objects.mediaExists(v.asset(),"rosary-audio"))
            throw bad("The selected recording was not found in shared storage.");
        String manifest=v.playback();
        if(manifest!=null && !manifest.isBlank()) {
            if(manifest.length()>100000 || v.asset()==null) throw bad("Invalid narration or timings.");
            var track=RosaryNarration.resolve("",slug,lang,v.asset().toString(),manifest,v.body());
            if(track==null) throw bad("The timings belong to a different recording.");
            // Edited text must never highlight stale timings. Untimed narration remains playable.
            if(track.cues().isEmpty()) manifest=v.asset().toString();
        } else manifest=null;
        v=new Edition(v.body(),v.asset(),manifest);
        UUID id=UUID.randomUUID();
        objects.put(prefix+"revisions/"+id+".json",encode(new Revision(v,before.head().draft(),edit.action(),
            edit.reason().strip(),actor,Instant.now().toString())),"application/json",null);
        var live="publish".equals(edit.action())?id:before.head().live();
        try { objects.put(prefix+"head.json",encode(new Head(id,live)),"application/json",before.etag()); }
        catch(SharedContentObjects.Conflict ex) { throw conflict(); }
        return new Editor(id.toString(),v,live!=null,!id.equals(live));
    }
    private static AuthFlowException bad(String msg) { return new AuthFlowException(HttpStatus.BAD_REQUEST,msg); }
    private static AuthFlowException conflict() { return new AuthFlowException(HttpStatus.CONFLICT,"This shared edition changed. Reopen the Rosary before saving."); }
}
