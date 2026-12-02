package app.sanctuary.api.content.shared;

import java.util.*;
import java.security.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.*;
import app.sanctuary.api.admin.AdminAuthService;
import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.sleep.SleepMedia;

@RestController
public class SharedLibraryController {
    private final SharedSleepLibrary library;
    private final SharedContentObjects objects;
    private final JdbcTemplate db;
    private final AdminAuthService auth;
    private final boolean initializeEnabled;
    public SharedLibraryController(SharedSleepLibrary library,SharedContentObjects objects,JdbcTemplate db,AdminAuthService auth) {this(library,objects,db,auth,true);}
    @org.springframework.beans.factory.annotation.Autowired
    public SharedLibraryController(SharedSleepLibrary library,SharedContentObjects objects,JdbcTemplate db,AdminAuthService auth,@org.springframework.beans.factory.annotation.Value("${sanctuary.shared-content.initialize-enabled:false}") boolean initializeEnabled) {this.library=library;this.objects=objects;this.db=db;this.auth=auth;this.initializeEnabled=initializeEnabled;}
    @GetMapping(value="/admin-api/shared-library",headers="X-Sanctuary-Admin=1")
    public Object status() {var status=new LinkedHashMap<>(library.status());status.put("canInitialize",initializeEnabled&&!library.active());return status;}
    /** Copies only content and its media. The source rows and every user table are untouched. */
    @PostMapping(value="/admin-api/shared-library/initialize",headers="X-Sanctuary-Admin=1")
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Object initialize(@RequestHeader(value="Authorization",required=false) String token,@RequestBody Map<String,String> body) {
        String actor=auth.authenticate(token);
        if(!initializeEnabled)throw new AuthFlowException(HttpStatus.FORBIDDEN,"The shared library must be initialized from the DEV source, not production.");
        if(!"COPY EXISTING CONTENT".equals(body.get("confirmation")))throw new AuthFlowException(HttpStatus.BAD_REQUEST,"Confirm the one-time shared library copy.");
        if(library.active())throw new AuthFlowException(HttpStatus.CONFLICT,"Shared content is already active.");
        if(Boolean.TRUE.equals(library.status().get("ready")))throw new AuthFlowException(HttpStatus.CONFLICT,"The shared library already exists; it will not be overwritten.");
        String fingerprint=SharedLibraryStartupGuard.fingerprint(db);
        var rows=db.queryForList("SELECT * FROM sleep_stories ORDER BY sort_order,id");
        for(var row:rows) {
            row.remove("created_at");row.remove("updated_at");String cover=Objects.toString(row.get("cover_key"),"");
            if(!cover.isBlank()) {
                if(cover.startsWith("asset:"))copyAsset(UUID.fromString(cover.substring(6)),"cover");
                else {
                    if(!SleepMedia.COVERS.contains(cover))throw new AuthFlowException(HttpStatus.BAD_REQUEST,"Unknown existing cover.");
                    try(var input=new ClassPathResource("sleep-covers/"+cover+".jpg").getInputStream()) {
                        byte[] bytes=input.readAllBytes();UUID id=UUID.nameUUIDFromBytes(MessageDigest.getInstance("SHA-256").digest(bytes));
                        copy(id,"cover","image/jpeg",bytes);row.put("cover_key","asset:"+id);
                    }catch(java.io.IOException|NoSuchAlgorithmException e){throw new IllegalStateException("Cannot read existing artwork",e);}
                }
            }
            if(row.get("audio_media_id")!=null)copyAsset(UUID.fromString(row.get("audio_media_id").toString()),"audio");
            if((!Objects.toString(row.get("audio_url"),"").isBlank() && row.get("audio_media_id")==null) || (cover.isBlank()&&!Objects.toString(row.get("image_url"),"").isBlank()))
                throw new AuthFlowException(HttpStatus.CONFLICT,"An entry uses external media. Upload it as private media before copying the library.");
        }
        library.initialize(rows,actor,fingerprint);return status();
    }
    private void copyAsset(UUID id,String kind) {
        var rows=db.queryForList("SELECT data,content_type FROM sleep_media_assets WHERE id=? AND kind=?",id,kind);
        if(rows.isEmpty())throw new AuthFlowException(HttpStatus.CONFLICT,"A referenced recording or cover is missing.");
        copy(id,kind,rows.getFirst().get("content_type").toString(),(byte[])rows.getFirst().get("data"));
    }
    private void copy(UUID id,String kind,String type,byte[] bytes) {
        String key=SharedContentObjects.mediaKey(id,kind);
        try {objects.put(key,bytes,type,null);}
        catch(SharedContentObjects.Conflict e) {
            var existing=objects.get(key);
            if(existing==null || !type.equals(existing.type()) || !Arrays.equals(bytes,existing.bytes()))throw new AuthFlowException(HttpStatus.CONFLICT,"A media identifier conflicts with existing shared content. Nothing was activated.");
        }
        var verified=objects.get(key);
        if(verified==null || !Arrays.equals(bytes,verified.bytes()))throw new AuthFlowException(HttpStatus.CONFLICT,"Media copy verification failed. Nothing was activated.");
    }
    @GetMapping("/content/sleep-covers/{id}")
    public ResponseEntity<byte[]> cover(@PathVariable UUID id) {
        if(!library.active())return ResponseEntity.notFound().build();
        var asset=objects.get(SharedContentObjects.mediaKey(id,"cover"));
        if(asset==null)return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(asset.type())).header("X-Content-Type-Options","nosniff")
            .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePublic().immutable()).body(asset.bytes());
    }
}
