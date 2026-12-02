package app.sanctuary.api.admin;

import java.nio.file.Files;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.jdbc.core.JdbcTemplate;

@RestController
@RequestMapping(value="/admin-api/releases",headers="X-Sanctuary-Admin=1")
public class AdminReleaseController {
    private final AdminContentReleases releases;
    private final AdminAuthService auth;
    private final JdbcTemplate db;
    private final app.sanctuary.api.content.shared.SharedSleepLibrary shared;
    public AdminReleaseController(AdminContentReleases releases,AdminAuthService auth,JdbcTemplate db,app.sanctuary.api.content.shared.SharedSleepLibrary shared) {this.releases=releases;this.auth=auth;this.db=db;this.shared=shared;}
    @ModelAttribute void requireLegacyMode() {if(shared.active())throw new app.sanctuary.api.auth.service.AuthFlowException(HttpStatus.CONFLICT,"This library is shared. Use the content library to save drafts and publish; transfers are no longer needed.");}
    @GetMapping public Object list() {return releases.list();}
    @GetMapping("/library") public Object library() {return Map.of("items",db.queryForList("SELECT id,title_en AS title,kind,status,audio_media_id IS NOT NULL AS has_audio FROM sleep_stories ORDER BY kind,sort_order,title_en LIMIT 101"));}
    public record Export(List<String> ids,String name) {}
    public record Action(String reason) {}
    @PostMapping("/export") public ResponseEntity<StreamingResponseBody> export(@RequestBody Export body) {
        var file=releases.export(body.ids(),body.name());
        StreamingResponseBody stream=output->{try(var input=Files.newInputStream(file.path())) {input.transferTo(output);} finally {Files.deleteIfExists(file.path());}};
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip")).header("Content-Disposition","attachment; filename=\""+file.name()+"\"").cacheControl(CacheControl.noStore()).body(stream);
    }
    @PostMapping(value="/preview",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public Object preview(@RequestHeader(value="Authorization",required=false) String token,@RequestParam("file") MultipartFile file) {return releases.preview(auth.authenticate(token),file);}
    @GetMapping("/{id}") public Object review(@PathVariable UUID id) {return releases.review(id);}
    @PostMapping("/{id}/apply") public Object apply(@RequestHeader(value="Authorization",required=false) String token,@PathVariable UUID id,@RequestBody Action body) {return releases.apply(auth.authenticate(token),id,body.reason());}
    @PostMapping("/{id}/discard") public Object discard(@RequestHeader(value="Authorization",required=false) String token,@PathVariable UUID id) {return releases.discard(auth.authenticate(token),id);}
    @PostMapping("/{id}/rollback") public Object rollback(@RequestHeader(value="Authorization",required=false) String token,@PathVariable UUID id,@RequestBody Action body) {return releases.rollback(auth.authenticate(token),id,body.reason());}
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class) ResponseEntity<?> conflict() {return ResponseEntity.status(409).body(Map.of("message","The release conflicts with this library or is missing required content. Nothing was applied. Review the entries and upload a corrected package."));}
}
